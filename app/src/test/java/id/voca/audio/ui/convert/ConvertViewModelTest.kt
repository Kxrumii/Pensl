package id.voca.audio.ui.convert

import androidx.lifecycle.SavedStateHandle
import id.voca.audio.R
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportJob
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.ExportState
import id.voca.audio.core.audio.export.JobResult
import id.voca.audio.core.audio.export.JobSource
import id.voca.audio.core.audio.export.JobTarget
import id.voca.audio.core.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ConvertViewModelTest {
    private val started = mutableListOf<List<ExportJob>>()
    private var accept = true

    private fun model(handle: SavedStateHandle = SavedStateHandle()) = ConvertViewModel(
        savedState = handle,
        startExport = { jobs ->
            started += jobs
            accept
        },
        today = { LocalDate.of(2026, 3, 7) },
    )

    private fun file(id: Int, name: String) = ConvertFile("content://luar/$id", name)

    private val settings = ExportSettings(ExportCodec.MP3)

    @Test
    fun restored_metadata_requires_access_before_starting() {
        val handle = SavedStateHandle()
        val original = model(handle)
        val source = file(1, "lagu.wav")
        original.add(listOf(source))
        original.setFolder("content://folder")

        val restored = model(handle)
        assertEquals(listOf(source), restored.state.value.files)
        assertEquals("content://folder", restored.state.value.folder)
        assertFalse(restored.state.value.canStart)

        restored.checkRestoredAccess(setOf(source.uri), "content://folder")
        assertTrue(restored.state.value.canStart)
    }

    @Test
    fun restored_files_can_be_reselected_for_a_new_grant() {
        val handle = SavedStateHandle()
        val source = file(1, "lagu.wav")
        model(handle).add(listOf(source))

        val restored = model(handle)
        restored.setFolder("content://folder")
        assertEquals(setOf(source.uri), restored.state.value.filesNeedingAccess)
        restored.add(listOf(source))

        assertEquals(listOf(source), restored.state.value.files)
        assertTrue(restored.state.value.canStart)
    }

    @Test
    fun oversized_identifiers_are_rejected_and_names_are_bounded() {
        val handle = SavedStateHandle()
        val model = model(handle)
        val largeUri = "content://luar/" + "x".repeat(100_000)
        val safeUri = file(1, "x".repeat(100_000))
        model.add(listOf(ConvertFile(largeUri, "besar.wav"), safeUri))
        model.setFolder(largeUri)

        assertEquals(1, model.state.value.rejectedFiles)
        assertEquals(listOf(safeUri.uri), model(handle).state.value.files.map { it.uri })
        assertTrue(model(handle).state.value.files.single().displayName.length <= 256)
        assertNull(model(handle).state.value.folder)
    }

    @Test
    fun files_are_added_once_and_can_be_removed() {
        val model = model()

        model.add(listOf(file(1, "a.wav"), file(2, "b.wav")))
        model.add(listOf(file(2, "b.wav"), file(3, "c.mp4"), file(3, "c.mp4")))
        assertEquals(listOf("a.wav", "b.wav", "c.mp4"), model.state.value.files.map { it.displayName })

        model.remove("content://luar/2")
        assertEquals(listOf("a.wav", "c.mp4"), model.state.value.files.map { it.displayName })
    }

    @Test
    fun starting_needs_both_files_and_a_folder() {
        val model = model()
        assertFalse(model.state.value.canStart)

        model.add(listOf(file(1, "a.wav")))
        assertFalse(model.state.value.canStart)
        model.start(settings, "{judul}", artist = "", album = "")
        assertTrue(started.isEmpty())

        model.setFolder("content://folder")
        assertTrue(model.state.value.canStart)
        model.remove("content://luar/1")
        assertFalse(model.state.value.canStart)
    }

    @Test
    fun each_file_becomes_a_job_with_its_own_name() {
        val model = model()
        model.add(listOf(file(1, "Lagu.wav"), file(2, "lagu.m4a"), file(3, "Lagu.mp4"), file(4, "Lagu (2).ogg")))
        model.setFolder("content://folder")

        model.start(settings, "{judul}", artist = "Ani", album = "Demo")

        val jobs = started.single()
        assertEquals(
            listOf("Lagu.mp3", "lagu (2).mp3", "Lagu (3).mp3", "Lagu (2) (2).mp3"),
            jobs.map { (it.target as JobTarget.Folder).fileName },
        )
        assertEquals(List(4) { "content://folder" }, jobs.map { (it.target as JobTarget.Folder).treeUri })
        assertEquals(JobSource.External("content://luar/1", "Lagu.wav"), jobs[0].source)
        assertEquals("Lagu", jobs[0].metadata.title)
        assertEquals("Ani", jobs[0].metadata.artist)
        assertEquals("Demo", jobs[0].metadata.album)
        assertEquals(settings, jobs[0].settings)
    }

    @Test
    fun the_name_pattern_applies_to_every_file() {
        val model = model()
        model.add(listOf(file(1, "a.wav")))
        model.setFolder("content://folder")

        model.start(settings, "{tanggal} {judul} {preset}", "", "")

        assertEquals("2026-03-07 a.mp3", (started.single().single().target as JobTarget.Folder).fileName)
    }

    @Test
    fun the_report_lists_failures_with_their_reason() {
        val broken = JobResult("rusak.wav", UiText.of(R.string.import_unreadable))
        val results = listOf(JobResult("a.wav", null), broken)

        assertEquals(ConvertReport(saved = 1, failed = listOf(broken), cancelled = false), convertReport(ExportState.Done(results)))
        assertEquals(
            ConvertReport(saved = 1, failed = emptyList(), cancelled = true),
            convertReport(ExportState.Cancelled(byTimeout = false, results = results.take(1))),
        )
        // Ekspor project bukan urusan layar ini.
        assertNull(convertReport(ExportState.Done(listOf(JobResult("Lagu", null, projectId = 1)))))
        assertNull(convertReport(ExportState.Idle))
        // Dibatalkan sebelum satu pun selesai: tidak perlu laporan, kecuali sistem yang menghentikan.
        assertNull(convertReport(ExportState.Cancelled(byTimeout = false)))
        assertEquals(
            ConvertReport(saved = 0, failed = emptyList(), cancelled = true, byTimeout = true),
            convertReport(ExportState.Cancelled(byTimeout = true)),
        )
    }

    @Test
    fun a_batch_is_capped_and_says_so() {
        val model = model()

        model.add(List(ConvertViewModel.MAX_FILES) { file(it, "$it.wav") })
        assertFalse(model.state.value.limitHit)

        model.add(listOf(file(500, "lebih.wav")))
        assertEquals(ConvertViewModel.MAX_FILES, model.state.value.files.size)
        assertTrue(model.state.value.limitHit)

        model.remove("content://luar/0")
        assertFalse(model.state.value.limitHit)
    }

    @Test
    fun closing_the_report_keeps_only_the_files_that_did_not_make_it() {
        val model = model()
        model.add(listOf(file(1, "a.wav"), file(2, "b.wav"), file(3, "c.wav")))
        model.setFolder("content://folder")
        model.start(settings, "{judul}", "", "")
        model.add(listOf(file(4, "d.wav")))

        // Dibatalkan sesudah dua berkas: yang kedua gagal, yang ketiga belum sempat.
        model.finished(listOf(JobResult("a.wav", null), JobResult("b.wav", UiText.of(R.string.export_failed))))

        assertEquals(listOf("b.wav", "c.wav", "d.wav"), model.state.value.files.map { it.displayName })
    }

    @Test
    fun a_refused_start_does_not_forget_the_earlier_batch() {
        val model = model()
        model.add(listOf(file(1, "a.wav")))
        model.setFolder("content://folder")
        model.start(settings, "{judul}", "", "")
        accept = false
        model.add(listOf(file(2, "b.wav")))
        model.start(settings, "{judul}", "", "")

        model.finished(listOf(JobResult("a.wav", null)))

        assertEquals(listOf("b.wav"), model.state.value.files.map { it.displayName })
    }
}
