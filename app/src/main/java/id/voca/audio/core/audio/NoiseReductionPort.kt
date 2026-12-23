package id.voca.audio.core.audio

import id.voca.audio.core.settings.NoiseReductionPreferences
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.dsp.SampleSink
import id.voca.dsp.SampleSource
import id.voca.engine.NoiseReductionRequest
import kotlinx.coroutines.flow.first
import java.io.File

/** Noise Reduction dari sudut pandang layar project. */
interface NoiseReductionPort {
    /** Permintaan untuk model pilihan pengguna, atau `null` bila model itu belum diunduh. */
    suspend fun request(): NoiseReductionRequest?

    suspend fun render(source: File, request: NoiseReductionRequest, onProgress: (Float) -> Unit): NoiseReductionOutcome
}

class AppNoiseReduction(
    private val preferences: NoiseReductionPreferences,
    private val files: AudioFileManager,
    private val renderer: NoiseReductionRenderer,
) : NoiseReductionPort {
    override suspend fun request(): NoiseReductionRequest? {
        val model = preferences.defaultModel.first()
        if (files.resolveModelFile(model.fileName).length() == 0L) return null
        val defaults = DenoiseOptions(model = model)
        return NoiseReductionRequest(model.ordinal, defaults.attenuationLimitDb, defaults.wetMix)
    }

    override suspend fun render(source: File, request: NoiseReductionRequest, onProgress: (Float) -> Unit) =
        renderer.render(source, request, onProgress)
}

/** Memilih denoiser sesuai backend model yang diminta. */
class BackendDenoiseEngine(
    private val sherpa: SpeechDenoiseEngine,
    private val mossFormer: SpeechDenoiseEngine,
) : SpeechDenoiseEngine {
    override fun denoise(
        source: SampleSource,
        sink: SampleSink,
        request: NoiseReductionRequest,
        totalSamples: Long,
        onProgress: (Float) -> Unit,
        checkCancelled: () -> Unit,
    ): SpeechDenoiseResult {
        val backend = NoiseReductionModels.optionsFor(request)?.model?.backend
        val engine = if (backend == DenoiserBackend.MOSSFORMER2) mossFormer else sherpa
        return engine.denoise(source, sink, request, totalSamples, onProgress, checkCancelled)
    }
}
