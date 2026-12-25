package id.voca.audio.core.audio

import id.voca.audio.R
import id.voca.audio.core.audio.importer.PcmCacheProvider
import id.voca.audio.core.text.UiText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class RecordingSessionControllerTest {

    private class FakeCapture : CaptureSource {
        override val state = MutableStateFlow(CaptureState())
        var canStart = true
        private var ended: () -> Unit = {}

        override fun startRecording(targetFile: File?, onEnded: () -> Unit) {
            ended = onEnded
            state.value = if (canStart) {
                CaptureState(isRecording = true, activeFile = targetFile)
            } else {
                CaptureState(errorMessage = UiText.of(R.string.recording_init_failed))
            }
        }

        fun endByItself() {
            state.value = CaptureState(errorMessage = UiText.of(R.string.recording_failed))
            ended()
        }

        override fun pauseRecording() = Unit
        override fun resumeRecording() = Unit
        override suspend fun stopRecordingWithResult(): CapturedAudioResult? = null
        override suspend fun cancelAndDelete() = Unit
    }

    private class FakeService : RecordingServicePort {
        override val startFailures = MutableSharedFlow<Throwable>()
        var running = false
        override fun start(): Result<Unit> {
            running = true
            return Result.success(Unit)
        }
        override fun updatePaused(paused: Boolean) = Unit
        override fun stop() {
            running = false
        }
    }

    private val capture = FakeCapture()
    private val service = FakeService()

    @Test
    fun a_recorder_that_cannot_start_leaves_no_service() = runTest {
        capture.canStart = false
        val controller = RecordingSessionController(capture, service, backgroundScope + UnconfinedTestDispatcher(testScheduler))

        controller.start(File("a.wav"))

        assertFalse(service.running)
    }

    @Test
    fun capture_that_ends_by_itself_stops_the_service() = runTest {
        val controller = RecordingSessionController(capture, service, backgroundScope + UnconfinedTestDispatcher(testScheduler))
        controller.start(File("a.wav"))
        assertTrue(service.running)

        capture.endByItself()

        assertFalse(service.running)
    }

    @Test
    fun recording_stops_before_the_longest_audio_that_can_be_opened() {
        val bytesPerSecond = AudioCaptureEngine.SAMPLE_RATE * 2L
        val openable = PcmCacheProvider.MAX_DURATION_MS / 1_000 * bytesPerSecond

        assertFalse(AudioCaptureEngine.recordingLimitReached(openable - 60 * bytesPerSecond))
        assertTrue(AudioCaptureEngine.recordingLimitReached(openable - bytesPerSecond))
    }
}
