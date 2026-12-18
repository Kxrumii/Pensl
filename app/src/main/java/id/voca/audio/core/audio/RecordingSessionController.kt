package id.voca.audio.core.audio

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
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

    fun start(targetFile: File) {
        runCatching { MicrophoneRecordingService.start(appContext) }
        captureEngine.startRecording(targetFile)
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
