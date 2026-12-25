package id.voca.audio.core.audio.export

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import id.voca.engine.GraphSpec
import id.voca.engine.RenderOutcome
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ExportCoordinatorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val target = FakeTarget()
    private var render: suspend (File) -> RenderOutcome = { out ->
        writeFloatWav(out, FloatArray(96_000) { 0.25f })
        RenderOutcome.Success(48_000)
    }
    private var free = Long.MAX_VALUE
    private var renders = 0
    private val started = mutableListOf<Pair<List<String>, List<String>>>()
    private val workDir by lazy { tmp.newFolder("work") }

    private class FakeTarget : ExportTarget {
        val written = mutableMapOf<String, ByteArray>()
        val created = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        var fail = false
        var failOpen = false
        var failCreate = emptySet<String>()
        var empty = true

        override fun isEmpty(uri: String) = empty

        override suspend fun write(file: File, uri: String, onOpened: () -> Unit) {
            if (failOpen) throw java.io.IOException("tidak bisa dibuka")
            onOpened()
            if (fail) throw java.io.IOException("ditolak")
            written[uri] = file.readBytes()
        }

        override fun create(treeUri: String, fileName: String, mimeType: String): String {
            if (fileName in failCreate) throw java.io.FileNotFoundException("folder hilang")
            return "$treeUri/$fileName".also { created += it }
        }

        override fun delete(uri: String) {
            deleted += uri
        }
    }

    private fun TestScope.coordinator(
        dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler),
    ): ExportCoordinator {
        val encode = EncodePath { source, out, _, _, _, _, _ -> out.writeText("aac:${source.totalFrames}") }
        val pipeline = ExportPipeline(
            plan = { _, onProgress ->
                onProgress(1f)
                RenderPlan(File("sumber"), GraphSpec(emptyList(), emptyList()), durationMs = 1_000)
            },
            render = { _, _, out, onProgress ->
                renders++
                onProgress(0.5f)
                render(out)
            },
            open = { error("tidak dipakai di tes ini") },
            encoder = AudioEncoder(mp3 = encode, mediaCodec = encode, dispatcher = UnconfinedTestDispatcher(testScheduler)),
            master = { _, _, _, _, _, _ -> error("tidak dipakai di tes ini") },
            freeBytes = { free },
        )
        return ExportCoordinator(
            scope = backgroundScope,
            produce = pipeline::produce,
            target = target,
            workDir = workDir,
            freeBytes = { free },
            onStarted = { read, write -> started += read to write },
            dispatcher = dispatcher,
        )
    }

    private fun job(codec: ExportCodec = ExportCodec.WAV, uri: String = "doc://a") =
        ExportJob(JobSource.Project(1), ExportSettings(codec), JobTarget.Document(uri), AudioMetadata("Lagu"))

    private fun folderJob(name: String) =
        ExportJob(JobSource.Project(1), ExportSettings(ExportCodec.WAV), JobTarget.Folder("tree://x", name), AudioMetadata(name))

    private fun start(coordinator: ExportCoordinator, vararg jobs: ExportJob) = coordinator.start(jobs.toList())

    private fun failure(reason: Int) = ExportState.Done(listOf(JobResult("Lagu", UiText.of(reason), projectId = 1)))

    private val ok = ExportState.Done(listOf(JobResult("Lagu", null, projectId = 1)))

    @Test
    fun wav_is_written_to_the_chosen_document() = runTest {
        val coordinator = coordinator()

        assertTrue(start(coordinator, job()))

        assertEquals(ok, coordinator.state.value)
        val out = target.written.getValue("doc://a")
        assertEquals("RIFF", String(out, 0, 4, Charsets.US_ASCII))
        assertTrue(out.size > 44 + 96_000 * 2)
        assertTrue(target.deleted.isEmpty())
        assertEquals(listOf(emptyList<String>() to listOf("doc://a")), started)
        assertTrue(workDir.listFiles()!!.isEmpty())

        coordinator.acknowledge()
        assertEquals(ExportState.Idle, coordinator.state.value)
    }

    @Test
    fun aac_goes_through_the_encoder() = runTest {
        start(coordinator(), job(ExportCodec.AAC))

        assertEquals("aac:48000", String(target.written.getValue("doc://a")))
        assertTrue(workDir.listFiles()!!.isEmpty())
    }

    @Test
    fun cancel_deletes_partial_output_and_document() = runTest {
        render = { out ->
            out.writeText("setengah")
            awaitCancellation()
        }
        val coordinator = coordinator()
        start(coordinator, job())
        assertTrue(coordinator.state.value is ExportState.Running)

        coordinator.cancel()

        assertEquals(ExportState.Cancelled(byTimeout = false), coordinator.state.value)
        assertEquals(listOf("doc://a"), target.deleted)
        assertTrue(target.written.isEmpty())
        assertTrue(workDir.listFiles()!!.isEmpty())
    }

    @Test
    fun cancel_before_the_work_starts_still_cleans_up() = runTest {
        val coordinator = coordinator(StandardTestDispatcher(testScheduler))
        start(coordinator, job())

        coordinator.cancel()
        testScheduler.runCurrent()

        assertEquals(ExportState.Cancelled(byTimeout = false), coordinator.state.value)
        assertEquals(listOf("doc://a"), target.deleted)
        assertEquals(0, renders)
    }

    @Test
    fun system_timeout_is_told_apart_from_the_cancel_button() = runTest {
        render = { awaitCancellation() }
        val coordinator = coordinator()
        start(coordinator, job())

        coordinator.cancelByTimeout()

        assertEquals(ExportState.Cancelled(byTimeout = true), coordinator.state.value)
    }

    @Test
    fun failure_reports_reason_and_deletes_output() = runTest {
        render = { RenderOutcome.Failed("graf rusak") }
        val coordinator = coordinator()

        start(coordinator, job())

        assertEquals(failure(R.string.export_failed), coordinator.state.value)
        assertEquals(listOf("doc://a"), target.deleted)
        assertTrue(workDir.listFiles()!!.isEmpty())
    }

    @Test
    fun failing_to_write_the_document_is_a_failure_too() = runTest {
        target.fail = true
        val coordinator = coordinator()

        start(coordinator, job())

        assertEquals(failure(R.string.export_failed), coordinator.state.value)
        assertEquals(listOf("doc://a"), target.deleted)
    }

    @Test
    fun too_little_space_fails_before_rendering() = runTest {
        free = 1_000
        val coordinator = coordinator()

        start(coordinator, job())

        assertEquals(failure(R.string.export_no_space), coordinator.state.value)
        assertEquals(0, renders)
    }

    @Test
    fun a_full_disk_while_writing_removes_the_half_written_document() = runTest {
        val coordinator = coordinator()
        target.fail = true
        render = { out ->
            writeFloatWav(out, FloatArray(200))
            free = 1_000
            RenderOutcome.Success(100)
        }

        start(coordinator, folderJob("a.wav"))

        assertEquals(
            ExportState.Done(listOf(JobResult("a.wav", UiText.of(R.string.export_no_space), projectId = 1))),
            coordinator.state.value,
        )
        assertEquals(listOf("tree://x/a.wav"), target.deleted)
    }

    @Test
    fun one_failing_file_does_not_stop_the_rest() = runTest {
        target.failCreate = setOf("dua.wav")
        val coordinator = coordinator()

        start(coordinator, folderJob("satu.wav"), folderJob("dua.wav"), folderJob("tiga.wav"))

        val results = (coordinator.state.value as ExportState.Done).results
        assertEquals(listOf("satu.wav", "dua.wav", "tiga.wav"), results.map { it.name })
        assertEquals(listOf(null, UiText.of(R.string.export_folder_gone), null), results.map { it.failure })
        assertEquals(setOf("tree://x/satu.wav", "tree://x/tiga.wav"), target.written.keys)
        assertTrue(target.deleted.isEmpty())
        assertEquals(listOf("tree://x"), started.single().second)
    }

    @Test
    fun cancelling_a_batch_keeps_finished_files_and_creates_no_more() = runTest {
        var count = 0
        render = { out ->
            if (count++ == 1) awaitCancellation()
            writeFloatWav(out, FloatArray(200))
            RenderOutcome.Success(100)
        }
        val coordinator = coordinator()
        start(coordinator, folderJob("satu.wav"), folderJob("dua.wav"), folderJob("tiga.wav"))
        assertEquals(1, (coordinator.state.value as ExportState.Running).index)

        coordinator.cancel()

        assertEquals(
            ExportState.Cancelled(byTimeout = false, results = listOf(JobResult("satu.wav", null, projectId = 1))),
            coordinator.state.value,
        )
        assertEquals(listOf("tree://x/satu.wav"), target.created)
        assertTrue(target.deleted.isEmpty())
    }

    @Test
    fun second_export_is_refused_while_running() = runTest {
        render = { awaitCancellation() }
        val coordinator = coordinator()
        start(coordinator, job())

        assertFalse(start(coordinator, job(uri = "doc://b")))

        // Dokumen kosong yang sudah dibuat pemilih berkas ikut dibuang.
        assertEquals(listOf("doc://b"), target.deleted)
        assertEquals(1, renders)
        coordinator.cancel()
    }

    @Test
    fun cancelling_over_an_existing_file_keeps_it() = runTest {
        target.empty = false
        render = { awaitCancellation() }
        val coordinator = coordinator()
        start(coordinator, job())

        coordinator.cancel()

        assertTrue(target.deleted.isEmpty())
    }

    @Test
    fun a_failed_write_does_not_delete_an_existing_document() = runTest {
        target.empty = false
        target.fail = true
        val coordinator = coordinator()

        start(coordinator, job())

        assertEquals(failure(R.string.export_failed), coordinator.state.value)
        assertTrue(target.deleted.isEmpty())
        assertTrue(workDir.listFiles()!!.isEmpty())
    }

    @Test
    fun a_document_filled_while_rendering_is_left_intact() = runTest {
        val oldContents = "dari aplikasi lain".encodeToByteArray()
        render = { out ->
            writeFloatWav(out, FloatArray(200))
            target.written["doc://a"] = oldContents
            target.empty = false
            RenderOutcome.Success(100)
        }
        val coordinator = coordinator()

        start(coordinator, job())

        assertEquals(failure(R.string.export_failed), coordinator.state.value)
        assertEquals(oldContents, target.written.getValue("doc://a"))
        assertTrue(target.deleted.isEmpty())
    }

    @Test
    fun a_rejected_second_export_keeps_an_existing_file() = runTest {
        render = { awaitCancellation() }
        val coordinator = coordinator()
        start(coordinator, job())
        target.empty = false

        assertFalse(start(coordinator, job(uri = "doc://b")))

        assertTrue(target.deleted.isEmpty())
    }

    private fun externalJob(name: String) = ExportJob(
        JobSource.External("content://luar/$name", name),
        ExportSettings(ExportCodec.WAV),
        JobTarget.Folder("tree://x", name),
        AudioMetadata(name),
    )

    @Test
    fun an_existing_file_that_cannot_be_opened_is_kept() = runTest {
        target.empty = false
        target.failOpen = true

        start(coordinator(), job())

        assertTrue(target.deleted.isEmpty())
    }

    @Test
    fun the_converter_report_survives_a_later_project_export() = runTest {
        val coordinator = coordinator()
        start(coordinator, externalJob("a.wav"))
        val report = coordinator.batchReport.value as ExportState.Done

        start(coordinator, job())
        coordinator.acknowledge()

        assertEquals(listOf("a.wav"), report.results.map { it.name })
        assertEquals(report, coordinator.batchReport.value)
        coordinator.acknowledgeBatch()
        assertEquals(null, coordinator.batchReport.value)
    }

    @Test
    fun a_project_export_has_no_converter_report() = runTest {
        val coordinator = coordinator()

        start(coordinator, job())

        assertEquals(null, coordinator.batchReport.value)
    }

    @Test
    fun a_stopped_converter_batch_is_marked_as_external() = runTest {
        val coordinator = coordinator(StandardTestDispatcher(testScheduler))
        start(coordinator, externalJob("a.wav"))

        coordinator.cancelByTimeout()
        testScheduler.runCurrent()

        val stopped = ExportState.Cancelled(byTimeout = true, external = true)
        assertEquals(stopped, coordinator.state.value)
        assertEquals(stopped, coordinator.batchReport.value)
    }

}
