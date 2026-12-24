package id.voca.audio.ui.project

import androidx.lifecycle.ViewModelStore
import id.voca.audio.R
import id.voca.audio.core.audio.importer.SourceTooLongException
import id.voca.audio.core.audio.NoiseReductionOutcome
import id.voca.audio.core.audio.NoiseReductionPort
import id.voca.audio.core.audio.WaveformData
import id.voca.audio.core.audio.playback.AudioFocusPort
import id.voca.audio.core.audio.playback.EnginePort
import id.voca.audio.core.audio.playback.EnginePosition
import id.voca.audio.core.audio.playback.PlaybackController
import id.voca.audio.core.data.FakeLibraryDao
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.AssetOrigin
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.text.UiText
import id.voca.engine.AutoLevelResult
import id.voca.engine.GraphSpec
import id.voca.engine.NodeType
import id.voca.audio.core.project.Cleanup
import id.voca.engine.NoiseReductionRequest
import id.voca.engine.PcmCache
import id.voca.engine.StudioPresetId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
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
class ProjectViewModelTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val dao = FakeLibraryDao()
    private lateinit var repository: ProjectRepository
    private lateinit var original: File
    private lateinit var cleaned: File
    private val engine = FakeEngine()
    private val noise = FakeNoiseReduction()
    private val autoLevelCalls = mutableListOf<Pair<String, StudioPresetId>>()
    private var autoLevel: suspend () -> AutoLevelResult = { AutoLevelResult(-20.0, 3.0, -50.0, 2.0) }
    private var levelsGate: CompletableDeferred<Unit>? = null
    private var prepareFailure: Exception? = null
    private var id = 0L
    private val viewModels = ViewModelStore()
    private var vmSeq = 0

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = ProjectRepository(dao, AudioFileManager(tmp.newFolder("files"))) { 1_000L }
        original = tmp.newFile("asli.fxpc").also { PcmCache.write(it, FloatArray(48_000 * 10) { 0.1f }) }
        cleaned = tmp.newFile("nr-bersih.fxpc").also { PcmCache.write(it, FloatArray(48_000 * 10) { 0.05f }) }
        noise.output = cleaned
        id = repository.create(AssetOrigin.RECORDING, "a_raw.wav", 48_000, 1, 10_000, "Judul")
    }

    @After
    fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
    }

    private class FakeEngine : EnginePort {
        val calls = mutableListOf<String>()
        var position = 0L
        var closed = false
        override fun loadSource(file: File) { calls += "load ${file.name}" }
        override fun setGraph(spec: GraphSpec) {
            calls += "graph ${spec.nodes.size}"
        }
        override fun play() { calls += "play" }
        override fun pause() { calls += "pause" }
        override fun suspendOutput() { calls += "suspend" }
        override fun seek(frame: Long) {
            position = frame
            calls += "seek $frame"
        }
        override fun setGlobalBypass(bypass: Boolean) { calls += "bypass $bypass" }
        override fun position() = EnginePosition(position, false)
        override fun close() { closed = true }
    }

    private class FakeNoiseReduction : NoiseReductionPort {
        var request: NoiseReductionRequest? = NoiseReductionRequest(0, 30f, 1f)
        var isAvailable: Boolean = true
        lateinit var output: File
        var failure: UiText? = null
        var gate: CompletableDeferred<Unit>? = null
        var renders = 0

        override suspend fun request() = request

        override suspend fun available(request: NoiseReductionRequest) = isAvailable

        override suspend fun render(source: File, request: NoiseReductionRequest, onProgress: (Float) -> Unit): NoiseReductionOutcome {
            renders++
            onProgress(0.5f)
            gate?.await()
            failure?.let { return NoiseReductionOutcome.Failure(it) }
            return NoiseReductionOutcome.Success(output, 480_000, cacheHit = false)
        }
    }

    private object Focus : AudioFocusPort {
        override fun request() = true
        override fun abandon() = Unit
    }

    private fun viewModel(
        projectId: Long = id,
        session: androidx.lifecycle.SavedStateHandle? = null,
        register: Boolean = true,
        processedLevels: suspend (File, GraphSpec) -> WaveformData? = { _, _ -> null },
        waveformDebounceMs: Long = 400L,
    ) = ProjectViewModel(
        session = session,
        projectId = projectId,
        repository = repository,
        newPlayback = { scope -> PlaybackController(engine, Focus, scope, UnconfinedTestDispatcher()) },
        preparePcm = { _, onProgress ->
            prepareFailure?.let { throw it }
            onProgress(1f)
            original
        },
        autoLevel = { file, preset ->
            autoLevelCalls += file.name to preset
            autoLevel()
        },
        noiseReduction = noise,
        levels = {
            levelsGate?.await()
            listOf(if (it == cleaned) 0.5f else 1f)
        },
        titleOf = { it.title },
        processedLevels = processedLevels,
        waveformDebounceMs = waveformDebounceMs,
    ).also { if (register) viewModels.put("vm-${++vmSeq}", it) }

    private suspend fun project() = repository.get(id)!!

    @Test
    fun retry_does_not_commit_a_preview() = runTest {
        val vm = viewModel()
        vm.edit { it.copy(edited = true) }
        val saved = project().document
        vm.selectPreset("pendar")
        assertTrue(vm.state.value.preview)
        vm.retrySave()
        vm.cancelPreview()
        assertEquals(saved, project().document)
    }

    @Test
    fun undo_to_draft_restores_its_own_audible_graph() = runTest {
        val vm = viewModel()
        val originalDoc = vm.state.value.document!!
        val cable = originalDoc.graph.edges.single()
        vm.edit { it.insert(null, NodeType.GAIN) }
        vm.edit { originalDoc.insert(cable, NodeType.GAIN) }
        vm.undo()
        assertFalse(vm.state.value.document!!.complete)
        vm.recover()
        assertEquals(originalDoc, vm.state.value.document)
        assertEquals("graph 2", engine.calls.last())
    }

    @Test
    fun custom_studio_preset_measures_new_input_and_respects_manual_gains() = runTest {
        val vm = viewModel()
        vm.selectPreset("podcast")
        vm.edit { it.parameter(2, 0, 6f).parameter(4, 1, 1f) }
        vm.storePreset("Studio")
        val saved = vm.presets.first().single().document
        autoLevel = { AutoLevelResult(-16.0, 1.0, -43.0, -2.0) }
        val other = viewModel()
        other.userPreset(saved)
        val nodes = other.state.value.document!!.graph.nodes.associateBy { it.id }
        assertEquals(6f, nodes.getValue(2).params[0])
        assertEquals(1f, nodes.getValue(4).params[1])
        assertEquals(-43f, nodes.getValue(3).params[0])
        assertEquals(-2f, nodes.getValue(7).params[0])
    }

    @Test
    fun preset_with_new_cleanup_is_only_a_trial() = runTest {
        val vm = viewModel()
        val newDoc = vm.state.value.document!!.copy(cleanup = Cleanup.from(noise.request!!))
        vm.userPreset(newDoc.encode())
        assertTrue(vm.state.value.preview)
        assertFalse(project().nrEnabled)
        vm.cancelPreview()
        assertFalse(vm.state.value.nrEnabled)
    }

    @Test
    fun restoring_a_session_seeks_without_starting_playback() = runTest {
        val handle = androidx.lifecycle.SavedStateHandle()
        val first = viewModel(session = handle)
        first.seek(.25f)
        first.checkpoint()
        val restored = viewModel(session = handle)
        assertFalse(restored.playback.value.playing)
        assertEquals(2500L, restored.playback.value.positionMs)
    }

    @Test
    fun opening_prepares_the_source_and_waveform() = runTest {
        val vm = viewModel()

        val state = vm.state.value
        assertTrue(state.ready)
        assertNull(state.busy)
        assertEquals("Judul", state.title)
        assertEquals(listOf(1f), state.waveform)
        assertEquals(10_000L, vm.playback.value.durationMs)
        assertEquals(listOf("load asli.fxpc", "graph 2"), engine.calls)
    }

    @Test
    fun missing_project_is_reported() = runTest {
        assertTrue(viewModel(projectId = 99).state.value.missing)
    }

    @Test
    fun choosing_a_preset_saves_it_and_sets_the_graph() = runTest {
        val vm = viewModel()
        engine.calls.clear()

        vm.selectPreset("lofi")

        assertEquals("lofi", vm.state.value.presetId)
        assertEquals("lofi", project().presetId)
        assertEquals(listOf("graph 6"), engine.calls)
        assertTrue(autoLevelCalls.isEmpty())
    }

    @Test
    fun studio_preset_waits_for_auto_level() = runTest {
        val vm = viewModel()
        val measured = CompletableDeferred<AutoLevelResult>()
        autoLevel = { measured.await() }
        engine.calls.clear()

        vm.selectPreset("podcast")

        assertEquals(ProjectBusy.Analyzing, vm.state.value.busy)
        assertTrue(engine.calls.isEmpty())

        measured.complete(AutoLevelResult(-20.0, 3.0, -50.0, 2.0))

        assertNull(vm.state.value.busy)
        assertEquals(1, engine.calls.size)
        assertEquals(listOf("asli.fxpc" to StudioPresetId.PODCAST_WARM), autoLevelCalls)

        // Hasil ukur dipakai lagi untuk sumber dan preset yang sama.
        vm.selectPreset("asli")
        vm.selectPreset("podcast")
        assertEquals(1, autoLevelCalls.size)
    }

    @Test
    fun noise_reduction_loads_the_processed_cache_as_the_source() = runTest {
        val vm = viewModel()
        engine.calls.clear()

        vm.setNoiseReduction(true)

        assertTrue(vm.state.value.nrEnabled)
        assertTrue(project().nrEnabled)
        assertEquals("load nr-bersih.fxpc", engine.calls.first())
        assertEquals(listOf(0.5f), vm.state.value.waveform)

        engine.calls.clear()
        vm.setNoiseReduction(false)

        assertFalse(project().nrEnabled)
        assertEquals("load asli.fxpc", engine.calls.first())
    }

    @Test
    fun failed_noise_reduction_turns_the_switch_back_off_and_shows_why() = runTest {
        val vm = viewModel()
        noise.failure = UiText.of(R.string.nr_length_mismatch)
        engine.calls.clear()

        vm.setNoiseReduction(true)

        assertFalse(vm.state.value.nrEnabled)
        assertFalse(project().nrEnabled)
        assertEquals(UiText.of(R.string.nr_length_mismatch), vm.state.value.error)
        assertTrue(engine.calls.isEmpty())
    }

    @Test
    fun missing_model_asks_to_open_the_model_screen() = runTest {
        val vm = viewModel()
        noise.request = null

        vm.setNoiseReduction(true)

        assertTrue(vm.state.value.modelMissing)
        assertFalse(vm.state.value.nrEnabled)
        assertEquals(0, noise.renders)

        vm.dismissModelMissing()
        assertFalse(vm.state.value.modelMissing)
    }

    @Test
    fun cancelling_noise_reduction_keeps_the_original_source() = runTest {
        val vm = viewModel()
        noise.gate = CompletableDeferred()
        engine.calls.clear()

        vm.setNoiseReduction(true)
        assertEquals(ProjectBusy.Cleaning(0.5f), vm.state.value.busy)
        vm.selectPreset("lofi") // diabaikan selama masih memproses
        vm.cancelWork()

        assertNull(vm.state.value.busy)
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.nrEnabled)
        assertFalse(project().nrEnabled)
        assertEquals("asli", project().presetId)
        assertTrue(engine.calls.isEmpty())
    }

    @Test
    fun saved_noise_reduction_is_applied_on_open() = runTest {
        viewModel().setNoiseReduction(true)

        val vm = viewModel()

        assertTrue(vm.state.value.nrEnabled)
        assertEquals("load nr-bersih.fxpc", engine.calls.last { it.startsWith("load") })
    }

    @Test
    fun saved_noise_reduction_without_model_opens_the_original() = runTest {
        repository.setEffect(id, "asli", nrEnabled = true)
        noise.request = null

        val vm = viewModel()

        assertTrue(vm.state.value.ready)
        assertTrue(vm.state.value.modelMissing)
        assertFalse(vm.state.value.nrEnabled)
        assertTrue(project().nrEnabled)
        assertEquals("load asli.fxpc", engine.calls.first())
    }

    @Test
    fun switching_source_keeps_the_position_and_resumes() = runTest {
        val vm = viewModel()
        vm.seek(0.5f)
        vm.togglePlay()
        engine.calls.clear()

        try {
            vm.setNoiseReduction(true)
            assertEquals(listOf("pause", "load nr-bersih.fxpc", "graph 2", "seek 240000", "play"), engine.calls)
            assertTrue(vm.playback.value.playing)
        } finally {
            vm.pause()
        }
    }

    @Test
    fun original_reloads_raw_audio_and_undo_restores_graph() = runTest {
        val vm = viewModel()
        vm.setNoiseReduction(true)
        vm.selectPreset("pendar")
        vm.setOriginal(true)
        assertEquals("load asli.fxpc", engine.calls.last { it.startsWith("load") })
        vm.setOriginal(false)
        val initial = vm.state.value.document!!
        vm.edit { it.parameter(4, 3, 0.25f) }
        assertEquals(0.25f, viewModel().state.value.document!!.graph.nodes[4].params[3])
        vm.undo()
        assertEquals(initial, vm.state.value.document)
        vm.redo()
        assertEquals(0.25f, vm.state.value.document!!.graph.nodes[4].params[3])
    }

    @Test
    fun original_button_bypasses_the_effects() = runTest {
        val vm = viewModel()
        engine.calls.clear()

        vm.setOriginal(true)

        assertEquals(listOf("bypass true"), engine.calls)
        assertTrue(vm.playback.value.original)
    }

    @Test
    fun failed_analysis_still_applies_the_preset() = runTest {
        val vm = viewModel()
        autoLevel = { throw IllegalStateException("render gagal") }
        engine.calls.clear()

        vm.selectPreset("podcast")

        assertNull(vm.state.value.busy)
        assertNotNull(vm.state.value.error)
        assertEquals("podcast", project().presetId)
        assertEquals(1, engine.calls.size)
    }

    @Test
    fun unreadable_source_leaves_the_screen_with_a_message() = runTest {
        val vm = ProjectViewModel(
            projectId = id,
            repository = repository,
            newPlayback = { scope -> PlaybackController(engine, Focus, scope, UnconfinedTestDispatcher()) },
            preparePcm = { _, _ -> throw java.io.IOException("hilang") },
            autoLevel = { _, _ -> awaitCancellation() },
            noiseReduction = noise,
            levels = { emptyList() },
            titleOf = { it.title },
        )

        assertFalse(vm.state.value.ready)
        assertNull(vm.state.value.busy)
        assertEquals(UiText.of(R.string.project_open_failed), vm.state.value.error)
    }

    @Test
    fun cancelling_after_the_source_changed_keeps_the_switch_in_step() = runTest {
        val vm = viewModel()
        levelsGate = CompletableDeferred()
        engine.calls.clear()

        vm.setNoiseReduction(true)
        vm.cancelWork()

        assertEquals("load nr-bersih.fxpc", engine.calls.first())
        assertTrue(vm.state.value.nrEnabled)
        assertTrue(project().nrEnabled)
    }

    @Test
    fun cancelling_analysis_keeps_the_previous_preset() = runTest {
        val vm = viewModel()
        autoLevel = { awaitCancellation() }
        engine.calls.clear()

        vm.selectPreset("podcast")
        vm.cancelWork()

        assertNull(vm.state.value.busy)
        assertEquals("asli", vm.state.value.presetId)
        assertEquals("asli", project().presetId)
        assertTrue(engine.calls.isEmpty())
    }

    @Test
    fun project_with_noise_reduction_is_usable_while_processing_and_can_be_cancelled() = runTest {
        repository.saveDocument(id, 0, "asli", true, "GTCRN_SIMPLE", null)
        noise.gate = CompletableDeferred()

        val vm = viewModel()

        assertTrue(vm.state.value.ready)
        assertTrue(vm.state.value.busy is ProjectBusy.Cleaning)
        assertEquals("load asli.fxpc", engine.calls.first())
        vm.togglePlay()
        assertTrue(vm.playback.value.playing)
        vm.pause()  // loop posisi berjalan di waktu virtual, jadi harus dihentikan

        vm.cancelWork()

        assertFalse(vm.state.value.nrEnabled)
        assertTrue(project().nrEnabled)
        assertNull(vm.state.value.busy)
    }

    @Test
    fun leaving_while_processing_keeps_noise_reduction_saved() = runTest {
        repository.saveDocument(id, 0, "asli", true, "GTCRN_SIMPLE", null)
        noise.gate = CompletableDeferred()
        val store = ViewModelStore()
        store.put("project", viewModel(register = false))

        store.clear()

        assertTrue(project().nrEnabled)
    }

    @Test
    fun a_recording_over_the_limit_says_so() = runTest {
        prepareFailure = SourceTooLongException()

        val vm = viewModel()

        assertFalse(vm.state.value.ready)
        assertEquals(UiText.of(R.string.project_too_long), vm.state.value.error)
    }

    @Test
    fun legacy_pendar_document_keeps_source_playable_and_allows_explicit_upgrade() = runTest {
        val legacy = """
            V1 pendar false false
            N 0 0 false
            N 1 1 false
            N 2 35 false mix=0.5
            E 0 2 0
            E 2 1 0
        """.trimIndent()
        repository.saveDocument(id, 0, "pendar", false, null, legacy)

        val vm = viewModel()

        assertTrue(vm.state.value.ready)
        assertTrue(vm.state.value.unsupportedDocument)
        assertTrue(vm.state.value.legacyPendarDocument)
        assertNull(vm.state.value.document)
        assertEquals(legacy, project().document)
        vm.togglePlay()
        assertTrue(vm.playback.value.playing)
        vm.pause()

        vm.adoptLatestPendar()

        assertFalse(vm.state.value.unsupportedDocument)
        assertEquals("pendar", vm.state.value.document?.preset)
        assertTrue(vm.state.value.document?.graph?.nodes?.any { it.type == NodeType.SHIMMER } == true)
    }

    @Test
    fun unresolved_model_recovers_automatically_when_model_becomes_available() = runTest {
        repository.saveDocument(id, 0, "asli", true, "GTCRN_SIMPLE", null)
        noise.isAvailable = false

        val vm = viewModel()

        assertTrue(vm.state.value.unresolved)
        noise.isAvailable = true
        vm.recheckUnresolvedModel()

        assertFalse(vm.state.value.unresolved)
        assertTrue(vm.state.value.nrEnabled)
    }

    @Test
    fun draft_nr_change_keeps_room_summary_aligned_with_audible_revision() = runTest {
        val vm = viewModel()
        vm.edit { it.copy(graph = it.graph.copy(edges = emptyList())) }
        vm.setNoiseReduction(true)

        assertTrue(project().nrEnabled)
        assertEquals("GTCRN_SIMPLE", project().nrModel)

        val reopened = viewModel()
        assertTrue(reopened.state.value.nrEnabled)
        assertFalse(reopened.state.value.unresolved)
    }

    @Test
    fun finish_gesture_refreshes_waveform_tail_and_clears_stale_on_null() = runTest {
        var calls = 0
        var nextTotalMs = 23_000L
        var returnNull = false
        val vm = viewModel(
            waveformDebounceMs = 0L,
            processedLevels = { _, _ ->
                calls++
                if (returnNull) null else WaveformData(listOf(0.4f), 10_000L, nextTotalMs, processed = true)
            },
        )
        vm.selectPreset("pendar")
        val afterPreset = calls
        assertEquals(23_000L, vm.state.value.waveformData?.totalDurationMs)

        // Moving node coordinates alone must not trigger processed waveform rendering.
        vm.edit { it.copy(positions = mapOf(0 to androidx.compose.ui.geometry.Offset(16f, 16f))) }
        assertEquals(afterPreset, calls)

        // finishGesture fast path must refresh duration/waveform.
        val shimmer = vm.state.value.document!!.graph.nodes.single { it.type == NodeType.SHIMMER }
        nextTotalMs = 10_500L
        vm.finishGesture(shimmer.id, 3, 0.34f)
        assertTrue(calls > afterPreset)
        assertEquals(10_500L, vm.state.value.waveformData?.totalDurationMs)

        // Returning null clears stale processed waveform back to clean/raw fallback.
        returnNull = true
        vm.finishGesture(shimmer.id, 3, 0.50f)
        assertEquals(10_000L, vm.state.value.waveformData?.totalDurationMs)
    }
}
