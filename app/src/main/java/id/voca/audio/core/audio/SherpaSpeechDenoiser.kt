package id.voca.audio.core.audio

import androidx.annotation.StringRes
import id.voca.audio.R
import id.voca.audio.core.text.UiText
import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiser
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserDpdfNetModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserGtcrnModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserModelConfig
import id.voca.dsp.AudioMixer
import id.voca.dsp.OverlapAddProcessor
import id.voca.dsp.SampleSink
import id.voca.dsp.SampleSource
import java.io.File
import java.io.FileOutputStream
import kotlin.math.round

enum class DenoiserFamily(
    val shortName: String,
    val displayName: String,
    val description: String,
) {
    SHERPA_ONNX(
        shortName = "Sherpa",
        displayName = "Sherpa (GTCRN / DPDFNet)",
        description = "Tingkat 1–4: ringan & andalan harian (noise ringan–sedang)",
    ),
    MOSSFORMER2(
        shortName = "MossFormer2",
        displayName = "MossFormer2 (48 kHz Pro)",
        description = "Mode Pro 48 kHz: terbaik untuk outdoor & noise berat",
    ),
}

enum class DenoiserBackend {
    SHERPA_GTCRN,
    SHERPA_DPDFNET,
    MOSSFORMER2,
}

enum class DenoiserModel(
    val displayName: String,
    @StringRes val levelLabelRes: Int,
    val fileName: String,
    @StringRes val subtitleRes: Int,
    val family: DenoiserFamily,
    val backend: DenoiserBackend,
) {
    GTCRN_SIMPLE(
        displayName = "GTCRN",
        levelLabelRes = R.string.model_gtcrn_level,
        fileName = "gtcrn_simple.onnx",
        subtitleRes = R.string.model_gtcrn_subtitle,
        family = DenoiserFamily.SHERPA_ONNX,
        backend = DenoiserBackend.SHERPA_GTCRN,
    ),
    DPDFNET_BASELINE(
        displayName = "DPDFNet Base",
        levelLabelRes = R.string.model_dpdfnet_base_level,
        fileName = "dpdfnet_baseline.onnx",
        subtitleRes = R.string.model_dpdfnet_base_subtitle,
        family = DenoiserFamily.SHERPA_ONNX,
        backend = DenoiserBackend.SHERPA_DPDFNET,
    ),
    DPDFNET2_48K(
        displayName = "DPDFNet2 48k",
        levelLabelRes = R.string.model_dpdfnet2_48k_level,
        fileName = "dpdfnet2_48khz_hr.onnx",
        subtitleRes = R.string.model_dpdfnet2_48k_subtitle,
        family = DenoiserFamily.SHERPA_ONNX,
        backend = DenoiserBackend.SHERPA_DPDFNET,
    ),
    DPDFNET8_16K(
        displayName = "DPDFNet8",
        levelLabelRes = R.string.model_dpdfnet8_level,
        fileName = "dpdfnet8.onnx",
        subtitleRes = R.string.model_dpdfnet8_subtitle,
        family = DenoiserFamily.SHERPA_ONNX,
        backend = DenoiserBackend.SHERPA_DPDFNET,
    ),
    MF2_48K_INT8(
        displayName = "MossFormer2 INT8",
        levelLabelRes = R.string.model_mossformer2_int8_level,
        fileName = "mossformer2_se_48k_int8.onnx",
        subtitleRes = R.string.model_mossformer2_int8_subtitle,
        family = DenoiserFamily.MOSSFORMER2,
        backend = DenoiserBackend.MOSSFORMER2,
    );

    companion object {
        fun modelsForFamily(family: DenoiserFamily): List<DenoiserModel> =
            entries.filter { it.family == family }
    }
}

data class DenoiseOptions(
    val model: DenoiserModel = DenoiserModel.DPDFNET2_48K,
    val attenuationLimitDb: Float = 30.0f,
    val wetMix: Float = 1.0f,
)

sealed interface DenoiserAvailability {
    data class Ready(val modelPath: String, val sizeBytes: Long) : DenoiserAvailability
    data class ModelMissing(val expectedPath: String) : DenoiserAvailability
}

sealed interface DenoiseResult {
    data class Success(
        val samples: FloatArray,
        val outputSampleRate: Int,
        val elapsedMs: Long,
        val modelPath: String,
        val model: DenoiserModel,
        val diagnosticNote: String? = null,
    ) : DenoiseResult

    data class FallbackDspOnly(
        val samples: FloatArray,
        val reason: UiText,
        val elapsedMs: Long = 0L,
    ) : DenoiseResult
}

/** Hasil [SherpaSpeechDenoiser.denoiseStreaming]. Sampel hasil sudah ditulis ke sink yang diberikan. */
sealed interface StreamingDenoiseResult {
    data class Success(
        val elapsedMs: Long,
        val modelPath: String,
        val model: DenoiserModel,
        val windowCount: Int,
        val diagnosticNote: String?,
    ) : StreamingDenoiseResult

    data class Failure(
        val reason: UiText,
        val elapsedMs: Long = 0L,
    ) : StreamingDenoiseResult
}

/**
 * Shared local storage resolver for downloaded or asset-bundled denoiser model files.
 */
object DenoiserModelStorage {
    fun privateModelFile(context: Context, model: DenoiserModel): File {
        val dir = File(context.filesDir, "models").apply { mkdirs() }
        return File(dir, model.fileName)
    }

    fun checkAllAvailability(context: Context): Map<DenoiserModel, DenoiserAvailability> =
        DenoiserModel.entries.associateWith { checkAvailability(context, it) }

    fun checkAvailability(context: Context, model: DenoiserModel): DenoiserAvailability {
        val modelFile = resolveModelFile(context, model)
        return if (modelFile != null && modelFile.exists() && modelFile.length() > 0L) {
            DenoiserAvailability.Ready(modelFile.absolutePath, modelFile.length())
        } else {
            DenoiserAvailability.ModelMissing(privateModelFile(context, model).absolutePath)
        }
    }

    fun resolveModelFile(context: Context, model: DenoiserModel): File? {
        val localFile = privateModelFile(context, model)
        if (localFile.exists() && localFile.length() > 0L) {
            return localFile
        }

        val assetPath = "models/${model.fileName}"
        val assetList = runCatching { context.assets.list("models").orEmpty() }.getOrDefault(emptyArray())
        if (model.fileName !in assetList) {
            return null
        }

        return runCatching {
            val tmpFile = File(localFile.parentFile, "${model.fileName}.tmp")
            context.assets.open(assetPath).use { input ->
                FileOutputStream(tmpFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (tmpFile.renameTo(localFile)) localFile else null
        }.getOrNull()
    }
}

/**
 * Offline speech denoiser backed by sherpa-onnx OfflineSpeechDenoiser supporting GTCRN and
 * 16 kHz / 48 kHz DPDFNet models, with automatic cubic resampling, attenuationLimitDb,
 * and dry/wet mixing.
 */
class SherpaSpeechDenoiser(private val context: Context) {

    fun denoise(
        samples: FloatArray,
        sampleRate: Int = 48_000,
        options: DenoiseOptions = DenoiseOptions(),
    ): DenoiseResult {
        val modelFile = DenoiserModelStorage.resolveModelFile(context, options.model)
        if (modelFile == null || !modelFile.exists() || modelFile.length() == 0L) {
            val expected = DenoiserModelStorage.privateModelFile(context, options.model).absolutePath
            return DenoiseResult.FallbackDspOnly(
                samples = samples,
                reason = UiText.of(R.string.denoise_model_missing_fmt, options.model.fileName, expected),
            )
        }

        val startNanos = System.nanoTime()
        var denoiser: OfflineSpeechDenoiser? = null
        Log.i(TAG, "Sherpa start model=${options.model.fileName} samples=${samples.size} rate=$sampleRate limit=${options.attenuationLimitDb} mix=${options.wetMix}")
        return try {
            val config = buildConfig(modelFile, options)

            denoiser = OfflineSpeechDenoiser(assetManager = null, config = config)
            val denoised = denoiser.run(samples, sampleRate)
            val rateMatched = if (denoised.sampleRate > 0 && denoised.sampleRate != sampleRate) {
                resampleCubic(denoised.samples, denoised.sampleRate, sampleRate)
            } else {
                denoised.samples
            }
            val aligned = alignSampleCount(rateMatched, samples.size)
            val blended = AudioMixer.blend(dry = samples, wet = aligned, wetMix = options.wetMix)
            val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
            val diag = "modelRate=${denoised.sampleRate} outSamples=${denoised.samples.size} elapsed=${elapsedMs}ms"
            Log.i(TAG, "Sherpa done model=${options.model.fileName} $diag")

            DenoiseResult.Success(
                samples = blended,
                outputSampleRate = sampleRate,
                elapsedMs = elapsedMs,
                modelPath = modelFile.absolutePath,
                model = options.model,
                diagnosticNote = diag,
            )
        } catch (t: Throwable) {
            val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
            Log.e(TAG, "Sherpa failed model=${options.model.fileName}", t)
            DenoiseResult.FallbackDspOnly(
                samples = samples,
                reason = UiText.of(R.string.denoise_failed_fmt, "sherpa-onnx", "${t.javaClass.simpleName}: ${t.message}"),
                elapsedMs = elapsedMs,
            )
        } finally {
            runCatching { denoiser?.release() }
        }
    }

    private fun buildConfig(modelFile: File, options: DenoiseOptions): OfflineSpeechDenoiserConfig {
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val modelConfig = when (options.model.backend) {
            DenoiserBackend.SHERPA_GTCRN -> OfflineSpeechDenoiserModelConfig(
                gtcrn = OfflineSpeechDenoiserGtcrnModelConfig(
                    model = modelFile.absolutePath,
                ),
                numThreads = threads,
                debug = false,
                provider = "cpu",
            )
            DenoiserBackend.SHERPA_DPDFNET -> OfflineSpeechDenoiserModelConfig(
                dpdfnet = OfflineSpeechDenoiserDpdfNetModelConfig(
                    model = modelFile.absolutePath,
                    attenuationLimitDb = options.attenuationLimitDb.coerceAtLeast(0f),
                ),
                numThreads = threads,
                debug = false,
                provider = "cpu",
            )
            DenoiserBackend.MOSSFORMER2 ->
                error("${options.model.backend} must not be routed to SherpaSpeechDenoiser")
        }
        return OfflineSpeechDenoiserConfig(model = modelConfig)
    }

    /**
     * Versi streaming dari [denoise]: sinyal diproses per jendela (sekitar 20 detik, tumpang
     * [OVERLAP_SECONDS] detik, disambung dengan crossfade) lewat satu instance denoiser, jadi memori
     * tidak bergantung pada durasi rekaman. Pada rekaman yang lebih pendek dari satu jendela, hasilnya
     * sama dengan [denoise]. Hasil (sudah dicampur dengan sinyal asli sesuai `wetMix`) ditulis ke [sink].
     */
    fun denoiseStreaming(
        source: SampleSource,
        sink: SampleSink,
        options: DenoiseOptions = DenoiseOptions(),
        totalSamples: Long = 0L,
        onProgress: (Float) -> Unit = {},
        beforeWindow: () -> Unit = {},
    ): StreamingDenoiseResult {
        val modelFile = DenoiserModelStorage.resolveModelFile(context, options.model)
        if (modelFile == null || !modelFile.exists() || modelFile.length() == 0L) {
            val expected = DenoiserModelStorage.privateModelFile(context, options.model).absolutePath
            return StreamingDenoiseResult.Failure(
                UiText.of(R.string.denoise_model_missing_fmt, options.model.fileName, expected),
            )
        }

        val startNanos = System.nanoTime()
        val sampleRate = source.sampleRate
        var denoiser: OfflineSpeechDenoiser? = null
        var windows = 0
        var modelRate = 0
        return try {
            denoiser = OfflineSpeechDenoiser(assetManager = null, config = buildConfig(modelFile, options))
            val engine = denoiser
            OverlapAddProcessor.process(
                source = source,
                sink = sink,
                windowSamples = stepSamples(sampleRate) + overlapSamples(sampleRate),
                overlapSamples = overlapSamples(sampleRate),
                beforeWindow = beforeWindow,
            ) { window ->
                windows++
                val denoised = engine.run(window, sampleRate)
                if (totalSamples > 0L) {
                    onProgress((windows.toDouble() * stepSamples(sampleRate) / totalSamples).toFloat().coerceIn(0f, 1f))
                }
                modelRate = denoised.sampleRate
                val rateMatched = if (denoised.sampleRate > 0 && denoised.sampleRate != sampleRate) {
                    resampleCubic(denoised.samples, denoised.sampleRate, sampleRate)
                } else {
                    denoised.samples
                }
                val aligned = alignSampleCount(rateMatched, window.size)
                AudioMixer.blend(dry = window, wet = aligned, wetMix = options.wetMix)
            }
            val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
            val diag = "streaming windows=$windows modelRate=$modelRate elapsed=${elapsedMs}ms"
            Log.i(TAG, "Sherpa streaming done model=${options.model.fileName} $diag")
            StreamingDenoiseResult.Success(
                elapsedMs = elapsedMs,
                modelPath = modelFile.absolutePath,
                model = options.model,
                windowCount = windows,
                diagnosticNote = diag,
            )
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (io: java.io.IOException) {
            throw io  // penyimpanan penuh atau berkas rusak bukan kegagalan model; renderer yang menjelaskannya
        } catch (t: Throwable) {
            val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
            Log.e(TAG, "Sherpa streaming failed model=${options.model.fileName}", t)
            StreamingDenoiseResult.Failure(
                reason = UiText.of(R.string.denoise_failed_fmt, "sherpa-onnx", "${t.javaClass.simpleName}: ${t.message}"),
                elapsedMs = elapsedMs,
            )
        } finally {
            runCatching { denoiser?.release() }
        }
    }

    private fun alignSampleCount(denoised: FloatArray, targetCount: Int): FloatArray {
        if (denoised.size == targetCount) return denoised
        val aligned = FloatArray(targetCount)
        val copyCount = minOf(denoised.size, targetCount)
        System.arraycopy(denoised, 0, aligned, 0, copyCount)
        return aligned
    }

    private fun resampleCubic(samples: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (samples.isEmpty() || srcRate == dstRate) return samples
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = round((samples.size.toDouble() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val last = samples.lastIndex
        return FloatArray(outLen) { i ->
            val srcPos = i * ratio
            val idx = srcPos.toInt().coerceIn(0, last)
            val t = srcPos - idx
            val p0 = samples[(idx - 1).coerceIn(0, last)].toDouble()
            val p1 = samples[idx].toDouble()
            val p2 = samples[(idx + 1).coerceIn(0, last)].toDouble()
            val p3 = samples[(idx + 2).coerceIn(0, last)].toDouble()
            val t2 = t * t
            val t3 = t2 * t
            val interpolated = 0.5 * (
                (2.0 * p1) +
                    (-p0 + p2) * t +
                    (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * t2 +
                    (-p0 + 3.0 * p1 - 3.0 * p2 + p3) * t3
                )
            interpolated.toFloat().coerceIn(-1.0f, 1.0f)
        }
    }

    companion object {
        private const val TAG = "VocaDenoiser"

        /** Awal tiap jendela dijaga sejajar dengan grid frame model (kelipatan 80 md = kelipatan hop GTCRN dan DPDFNet). */
        private const val ALIGN_UNIT_SECONDS = 0.08
        private const val STEP_UNITS = 240 // 19,2 detik
        const val OVERLAP_SECONDS = 1

        fun stepSamples(sampleRate: Int): Int =
            STEP_UNITS * (sampleRate * ALIGN_UNIT_SECONDS).toInt().coerceAtLeast(1)

        fun overlapSamples(sampleRate: Int): Int = OVERLAP_SECONDS * sampleRate
    }
}
