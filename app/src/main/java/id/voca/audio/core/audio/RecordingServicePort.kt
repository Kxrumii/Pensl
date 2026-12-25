package id.voca.audio.core.audio

import android.content.Context
import kotlinx.coroutines.flow.Flow

/** Foreground service mikrofon dari sudut pandang [RecordingSessionController]. */
interface RecordingServicePort {
    val startFailures: Flow<Throwable>
    fun start(): Result<Unit>
    fun updatePaused(paused: Boolean)
    fun stop()
}

class MicrophoneServicePort(context: Context) : RecordingServicePort {
    private val appContext = context.applicationContext

    override val startFailures: Flow<Throwable> get() = MicrophoneRecordingService.startFailures
    override fun start() = MicrophoneRecordingService.start(appContext)
    override fun updatePaused(paused: Boolean) {
        runCatching { MicrophoneRecordingService.updatePaused(appContext, paused) }
    }
    override fun stop() = MicrophoneRecordingService.stop(appContext)
}
