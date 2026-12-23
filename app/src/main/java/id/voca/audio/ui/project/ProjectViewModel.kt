package id.voca.audio.ui.project

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.voca.audio.R
import id.voca.audio.core.audio.NoiseReductionOutcome
import id.voca.audio.core.audio.NoiseReductionPort
import id.voca.audio.core.audio.importer.SourceTooLongException
import id.voca.audio.core.audio.playback.PlaybackController
import id.voca.audio.core.audio.playback.PlaybackState
import id.voca.audio.core.data.ProjectItem
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.AudioAssetEntity
import id.voca.audio.core.preset.EffectPreset
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.text.UiText
import id.voca.engine.AutoLevelResult
import id.voca.engine.GraphSpec
import id.voca.engine.StudioPresetId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

sealed interface ProjectBusy {
    /** Menyiapkan cache PCM saat dibuka. */
    data class Preparing(val progress: Float) : ProjectBusy

    /** Mengukur level untuk preset studio. */
    data object Analyzing : ProjectBusy

    data class Cleaning(val progress: Float) : ProjectBusy
}

data class ProjectState(
    val title: String = "",
    val missing: Boolean = false,
    /** Sumber sudah dimuat ke mesin; sebelum ini tidak ada yang bisa diputar atau diubah. */
    val ready: Boolean = false,
    val presetId: String = EffectPresets.all.first().id,
    val nrEnabled: Boolean = false,
    val busy: ProjectBusy? = null,
    val waveform: List<Float> = emptyList(),
    val error: UiText? = null,
    val modelMissing: Boolean = false,
)

/**
 * Layar satu project. Perubahan preset dan Noise Reduction dikerjakan satu per satu; permintaan yang datang selagi
 * masih memproses diabaikan. Database baru diubah sesudah perubahannya terdengar.
 */
class ProjectViewModel(
    private val projectId: Long,
    private val repository: ProjectRepository,
    newPlayback: (CoroutineScope) -> PlaybackController,
    private val preparePcm: suspend (AudioAssetEntity, (Float) -> Unit) -> File,
    private val autoLevel: suspend (File, StudioPresetId) -> AutoLevelResult,
    private val noiseReduction: NoiseReductionPort,
    private val levels: suspend (File) -> List<Float>,
    private val titleOf: (ProjectItem) -> String,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProjectState())
    val state: StateFlow<ProjectState> = mutableState.asStateFlow()

    private val controller = newPlayback(viewModelScope)
    val playback: StateFlow<PlaybackState> = controller.state

    private lateinit var original: File
    private lateinit var source: File
    private val measured = mutableMapOf<Pair<String, StudioPresetId>, AutoLevelResult>()
    private var work: Job? = null

    init {
        launchWork { open() }
    }

    fun selectPreset(id: String) {
        val preset = EffectPresets.byId(id)
        val previous = mutableState.value.presetId
        if (!canChange() || preset.id == previous) return
        launchWork {
            mutableState.update { it.copy(presetId = preset.id, error = null) }
            var applied = false
            try {
                controller.setGraph(graphFor(preset, source))
                applied = true
                save(preset.id, mutableState.value.nrEnabled)
            } finally {
                if (!applied) mutableState.update { it.copy(presetId = previous) }
            }
        }
    }

    fun setNoiseReduction(on: Boolean) {
        if (!canChange() || on == mutableState.value.nrEnabled) return
        launchWork {
            mutableState.update { it.copy(error = null) }
            val target = if (on) clean(original) ?: return@launchWork else original
            val preset = EffectPresets.byId(mutableState.value.presetId)
            load(target, graphFor(preset, target))
            // Sumbernya sudah berganti, jadi saklar dan database ikut saat ini juga.
            mutableState.update { it.copy(nrEnabled = on) }
            save(preset.id, on)
            drawWaveform(target)
        }
    }

    fun cancelWork() {
        work?.cancel()
    }

    fun togglePlay() {
        if (!mutableState.value.ready) return
        if (playback.value.playing) {
            controller.pause()
        } else if (!controller.play()) {
            mutableState.update { it.copy(error = UiText.of(R.string.project_play_failed)) }
        }
    }

    fun pause() = controller.pause()

    /** Layar tidak lagi terlihat. */
    fun onStop() = controller.onStop()

    fun seek(fraction: Float) {
        if (mutableState.value.ready) controller.seek(fraction)
    }

    fun setOriginal(on: Boolean) = controller.setOriginal(on)

    fun dismissError() = mutableState.update { it.copy(error = null) }

    fun dismissModelMissing() = mutableState.update { it.copy(modelMissing = false) }

    override fun onCleared() = controller.close()

    private fun canChange() = mutableState.value.ready && work?.isActive != true

    private fun launchWork(block: suspend () -> Unit) {
        work = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: SourceTooLongException) {
                mutableState.update { it.copy(error = UiText.of(R.string.project_too_long)) }
            } catch (_: Exception) {
                val message = if (mutableState.value.ready) R.string.project_failed else R.string.project_open_failed
                mutableState.update { it.copy(error = UiText.of(message)) }
            } finally {
                mutableState.update { it.copy(busy = null) }
            }
        }
    }

    private suspend fun open() {
        val item = repository.get(projectId) ?: run {
            mutableState.update { it.copy(missing = true) }
            return
        }
        val preset = EffectPresets.byId(item.presetId)
        mutableState.update {
            it.copy(title = titleOf(item), presetId = preset.id, busy = ProjectBusy.Preparing(0f))
        }
        original = preparePcm(item.asset) { progress ->
            mutableState.update {
                if (it.busy is ProjectBusy.Preparing) it.copy(busy = ProjectBusy.Preparing(progress)) else it
            }
        }
        load(original, graphFor(preset, original))
        mutableState.update { it.copy(ready = true) }
        drawWaveform(original)
        if (item.nrEnabled) restoreNoiseReduction(preset)
    }

    /** Noise Reduction yang tersimpan dikerjakan sesudah audio asli sudah bisa diputar, dan bisa dibatalkan. */
    private suspend fun restoreNoiseReduction(preset: EffectPreset) {
        mutableState.update { it.copy(nrEnabled = true) }
        var applied = false
        try {
            val cleaned = clean(original) ?: return
            load(cleaned, graphFor(preset, cleaned))
            applied = true
            drawWaveform(cleaned)
        } finally {
            // Yang tampil harus sama dengan yang tersimpan, karena ekspor membaca database. Saat layarnya ditutup,
            // pilihan yang tersimpan dibiarkan.
            if (!applied) {
                mutableState.update { it.copy(nrEnabled = false) }
                if (viewModelScope.isActive) save(preset.id, false)
            }
        }
    }

    private suspend fun save(presetId: String, nrEnabled: Boolean) = withContext(NonCancellable) {
        repository.setEffect(projectId, presetId, nrEnabled)
    }

    /** Memuat [file] sebagai sumber tanpa memindahkan posisi putar. */
    private fun load(file: File, graph: GraphSpec) {
        val before = playback.value
        val fraction = if (before.durationMs > 0) before.positionMs.toFloat() / before.durationMs else 0f
        controller.load(file, graph)
        source = file
        if (fraction > 0f) controller.seek(fraction)
        if (before.playing) controller.play()
    }

    private suspend fun drawWaveform(file: File) {
        val waveform = levels(file)
        mutableState.update { it.copy(waveform = waveform) }
    }

    private suspend fun graphFor(preset: EffectPreset, file: File): GraphSpec {
        val studio = preset.studio ?: return EffectPresets.graph(preset, null)
        val key = file.path to studio
        val result = measured[key] ?: run {
            mutableState.update { it.copy(busy = ProjectBusy.Analyzing) }
            try {
                autoLevel(file, studio).also { measured[key] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(error = UiText.of(R.string.project_analyze_failed)) }
                null
            }
        }
        return EffectPresets.graph(preset, result)
    }

    /** Berkas hasil Noise Reduction, atau `null` bila model belum ada atau pemrosesan gagal. */
    private suspend fun clean(file: File): File? {
        val request = noiseReduction.request() ?: run {
            mutableState.update { it.copy(modelMissing = true) }
            return null
        }
        mutableState.update { it.copy(busy = ProjectBusy.Cleaning(0f)) }
        val outcome = noiseReduction.render(file, request) { progress ->
            mutableState.update {
                if (it.busy is ProjectBusy.Cleaning) it.copy(busy = ProjectBusy.Cleaning(progress)) else it
            }
        }
        return when (outcome) {
            is NoiseReductionOutcome.Success -> outcome.cacheFile
            is NoiseReductionOutcome.Failure -> {
                mutableState.update { it.copy(error = outcome.reason) }
                null
            }
        }
    }
}
