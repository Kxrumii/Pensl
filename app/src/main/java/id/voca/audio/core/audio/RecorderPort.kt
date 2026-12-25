package id.voca.audio.core.audio

import id.voca.audio.core.text.UiText
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Bagian [RecordingSessionController] yang dipakai layar rekam, dipisah supaya bisa dites di JVM. */
interface RecorderPort {
    val state: StateFlow<CaptureState>
    val recordingWarning: StateFlow<UiText?>
    fun start(targetFile: File)
    fun pause()
    fun resume()
    suspend fun stop(): CapturedAudioResult?
    suspend fun cancelAndDelete()
}
