package id.voca.audio.core.audio.export

import id.voca.audio.R
import id.voca.audio.core.audio.NoiseReductionOutcome
import id.voca.audio.core.audio.NoiseReductionPort
import id.voca.audio.core.data.FakeLibraryDao
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.AssetOrigin
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.text.UiText
import id.voca.engine.AutoLevelResult
import id.voca.engine.NoiseReductionRequest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ExportPlannerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var repository: ProjectRepository
    private var request: NoiseReductionRequest? = NoiseReductionRequest(0, 30f, 1f)
    private val measured = mutableListOf<String>()

    private val noise = object : NoiseReductionPort {
        override suspend fun request() = this@ExportPlannerTest.request
        override suspend fun render(source: File, request: NoiseReductionRequest, onProgress: (Float) -> Unit) =
            NoiseReductionOutcome.Success(File("bersih"), 480_000, cacheHit = true)
    }

    @Before
    fun setUp() {
        repository = ProjectRepository(FakeLibraryDao(), AudioFileManager(tmp.newFolder("files"))) { 1_000L }
    }

    private fun planner() = ExportPlanner(
        repository = repository,
        preparePcm = { _, _ -> File("asli") },
        noiseReduction = noise,
        autoLevel = { file, _ ->
            measured += file.name
            AutoLevelResult(-20.0, 3.0, -50.0, 2.0)
        },
    )

    private suspend fun project(preset: String, nr: Boolean): Long {
        val id = repository.create(AssetOrigin.RECORDING, "a_raw.wav", 48_000, 1, 10_000, "Judul")
        repository.setEffect(id, preset, nr)
        return id
    }

    @Test
    fun plan_follows_the_saved_preset() = runTest {
        val plan = planner().plan(project("lofi", nr = false)) {}

        assertEquals("asli", plan.source.name)
        assertEquals(10_000L, plan.durationMs)
        assertEquals(EffectPresets.graph(EffectPresets.byId("lofi"), null).nodes.size, plan.graph.nodes.size)
        assertEquals(emptyList<String>(), measured)
    }

    @Test
    fun noise_reduction_and_studio_levels_are_applied_in_that_order() = runTest {
        val id = project("podcast", nr = false)
        repository.saveDocument(id, repository.get(id)!!.revision, "podcast", true, "GTCRN_SIMPLE", null)
        val plan = planner().plan(id) {}

        assertEquals("bersih", plan.source.name)
        assertEquals(listOf("bersih"), measured)
    }

    @Test
    fun missing_model_stops_the_export_with_a_reason() = runTest {
        val id = project("asli", nr = true)
        request = null

        try {
            planner().plan(id) {}
            fail("harusnya gagal")
        } catch (e: ExportException) {
            assertEquals(UiText.of(R.string.export_model_missing), e.reason)
        }
    }

    @Test
    fun legacy_pendar_document_reports_unsupported_format() = runTest {
        val id = project("pendar", nr = false)
        val legacy = """
            V1 pendar false false
            N 0 0 false
            N 1 1 false
            N 2 35 false mix=0.5
            E 0 2 0
            E 2 1 0
        """.trimIndent()
        repository.saveDocument(id, repository.get(id)!!.revision, "pendar", false, null, legacy)

        try {
            planner().plan(id) {}
            fail("harusnya gagal")
        } catch (e: ExportException) {
            assertEquals(UiText.of(R.string.export_unsupported_document), e.reason)
        }
    }
}
