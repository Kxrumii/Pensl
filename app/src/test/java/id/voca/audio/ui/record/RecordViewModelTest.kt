package id.voca.audio.ui.record

import id.voca.audio.R
import id.voca.audio.core.audio.CaptureState
import id.voca.audio.core.audio.CapturedAudioResult
import id.voca.audio.core.audio.RecorderPort
import id.voca.audio.core.data.FakeLibraryDao
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.text.UiText
import id.voca.dsp.WavCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class RecordViewModelTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val dao = FakeLibraryDao()
    private lateinit var files: AudioFileManager
    private lateinit var repository: ProjectRepository
    private val recorder = FakeRecorder()
    private var next = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        files = AudioFileManager(tmp.newFolder("files"))
        repository = ProjectRepository(dao, files) { 5_000L }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private class FakeRecorder : RecorderPort {
        override val state = MutableStateFlow(CaptureState())
        override val recordingWarning = MutableStateFlow<UiText?>(null)

        override fun start(targetFile: File) {
            state.value = CaptureState(isRecording = true, activeFile = targetFile)
        }

        override fun pause() {
            state.value = state.value.copy(isPaused = true)
        }

        override fun resume() {
            state.value = state.value.copy(isPaused = false)
        }

        /** Menulis dua detik audio, lalu keadaan berubah seperti perekam asli. */
        private fun finish(error: UiText? = null): File {
            val file = state.value.activeFile!!
            WavCodec.writeMono16Bit(file, FloatArray(96_000), 48_000)
            state.value = CaptureState(lastRecordedFile = file, elapsedMs = 2_000, errorMessage = error)
            return file
        }

        override suspend fun stop(): CapturedAudioResult? {
            if (!state.value.isRecording) return null
            val file = finish()
            return CapturedAudioResult(file, 2_000, file.length(), 48_000)
        }

        override suspend fun cancelAndDelete() {
            state.value.activeFile?.delete()
            state.value = CaptureState()
        }

        fun fail() {
            finish(error = UiText.of(R.string.recording_failed))
        }
    }

    private fun viewModel() = RecordViewModel(
        recorder = recorder,
        repository = repository,
        newFile = { files.resolveRecordingFile("rec_${next++}_raw.wav") },
    )

    @Test
    fun stopping_creates_one_recording_project() = runTest {
        val vm = viewModel()

        vm.start()
        assertTrue(vm.state.value.recording)
        vm.togglePause()
        assertTrue(vm.state.value.paused)
        vm.togglePause()
        vm.stop()

        val project = dao.projects.values.single()
        val asset = dao.assets.values.single()
        assertEquals("RECORDING", asset.origin)
        assertEquals("rec_0_raw.wav", asset.fileName)
        assertEquals(2_000L, asset.durationMs)
        assertEquals("", project.title)
        assertEquals(project.id, vm.state.value.savedProjectId)
        assertFalse(vm.state.value.recording)
    }

    @Test
    fun cancelling_creates_nothing() = runTest {
        val vm = viewModel()

        vm.start()
        vm.cancel()

        assertTrue(dao.projects.isEmpty())
        assertFalse(files.resolveRecordingFile("rec_0_raw.wav").exists())
        assertNull(vm.state.value.savedProjectId)
        assertFalse(vm.state.value.recording)
    }

    @Test
    fun interrupted_recording_is_saved_as_a_project() = runTest {
        val vm = viewModel()
        vm.start()

        recorder.fail()

        assertEquals("rec_0_raw.wav", dao.assets.values.single().fileName)
        assertEquals(1, dao.projects.size)
        assertEquals(UiText.of(R.string.recording_failed), vm.state.value.error)
        assertNotNull(vm.state.value.savedProjectId)

        // Layar dibuka lagi saat keadaan perekam masih sama: tidak dicatat dua kali.
        val again = viewModel()
        assertEquals(1, dao.projects.size)
        assertNull(again.state.value.savedProjectId)
    }

    @Test
    fun recorder_warning_is_shown() = runTest {
        val vm = viewModel()
        vm.start()

        recorder.recordingWarning.value = UiText.of(R.string.recording_mic_silenced)

        assertEquals(UiText.of(R.string.recording_mic_silenced), vm.state.value.warning)
    }

    @Test
    fun a_recording_that_is_still_running_is_picked_up() = runTest {
        recorder.start(files.resolveRecordingFile("rec_lama_raw.wav"))

        val vm = viewModel()

        assertTrue(vm.state.value.recording)
        vm.stop()
        assertEquals("rec_lama_raw.wav", dao.assets.values.single().fileName)
    }

    @Test
    fun stale_elapsed_time_from_finished_recording_is_hidden_when_idle() = runTest {
        recorder.state.value = CaptureState(isRecording = false, elapsedMs = 10_000L, levelNormalized = 0.7f)

        val vm = viewModel()

        assertEquals(0L, vm.state.value.elapsedMs)
        assertEquals(0f, vm.state.value.level, 0f)
        assertTrue(vm.state.value.waveformHistory.isEmpty())
    }

    @Test
    fun saving_stays_active_once_project_id_is_set_to_avoid_button_flash() = runTest {
        val vm = viewModel()

        vm.start()
        vm.stop()

        assertNotNull(vm.state.value.savedProjectId)
        assertTrue(vm.state.value.saving)
    }
}
