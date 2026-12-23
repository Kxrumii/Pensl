package id.voca.audio.core.audio

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import id.voca.dsp.SampleSink
import id.voca.dsp.SampleSource
import id.voca.engine.NoiseReductionRequest
import kotlinx.coroutines.runBlocking

/**
 * Menjalankan MossFormer2. Model ini belum streaming: seluruh sumber dimuat ke memori, jadi dibatasi
 * [StudioMemoryGuard] dan sumber yang terlalu panjang ditolak dengan pesan jelas (bukan OutOfMemoryError).
 */
class MossFormerDenoiseAdapter(
    private val denoiser: MossFormerSpeechDenoiser,
    private val maxMemoryProvider: () -> Long = { Runtime.getRuntime().maxMemory() },
) : SpeechDenoiseEngine {
    override fun denoise(
        source: SampleSource,
        sink: SampleSink,
        request: NoiseReductionRequest,
        totalSamples: Long,
        onProgress: (Float) -> Unit,
        checkCancelled: () -> Unit,
    ): SpeechDenoiseResult {
        val options = NoiseReductionModels.optionsFor(request)
        if (options == null || options.model.backend != DenoiserBackend.MOSSFORMER2) {
            return SpeechDenoiseResult.Failure(UiText.of(R.string.nr_model_unsupported_fmt, request.modelIndex))
        }
        when (val v = StudioMemoryGuard.check(totalSamples, source.sampleRate, maxMemoryProvider())) {
            StudioMemoryGuard.Verdict.Ok -> Unit
            is StudioMemoryGuard.Verdict.TooLong -> return SpeechDenoiseResult.Failure(
                UiText.of(
                    R.string.studio_input_too_long_fmt,
                    maxOf(1L, v.actualDurationMs / 60_000L),
                    maxOf(1L, v.maxDurationMs / 60_000L),
                ),
            )
        }

        val samples = FloatArray(totalSamples.toInt())
        var filled = 0
        val buffer = FloatArray(BLOCK_SAMPLES)
        source.open().use { reader ->
            while (filled < samples.size) {
                checkCancelled()
                val n = reader.read(buffer)
                if (n < 0) break
                val take = minOf(n, samples.size - filled)
                System.arraycopy(buffer, 0, samples, filled, take)
                filled += take
                onProgress(READ_PROGRESS * filled / samples.size)
            }
        }
        checkCancelled()
        // MossFormer2.denoise adalah suspend; renderer sudah berjalan di thread latar, jadi aman memblokir di sini.
        val result = runBlocking { denoiser.denoise(samples, source.sampleRate, options, checkCancelled) }
        checkCancelled()
        return when (result) {
            is DenoiseResult.Success -> {
                var pos = 0
                while (pos < result.samples.size) {
                    val n = minOf(BLOCK_SAMPLES, result.samples.size - pos)
                    sink.write(result.samples.copyOfRange(pos, pos + n))
                    pos += n
                }
                onProgress(1f)
                SpeechDenoiseResult.Success
            }
            is DenoiseResult.FallbackDspOnly -> SpeechDenoiseResult.Failure(result.reason)
        }
    }

    private companion object {
        const val BLOCK_SAMPLES = 48_000
        const val READ_PROGRESS = 0.1f
    }
}
