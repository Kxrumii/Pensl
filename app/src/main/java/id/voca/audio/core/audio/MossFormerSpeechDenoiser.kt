package id.voca.audio.core.audio

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import id.voca.dsp.AudioMixer
import id.voca.dsp.MossFormer2Frontend
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * Offline 48 kHz ClearerVoice MossFormer2_SE_48K denoiser running on ONNX Runtime Android (1.28.2)
 * paired with pure-Kotlin Kaldi Fbank/Delta + 1920-point STFT/iSTFT and chunked overlap-add.
 */
class MossFormerSpeechDenoiser(private val context: Context) {

    suspend fun denoise(
        samples: FloatArray,
        sampleRate: Int = 48_000,
        options: DenoiseOptions,
        /** Dipanggil sebelum tiap jendela; melempar `CancellationException` bila pekerjaan dibatalkan. */
        checkCancelled: () -> Unit = {},
    ): DenoiseResult = withContext(Dispatchers.Default) {
        if (sampleRate != MossFormer2Frontend.SAMPLE_RATE) {
            return@withContext DenoiseResult.FallbackDspOnly(
                samples = samples,
                reason = UiText.of(R.string.denoise_moss_rate_fmt, sampleRate),
            )
        }
        if (samples.isEmpty()) {
            return@withContext DenoiseResult.Success(
                samples = FloatArray(0),
                outputSampleRate = sampleRate,
                elapsedMs = 0L,
                modelPath = "",
                model = options.model,
            )
        }

        val modelFile = DenoiserModelStorage.resolveModelFile(context, options.model)
        if (modelFile == null || !modelFile.exists() || modelFile.length() == 0L) {
            val expected = DenoiserModelStorage.privateModelFile(context, options.model).absolutePath
            return@withContext DenoiseResult.FallbackDspOnly(
                samples = samples,
                reason = UiText.of(R.string.denoise_model_missing_fmt, options.model.fileName, expected),
            )
        }

        val (windowSamples, overlapSamples) = when (options.model) {
            DenoiserModel.MF2_48K_INT8 -> 192_000 to 48_000 // 4.0s window, 1.0s overlap
            else -> error("Unsupported MossFormer2 model: ${options.model}")
        }
        val framesPerWindow = MossFormer2Frontend.frameCount(windowSamples)
        val hopSamples = windowSamples - overlapSamples

        val startNanos = System.nanoTime()
        val env = OrtEnvironment.getEnvironment()
        var session: OrtSession? = null
        Log.i(
            TAG,
            "MossFormer2 start model=${options.model.fileName} size=${modelFile.length()} " +
                "samples=${samples.size} window=$windowSamples overlap=$overlapSamples frames=$framesPerWindow mix=${options.wetMix}",
        )

        try {
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            val sessionOpts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threads)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
            }
            val initStartNanos = System.nanoTime()
            session = env.createSession(modelFile.absolutePath, sessionOpts)
            val sessionInitMs = (System.nanoTime() - initStartNanos) / 1_000_000L
            val inputName = session.inputNames.first()
            val inputShape = longArrayOf(
                1L,
                framesPerWindow.toLong(),
                MossFormer2Frontend.FEATURE_DIM.toLong(),
            )
            Log.i(
                TAG,
                "MossFormer2 session ready in ${sessionInitMs}ms input=$inputName outputs=${session.outputNames} threads=$threads",
            )

            val wetAcc = DoubleArray(samples.size)
            val weightAcc = DoubleArray(samples.size)
            val windowBuf = FloatArray(windowSamples)

            val chunkStarts = buildChunkStarts(samples.size, windowSamples, hopSamples)
            val inferStartNanos = System.nanoTime()
            var firstOutShape: String? = null
            var aggMin = Float.POSITIVE_INFINITY
            var aggMax = Float.NEGATIVE_INFINITY
            var aggMeanSum = 0.0
            var aggSuppressedSum = 0.0
            var aggNonFinite = 0

            for ((chunkIdx, start) in chunkStarts.withIndex()) {
                checkCancelled()
                val validLen = min(windowSamples, samples.size - start)
                windowBuf.fill(0.0f)
                System.arraycopy(samples, start, windowBuf, 0, validLen)

                val features = MossFormer2Frontend.extractFeatures(windowBuf)
                val stft = MossFormer2Frontend.stft1920(windowBuf)

                val mask = OnnxTensor.createTensor(env, FloatBuffer.wrap(features), inputShape).use { tensor ->
                    session.run(mapOf(inputName to tensor)).use { results ->
                        val outTensor = results[0] as OnnxTensor
                        if (firstOutShape == null) {
                            firstOutShape = outTensor.info.shape.joinToString(prefix = "[", postfix = "]")
                            Log.i(TAG, "MossFormer2 first chunk output shape=$firstOutShape type=${outTensor.info.type}")
                        }
                        val buf = outTensor.floatBuffer
                        FloatArray(buf.remaining()).also { buf.get(it) }
                    }
                }

                val expectedMaskSize = framesPerWindow * MossFormer2Frontend.NUM_BINS
                require(mask.size >= expectedMaskSize) {
                    "Output mask terlalu kecil (${mask.size} < $expectedMaskSize), shape=$firstOutShape"
                }

                val stats = MossFormer2Frontend.computeMaskStats(mask)
                if (stats.min < aggMin) aggMin = stats.min
                if (stats.max > aggMax) aggMax = stats.max
                aggMeanSum += stats.mean.toDouble()
                aggSuppressedSum += stats.suppressedRatio.toDouble()
                aggNonFinite += stats.nonFiniteCount

                val enhancedChunk = MossFormer2Frontend.maskedIstft1920(stft, mask, windowSamples)

                val hasPrev = chunkIdx > 0
                val hasNext = chunkIdx < chunkStarts.lastIndex
                for (i in 0 until validLen) {
                    var w = 1.0
                    if (hasPrev && i < overlapSamples) {
                        w *= 0.5 * (1.0 - cos(PI * i / overlapSamples))
                    }
                    if (hasNext && i >= validLen - overlapSamples) {
                        val pos = i - (validLen - overlapSamples)
                        w *= 0.5 * (1.0 + cos(PI * pos / overlapSamples))
                    }
                    wetAcc[start + i] += enhancedChunk[i].toDouble() * w
                    weightAcc[start + i] += w
                }
            }

            val inferMs = (System.nanoTime() - inferStartNanos) / 1_000_000L
            val wetSamples = FloatArray(samples.size) { i ->
                val w = max(weightAcc[i], 1e-8)
                (wetAcc[i] / w).toFloat().coerceIn(-1.0f, 1.0f)
            }
            val blended = AudioMixer.blend(dry = samples, wet = wetSamples, wetMix = options.wetMix)
            val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L

            val chunkCount = chunkStarts.size.coerceAtLeast(1)
            val meanMask = (aggMeanSum / chunkCount).toFloat()
            val suppressedPct = ((aggSuppressedSum / chunkCount) * 100.0).toInt()
            val diag = String.format(
                Locale.US,
                "shape=%s chunks=%d init=%dms infer=%dms mask=%.3f..%.3f..%.3f (<0.5:%d%% NaN:%d)",
                firstOutShape ?: "[]",
                chunkCount,
                sessionInitMs,
                inferMs,
                if (aggMin.isFinite()) aggMin else 0f,
                meanMask,
                if (aggMax.isFinite()) aggMax else 0f,
                suppressedPct,
                aggNonFinite,
            )
            Log.i(TAG, "MossFormer2 done model=${options.model.fileName} $diag")

            DenoiseResult.Success(
                samples = blended,
                outputSampleRate = sampleRate,
                elapsedMs = elapsedMs,
                modelPath = modelFile.absolutePath,
                model = options.model,
                diagnosticNote = diag,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
            Log.e(TAG, "MossFormer2 failed model=${options.model.fileName}", t)
            DenoiseResult.FallbackDspOnly(
                samples = samples,
                reason = UiText.of(R.string.denoise_failed_fmt, "MossFormer2", "${t.javaClass.simpleName}: ${t.message}"),
                elapsedMs = elapsedMs,
            )
        } finally {
            runCatching { session?.close() }
        }
    }

    private fun buildChunkStarts(
        totalSamples: Int,
        windowSamples: Int,
        hopSamples: Int,
    ): List<Int> {
        if (totalSamples <= windowSamples) return listOf(0)
        val starts = ArrayList<Int>()
        var pos = 0
        while (pos + windowSamples < totalSamples) {
            starts.add(pos)
            pos += hopSamples
        }
        val lastStart = (totalSamples - windowSamples).coerceAtLeast(0)
        if (starts.lastOrNull() != lastStart) {
            starts.add(lastStart)
        }
        return starts
    }

    companion object {
        private const val TAG = "VocaDenoiser"
    }
}
