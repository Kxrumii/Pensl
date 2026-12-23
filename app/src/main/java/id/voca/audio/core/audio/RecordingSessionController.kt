package id.voca.audio.core.audio

import id.voca.audio.core.text.UiText
import android.content.Context
import id.voca.audio.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/**
 * Pengendali terpadu untuk AudioCaptureEngine 48 kHz dan MicrophoneRecordingService.
 */
class RecordingSessionController(
    private val captureEngine: CaptureSource,
    private val service: RecordingServicePort,
    scope: CoroutineScope,
) : RecorderPort {
    constructor(context: Context, scope: CoroutineScope) :
        this(AudioCaptureEngine(context.applicationContext, scope), MicrophoneServicePort(context), scope)

    override val state: StateFlow<CaptureState> = captureEngine.state

    private val _serviceWarning = MutableStateFlow<UiText?>(null)

    /**
     * Peringatan untuk pengguna selama merekam. Dua sumbernya: foreground service gagal dimulai
     * (rekaman tetap berjalan selama layar terbuka, tetapi bisa terhenti di latar belakang), dan
     * mikrofon dibisukan sistem karena dipakai aplikasi lain (rekaman tetap jalan, tetapi hening).
     */
    override val recordingWarning: StateFlow<UiText?> =
        combine(_serviceWarning, state.map { it.micSilenced }.distinctUntilChanged()) { service, silenced ->
            service ?: if (silenced) UiText.of(R.string.recording_mic_silenced) else null
        }.stateIn(scope, SharingStarted.Eagerly, null)

    init {
        scope.launch {
            service.startFailures.collect { showServiceWarning() }
        }
    }

    /** Nama berkas yang masih dipakai perekam: sedang direkam atau baru selesai dan belum dicatat. */
    fun inUseFileNames(): Set<String> =
        setOfNotNull(state.value.activeFile?.name, state.value.lastRecordedFile?.name)

    override fun start(targetFile: File) {
        _serviceWarning.value = null
        captureEngine.startRecording(targetFile) { service.stop() }
        // Service hanya dimulai kalau perekaman benar-benar jalan, supaya tidak ada notifikasi tanpa rekaman.
        if (!state.value.isRecording) return
        service.start().onFailure { showServiceWarning() }
        // Bisa saja sudah berhenti sendiri sebelum service sempat dimulai.
        if (!state.value.isRecording) service.stop()
    }

    private fun showServiceWarning() {
        _serviceWarning.value = UiText.of(R.string.recording_service_start_failed)
    }

    override fun pause() {
        captureEngine.pauseRecording()
        if (state.value.isRecording) {
            service.updatePaused(true)
        }
    }

    override fun resume() {
        captureEngine.resumeRecording()
        if (state.value.isRecording) {
            service.updatePaused(false)
        }
    }

    override suspend fun stop(): CapturedAudioResult? {
        return try {
            captureEngine.stopRecordingWithResult()
        } finally {
            service.stop()
        }
    }

    override suspend fun cancelAndDelete() {
        try {
            captureEngine.cancelAndDelete()
        } finally {
            service.stop()
        }
    }
}
