package id.voca.audio.core.audio

import android.content.Context
import id.voca.audio.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Pengendali terpadu untuk AudioCaptureEngine 48 kHz dan MicrophoneRecordingService.
 */
class RecordingSessionController(
    context: Context,
    scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val captureEngine = AudioCaptureEngine(appContext, scope)

    val state: StateFlow<CaptureState> = captureEngine.state

    private val _serviceWarning = MutableStateFlow<String?>(null)

    /**
     * Pesan untuk pengguna bila foreground service gagal dimulai. Rekaman tetap dijalankan karena
     * pengguna bisa saja sedang membuka layar, tetapi bisa terhenti di latar belakang.
     */
    val serviceWarning: StateFlow<String?> = _serviceWarning.asStateFlow()

    init {
        scope.launch {
            MicrophoneRecordingService.startFailures.collect { showServiceWarning() }
        }
    }

    /** Nama berkas yang masih dipakai perekam: sedang direkam atau baru selesai dan belum dicatat. */
    fun inUseFileNames(): Set<String> =
        setOfNotNull(state.value.activeFile?.name, state.value.lastRecordedFile?.name)

    fun start(targetFile: File) {
        _serviceWarning.value = null
        MicrophoneRecordingService.start(appContext).onFailure { showServiceWarning() }
        captureEngine.startRecording(targetFile)
    }

    private fun showServiceWarning() {
        _serviceWarning.value = appContext.getString(R.string.recording_service_start_failed)
    }

    fun pause() {
        captureEngine.pauseRecording()
        if (state.value.isRecording) {
            runCatching { MicrophoneRecordingService.updatePaused(appContext, paused = true) }
        }
    }

    fun resume() {
        captureEngine.resumeRecording()
        if (state.value.isRecording) {
            runCatching { MicrophoneRecordingService.updatePaused(appContext, paused = false) }
        }
    }

    suspend fun stop(): CapturedAudioResult? {
        return try {
            captureEngine.stopRecordingWithResult()
        } finally {
            MicrophoneRecordingService.stop(appContext)
        }
    }

    suspend fun cancelAndDelete() {
        try {
            captureEngine.cancelAndDelete()
        } finally {
            MicrophoneRecordingService.stop(appContext)
        }
    }
}
