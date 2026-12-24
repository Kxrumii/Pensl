package id.voca.audio.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.voca.audio.R
import id.voca.audio.core.audio.AudioCaptureEngine
import id.voca.audio.core.audio.RecorderPort
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.AssetOrigin
import id.voca.audio.core.text.UiText
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

data class RecordState(
    val recording: Boolean = false,
    val paused: Boolean = false,
    val elapsedMs: Long = 0L,
    val level: Float = 0f,
    val waveformHistory: List<Float> = emptyList(),
    val saving: Boolean = false,
    val error: UiText? = null,
    val warning: UiText? = null,
    /** Diisi sesudah rekaman tercatat; layar membukanya. */
    val savedProjectId: Long? = null,
)

/**
 * Layar rekam. Perekam hidup di tingkat aplikasi, jadi rekaman yang masih berjalan diambil alih saat layar dibuka
 * lagi, dan rekaman yang berhenti sendiri karena galat tetap dicatat. Saat idle, sisa durasi rekaman sebelumnya
 * dari mesin tidak ditampilkan supaya layar siap merekam selalu mulai bersih dari 0:00.
 */
class RecordViewModel(
    private val recorder: RecorderPort,
    private val repository: ProjectRepository,
    private val newFile: () -> File,
) : ViewModel() {
    private val mutableState = MutableStateFlow(RecordState())
    val state: StateFlow<RecordState> = mutableState.asStateFlow()

    private val saving = Mutex()

    init {
        viewModelScope.launch {
            recorder.state.collect { capture ->
                mutableState.update { prev ->
                    val active = capture.isRecording
                    val holdingSave = prev.saving || prev.savedProjectId != null
                    val nextHistory = when {
                        active && !capture.isPaused -> {
                            val clamped = capture.levelNormalized.coerceIn(0f, 1f)
                            (prev.waveformHistory + clamped).takeLast(MAX_WAVE_SAMPLES)
                        }
                        active -> prev.waveformHistory
                        holdingSave -> prev.waveformHistory
                        else -> emptyList()
                    }
                    prev.copy(
                        recording = active,
                        paused = capture.isPaused,
                        elapsedMs = if (active || holdingSave) capture.elapsedMs else 0L,
                        level = if (active && !capture.isPaused) capture.levelNormalized else 0f,
                        waveformHistory = nextHistory,
                        error = capture.errorMessage ?: prev.error,
                    )
                }
                val file = capture.lastRecordedFile
                if (capture.errorMessage != null && !capture.isRecording && file != null) save(file, capture.elapsedMs)
            }
        }
        viewModelScope.launch {
            recorder.recordingWarning.collect { warning -> mutableState.update { it.copy(warning = warning) } }
        }
    }

    fun start() {
        if (mutableState.value.recording || mutableState.value.saving) return
        mutableState.update {
            it.copy(
                error = null,
                savedProjectId = null,
                elapsedMs = 0L,
                level = 0f,
                waveformHistory = emptyList(),
            )
        }
        recorder.start(newFile())
    }

    fun togglePause() {
        if (!mutableState.value.recording) return
        if (mutableState.value.paused) recorder.resume() else recorder.pause()
    }

    fun stop() {
        if (mutableState.value.saving) return
        mutableState.update { it.copy(saving = true) }
        viewModelScope.launch {
            // Menutup layar di tengah penyimpanan tidak boleh meninggalkan rekaman yang belum tercatat.
            withContext(NonCancellable) {
                try {
                    recorder.stop()?.let { save(it.file, it.durationMs) }
                } finally {
                    // Pertahankan status saving bila project sudah tersimpan agar tombol Rekam tidak berkedip sebelum pindah layar.
                    mutableState.update {
                        if (it.savedProjectId != null) it else it.copy(saving = false)
                    }
                }
            }
        }
    }

    fun cancel() {
        // Layar langsung ditutup sesudah ini, jadi penghapusannya tidak boleh ikut dibatalkan.
        viewModelScope.launch { withContext(NonCancellable) { recorder.cancelAndDelete() } }
    }

    private suspend fun save(file: File, durationMs: Long) = saving.withLock {
        if (!file.exists() || repository.hasAsset(file.name)) return@withLock
        try {
            val id = repository.create(
                origin = AssetOrigin.RECORDING,
                fileName = file.name,
                sampleRateHz = AudioCaptureEngine.SAMPLE_RATE,
                channelCount = 1,
                durationMs = durationMs,
                title = "",
            )
            mutableState.update { it.copy(savedProjectId = id) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Berkasnya tetap ada, jadi dipulihkan saat aplikasi dibuka lagi.
            mutableState.update { it.copy(error = UiText.of(R.string.record_save_failed)) }
        }
    }

    private companion object {
        const val MAX_WAVE_SAMPLES = 140
    }
}
