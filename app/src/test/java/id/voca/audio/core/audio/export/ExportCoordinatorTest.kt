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
    private var started = 0
    private val workDir by lazy { tmp.newFolder("work") }

    private class FakeTarget : ExportTarget {
        val written = mutableMapOf<String, ByteArray>()
        val deleted = mutableListOf<String>()
        var fail = false
        var empty = true

        override fun isEmpty(uri: String) = empty

        override suspend fun write(file: File, uri: String) {
            if (fail) throw java.io.IOException("ditolak")
            written[uri] = file.readBytes()
        }

        override fun delete(uri: String) {
            deleted += uri
        }
    }

    private fun TestScope.coordinator(
        dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler),
    ) = ExportCoordinator(
        scope = backgroundScope,
        plan = { _, onProgress ->
            onProgress(1f)
            RenderPlan(File("sumber"), GraphSpec(emptyList(), emptyList()), durationMs = 1_000)
        },
        render = { _, _, out, onProgress ->
            renders++
            onProgress(0.5f)
            render(out)
        },
        encodeM4a = { pcm16, out -> out.writeBytes("m4a:${pcm16.length()}".toByteArray()) },
        target = target,
        workDir = workDir,
        freeBytes = { free },
        onStarted = { started++ },
        dispatcher = dispatcher,
    )

    private fun request(format: ExportFormat = ExportFormat.WAV16, uri: String = "doc://a") =
        ExportRequest(projectId = 1, format = format, target = uri)

    @Test
    fun wav_is_written_to_the_chosen_document() = runTest {
        val coordinator = coordinator()

        assertTrue(coordinator.start(request()))

        assertEquals(ExportState.Done(1), coordinator.state.value)
        assertEquals(44 + 96_000 * 2, target.written.getValue("doc://a").size)
        assertTrue(target.deleted.isEmpty())
        assertEquals(1, started)
        assertTrue(workDir.listFiles()!!.isEmpty())

        coordinator.acknowledge()
        assertEquals(ExportState.Idle, coordinator.state.value)
    }

    @Test
    fun m4a_goes_through_the_encoder() = runTest {
        val coordinator = coordinator()

        coordinator.start(request(ExportFormat.M4A))

        assertEquals("m4a:${44 + 96_000 * 2}", String(target.written.getValue("doc://a")))
        assertTrue(workDir.listFiles()!!.isEmpty())
    }

    @Test
    fun cancel_deletes_partial_output_and_document() = runTest {
        render = { out ->
            out.writeText("setengah")
            awaitCancellation()
        }
        val coordinator = coordinator()
        coordinator.start(request())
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
        coordinator.start(request())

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
        coordinator.start(request())

        coordinator.cancelByTimeout()

        assertEquals(ExportState.Cancelled(byTimeout = true), coordinator.state.value)
    }

    @Test
    fun failure_reports_reason_and_deletes_output() = runTest {
        render = { RenderOutcome.Failed("graf rusak") }
        val coordinator = coordinator()

        coordinator.start(request())

        assertEquals(ExportState.Failed(1, UiText.of(R.string.export_failed)), coordinator.state.value)
        assertEquals(listOf("doc://a"), target.deleted)
        assertTrue(workDir.listFiles()!!.isEmpty())
    }

    @Test
    fun failing_to_write_the_document_is_a_failure_too() = runTest {
        target.fail = true
        val coordinator = coordinator()

        coordinator.start(request())

        assertTrue(coordinator.state.value is ExportState.Failed)
        assertEquals(listOf("doc://a"), target.deleted)
    }

    @Test
    fun too_little_space_fails_before_rendering() = runTest {
        free = 1_000
        val coordinator = coordinator()

        coordinator.start(request())

        assertEquals(ExportState.Failed(1, UiText.of(R.string.export_no_space)), coordinator.state.value)
        assertEquals(0, renders)
    }

    @Test
    fun second_export_is_refused_while_running() = runTest {
        render = { awaitCancellation() }
        val coordinator = coordinator()
        coordinator.start(request())

        assertFalse(coordinator.start(request(uri = "doc://b")))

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
        coordinator.start(request())

        coordinator.cancel()

        assertTrue(target.deleted.isEmpty())
    }

    @Test
    fun an_existing_file_that_was_half_overwritten_is_deleted() = runTest {
        target.empty = false
        target.fail = true

        coordinator().start(request())

        assertEquals(listOf("doc://a"), target.deleted)
    }

    @Test
    fun a_rejected_second_export_keeps_an_existing_file() = runTest {
        render = { awaitCancellation() }
        val coordinator = coordinator()
        coordinator.start(request())
        target.empty = false

        assertFalse(coordinator.start(request(uri = "doc://b")))

        assertTrue(target.deleted.isEmpty())
    }
}
