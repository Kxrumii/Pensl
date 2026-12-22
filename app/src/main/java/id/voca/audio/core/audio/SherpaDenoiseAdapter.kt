package id.voca.audio.core.audio

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import id.voca.dsp.SampleSink
import id.voca.dsp.SampleSource
import id.voca.engine.NoiseReductionRequest

/** Menjalankan model Sherpa (GTCRN, DPDFNet) secara streaming: memori tidak bergantung pada durasi. */
class SherpaDenoiseAdapter(private val denoiser: SherpaSpeechDenoiser) : SpeechDenoiseEngine {
    override fun denoise(
        source: SampleSource,
        sink: SampleSink,
        request: NoiseReductionRequest,
        totalSamples: Long,
        onProgress: (Float) -> Unit,
        checkCancelled: () -> Unit,
    ): SpeechDenoiseResult {
        val options = NoiseReductionModels.optionsFor(request)
        if (options == null || options.model.backend == DenoiserBackend.MOSSFORMER2) {
            return SpeechDenoiseResult.Failure(UiText.of(R.string.nr_model_unsupported_fmt, request.modelIndex))
        }
        return when (
            val r = denoiser.denoiseStreaming(
                source = source,
                sink = sink,
                options = options,
                totalSamples = totalSamples,
                onProgress = onProgress,
                beforeWindow = checkCancelled,
            )
        ) {
            is StreamingDenoiseResult.Success -> SpeechDenoiseResult.Success
            is StreamingDenoiseResult.Failure -> SpeechDenoiseResult.Failure(r.reason)
        }
    }
}
