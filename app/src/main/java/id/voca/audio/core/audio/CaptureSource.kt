package id.voca.audio.core.audio

import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Bagian [AudioCaptureEngine] yang dipakai [RecordingSessionController], dipisah supaya bisa dites di JVM. */
interface CaptureSource {
    val state: StateFlow<CaptureState>

    /** [onEnded] dipanggil dari thread perekam saat perekaman selesai, apa pun sebabnya. */
    fun startRecording(targetFile: File?, onEnded: () -> Unit)
    fun pauseRecording()
    fun resumeRecording()
    suspend fun stopRecordingWithResult(): CapturedAudioResult?
    suspend fun cancelAndDelete()
}
