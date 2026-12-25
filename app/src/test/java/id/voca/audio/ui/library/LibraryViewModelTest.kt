package id.voca.audio.ui.library

import id.voca.audio.R
import id.voca.audio.core.audio.export.ExportTarget
import id.voca.audio.core.audio.export.Originals
import id.voca.audio.core.audio.importer.ImportResult
import id.voca.audio.core.data.FakeLibraryDao
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.AssetOrigin
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.text.UiText
import id.voca.audio.ui.export.NewDocument
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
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
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val dao = FakeLibraryDao()
    private var now = 1_000L
    private lateinit var repository: ProjectRepository
    private lateinit var files: AudioFileManager
    private val documents = mutableMapOf<String, ByteArray>()
    private val deleted = mutableListOf<String>()
    private var writeFails = false
    private var openFails = false

    private val target = object : ExportTarget {
        override suspend fun write(file: File, uri: String, onOpened: () -> Unit) {
            if (openFails) throw IOException("tidak bisa dibuka")
            onOpened()
            documents[uri] = file.readBytes()
            if (writeFails) throw IOException("penuh")
        }

        override fun create(treeUri: String, fileName: String, mimeType: String) = error("tidak dipakai")

        override fun delete(uri: String) {
            deleted += uri
        }

        override fun isEmpty(uri: String) = documents[uri]?.isNotEmpty() != true
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        files = AudioFileManager(tmp.newFolder("files"))
        repository = ProjectRepository(dao, files) { now }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun add(title: String): Long {
        now += 1_000L
        return repository.create(AssetOrigin.RECORDING, "a${now}_raw.wav", 48_000, 1, 2_000, title)
    }

    private fun viewModel() = LibraryViewModel(
        repository = repository,
        titleOf = { it.title.ifBlank { "Rekaman ${it.asset.createdAt}" } },
        copyTitle = { "$it (salinan)" },
        originals = Originals(files::resolveRecordingFile, target),
    )

    private fun LibraryViewModel.titles() = state.value.visible.map { it.title }

    private fun libraryTest(block: suspend TestScope.() -> Unit) = runTest(testBody = block)

    @Test
    fun list_shows_the_newest_first() = libraryTest {
        add("Pertama")
        add("Kedua")

        val vm = viewModel()

        assertFalse(vm.state.value.loading)
        assertEquals(listOf("Kedua", "Pertama"), vm.titles())
    }

    // Daftar menahan posisi scroll pada item teratas yang lama, jadi project baru harus diminta ditampilkan.
    @Test
    fun a_new_project_asks_the_list_to_scroll_to_the_top() = libraryTest {
        val first = add("Lama")
        val vm = viewModel()
        assertFalse(vm.state.value.revealNewest)

        add("Baru")
        assertTrue(vm.state.value.revealNewest)

        vm.newestRevealed()
        assertFalse(vm.state.value.revealNewest)

        now += 1_000L
        repository.rename(first, "Lama diubah")
        assertFalse("mengubah project lama tidak menggeser daftar", vm.state.value.revealNewest)
    }

    @Test
    fun the_first_project_in_an_empty_library_does_not_need_scrolling() = libraryTest {
        val vm = viewModel()

        add("Pertama")

        assertFalse(vm.state.value.revealNewest)
    }

    @Test
    fun search_ignores_case_and_matches_the_shown_title() = libraryTest {
        add("Sidang Akhir")
        add("")
        val vm = viewModel()

        vm.setQuery("sidANG")
        assertEquals(listOf("Sidang Akhir"), vm.titles())

        vm.setQuery("rekaman")
        assertEquals(1, vm.state.value.visible.size)
        assertEquals("", vm.state.value.visible.single().title)

        vm.setQuery("tidak ada")
        assertTrue(vm.state.value.visible.isEmpty())
        assertEquals(2, vm.state.value.total)
    }

    @Test
    fun blank_rename_is_rejected() = libraryTest {
        add("Lama")
        val vm = viewModel()

        vm.startRename(vm.state.value.visible.single())
        vm.confirmRename("   ")

        assertNotNull(vm.state.value.renaming)
        assertEquals(listOf("Lama"), vm.titles())

        vm.confirmRename("  Baru  ")

        assertNull(vm.state.value.renaming)
        assertEquals(listOf("Baru"), vm.titles())
    }

    @Test
    fun delete_asks_for_confirmation_first() = libraryTest {
        add("Lama")
        val vm = viewModel()
        val item = vm.state.value.visible.single()

        vm.askDelete(item)
        assertEquals(item, vm.state.value.pendingDelete)
        assertEquals(listOf("Lama"), vm.titles())

        vm.dismissDelete()
        assertNull(vm.state.value.pendingDelete)
        assertEquals(listOf("Lama"), vm.titles())

        vm.askDelete(item)
        vm.confirmDelete()
        assertNull(vm.state.value.pendingDelete)
        assertTrue(vm.titles().isEmpty())
    }

    @Test
    fun duplicate_adds_a_marked_copy() = libraryTest {
        val id = add("Asli")
        val vm = viewModel()
        now += 1_000L

        vm.duplicate(id)

        assertEquals(listOf("Asli (salinan)", "Asli"), vm.titles())
    }

    @Test
    fun import_shows_progress_and_opens_the_new_project() = libraryTest {
        val vm = viewModel()
        val done = CompletableDeferred<ImportResult>()

        vm.import { onProgress ->
            onProgress(0.4f)
            done.await()
        }
        assertEquals(0.4f, vm.state.value.importProgress!!, 0f)

        done.complete(ImportResult.Success(7L))

        assertNull(vm.state.value.importProgress)
        assertEquals(7L, vm.state.value.openProjectId)
        vm.projectOpened()
        assertNull(vm.state.value.openProjectId)
    }

    @Test
    fun video_import_waits_for_confirmation_before_resuming() = libraryTest {
        val vm = viewModel()
        vm.import { ImportResult.ConfirmVideo("klip.mp4", 2_000) { ImportResult.Success(7L) } }

        assertEquals("klip.mp4", vm.state.value.videoImport?.displayName)
        assertEquals(2_000L, vm.state.value.videoImport?.sizeBytes)
        assertNull(vm.state.value.openProjectId)

        vm.confirmVideoImport()

        assertNull(vm.state.value.videoImport)
        assertEquals(7L, vm.state.value.openProjectId)
    }

    @Test
    fun dismissing_video_import_skips_it_and_continues_the_batch() = libraryTest {
        val vm = viewModel()
        var audioImported = false
        vm.importAll(
            listOf(
                { ImportResult.ConfirmVideo(null, 2_000) { error("Dibatalkan") } },
                { audioImported = true; ImportResult.Success(7L) },
            ),
        )
        assertNotNull(vm.state.value.videoImport)

        vm.dismissVideoImport()

        assertNull(vm.state.value.videoImport)
        assertNull(vm.state.value.importProgress)
        assertNull(vm.state.value.message)
        assertTrue(audioImported)
    }

    @Test
    fun import_can_be_cancelled() = libraryTest {
        val vm = viewModel()
        var cancelled = false

        vm.import {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        assertNotNull(vm.state.value.importProgress)

        vm.cancelImport()

        assertTrue(cancelled)
        assertNull(vm.state.value.importProgress)
        assertNull(vm.state.value.message)
    }

    @Test
    fun only_one_import_runs_at_a_time() = libraryTest {
        val vm = viewModel()
        var second = false
        vm.import { awaitCancellation() }

        vm.import {
            second = true
            ImportResult.Success(1L)
        }

        assertFalse(second)
        vm.cancelImport()
    }

    @Test
    fun failed_import_shows_the_reason() = libraryTest {
        val vm = viewModel()

        vm.import { ImportResult.Failure(UiText.of(R.string.import_no_audio)) }

        assertEquals(UiText.of(R.string.import_no_audio), vm.state.value.message)
        assertNull(vm.state.value.openProjectId)
        vm.dismissMessage()
        assertNull(vm.state.value.message)
    }

    @Test
    fun importing_many_files_goes_on_after_one_fails() = libraryTest {
        val vm = viewModel()
        val gate = CompletableDeferred<Unit>()
        val ran = mutableListOf<Int>()
        val reason = UiText.of(R.string.import_no_audio)

        vm.importAll(
            listOf(
                { _ -> ran += 1; ImportResult.Success(1) },
                { _ -> ran += 2; ImportResult.Failure(reason) },
                { onProgress -> ran += 3; onProgress(0.5f); gate.await(); ImportResult.Success(3) },
            ),
        )
        assertEquals(2.5f / 3f, vm.state.value.importProgress!!, 0.0001f)
        gate.complete(Unit)

        assertEquals(listOf(1, 2, 3), ran)
        assertNull(vm.state.value.importProgress)
        // Banyak berkas: tetap di daftar, tidak membuka salah satu project.
        assertNull(vm.state.value.openProjectId)
        assertEquals(UiText.of(R.string.library_import_failed_fmt, 1, 3, reason), vm.state.value.message)
    }

    private suspend fun addOriginal(title: String, bytes: ByteArray?, durationMs: Long = 2_000): Long {
        now += 1_000L
        val name = "asli_$now.media"
        if (bytes != null) files.resolveRecordingFile(name).writeBytes(bytes)
        return repository.create(AssetOrigin.IMPORT, name, 48_000, 2, durationMs, title)
    }

    @Test
    fun the_original_is_saved_byte_for_byte_even_when_too_long_to_open() = libraryTest {
        val bytes = ByteArray(300_000) { (it * 7).toByte() }
        val id = addOriginal("Rapat", bytes, durationMs = 4 * 3_600_000L)
        val vm = viewModel()

        vm.saveOriginal(id, "content://tujuan")

        assertArrayEquals(bytes, documents["content://tujuan"])
        assertTrue(deleted.isEmpty())
        assertEquals(UiText.of(R.string.library_original_saved), vm.state.value.notice)
        assertEquals(0, vm.state.value.savingOriginals)
    }

    @Test
    fun failed_copy_never_deletes_a_preexisting_document() = libraryTest {
        val id = addOriginal("Rapat", ByteArray(10))
        documents["content://lama"] = byteArrayOf(1)
        writeFails = true
        viewModel().saveOriginal(id, "content://lama")
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun a_failed_copy_removes_the_half_written_document() = libraryTest {
        val id = addOriginal("Rapat", ByteArray(10))
        val vm = viewModel()
        writeFails = true

        vm.saveOriginal(id, "content://tujuan")

        assertEquals(listOf("content://tujuan"), deleted)
        assertEquals(UiText.of(R.string.library_original_failed), vm.state.value.message)
        assertNull(vm.state.value.notice)
    }

    @Test
    fun a_missing_project_or_file_leaves_no_empty_document() = libraryTest {
        val withoutFile = addOriginal("Hilang", bytes = null)
        val vm = viewModel()

        vm.saveOriginal(withoutFile, "content://a")
        vm.saveOriginal(999, "content://b")

        assertEquals(listOf("content://a", "content://b"), deleted)
    }

    @Test
    fun an_existing_document_survives_when_nothing_was_written() = libraryTest {
        val withoutFile = addOriginal("Hilang", bytes = null)
        documents["content://lama"] = byteArrayOf(1)

        viewModel().saveOriginal(withoutFile, "content://lama")

        assertTrue(deleted.isEmpty())
    }

    @Test
    fun the_suggested_name_follows_what_is_in_the_file() = libraryTest {
        addOriginal("Rapat: pagi", "RIFF\u0000\u0000\u0000\u0000WAVEfmt ".toByteArray())
        addOriginal("Rusak", byteArrayOf(1, 2, 3))
        val vm = viewModel()
        val byTitle = vm.state.value.visible.associateBy { it.title }

        assertEquals(NewDocument("Rapat- pagi.wav", "audio/wav"), vm.originalDocument(byTitle.getValue("Rapat: pagi")))
        assertEquals(NewDocument("Rusak.bin", "application/octet-stream"), vm.originalDocument(byTitle.getValue("Rusak")))
    }

    @Test
    fun an_existing_document_that_cannot_be_opened_is_kept() = libraryTest {
        val id = addOriginal("Rapat", ByteArray(10))
        documents["content://lama"] = byteArrayOf(1)
        openFails = true

        viewModel().saveOriginal(id, "content://lama")

        assertTrue(deleted.isEmpty())
    }

    @Test
    fun batch_delete_removes_selected_projects_and_keeps_shared_audio_when_copy_remains() = libraryTest {
        val a = add("Satu")
        val aCopy = repository.duplicate(a)
        repository.rename(aCopy, "Satu salinan")
        val b = add("Dua")
        val vm = viewModel()

        val fileA = dao.get(a)!!.asset.fileName
        val fileB = dao.get(b)!!.asset.fileName
        files.resolveRecordingFile(fileA).apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(1, 2)) }
        files.resolveRecordingFile(fileB).apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(3, 4)) }

        vm.toggleSelection(a)
        vm.toggleSelection(b)
        assertEquals(setOf(a, b), vm.state.value.selectedIds)

        vm.askBatchDelete()
        assertTrue(vm.state.value.pendingBatchDelete)
        vm.confirmBatchDelete()

        assertTrue(vm.state.value.selectedIds.isEmpty())
        assertFalse(vm.state.value.pendingBatchDelete)
        assertEquals(listOf("Satu salinan"), vm.titles())
        assertTrue("audio yang masih dipakai salinan tidak boleh terhapus", files.resolveRecordingFile(fileA).exists())
        assertFalse("audio proyek yang dihapus tanpa salinan harus terhapus", files.resolveRecordingFile(fileB).exists())
    }

    @Test
    fun select_all_visible_toggles_only_currently_filtered_items() = libraryTest {
        val a = add("Sketsa pagi")
        val b = add("Sketsa malam")
        add("Rapat")
        val vm = viewModel()

        vm.setQuery("sketsa")
        vm.selectAllVisible()
        assertEquals(setOf(a, b), vm.state.value.selectedIds)

        vm.selectAllVisible()
        assertTrue(vm.state.value.selectedIds.isEmpty())
    }

    @Test
    fun groups_filter_rename_move_and_delete_safely() = libraryTest {
        val a = add("Intro")
        val b = add("Outro")
        val c = add("Catatan")
        val vm = viewModel()

        vm.startCreateGroupForMove(setOf(a))
        vm.confirmCreateGroup("Musik")
        val group = vm.state.value.groups.single()
        assertEquals("Musik", group.name)
        assertEquals(group.id, dao.get(a)?.project?.groupId)

        vm.startMoveToGroup(setOf(b))
        vm.confirmMoveToGroup(group.id)
        vm.selectGroupFilter(GroupFilter.Group(group.id))
        assertEquals(setOf("Intro", "Outro"), vm.titles().toSet())

        vm.setQuery("int")
        assertEquals(listOf("Intro"), vm.titles())
        vm.setQuery("")

        vm.selectGroupFilter(GroupFilter.Ungrouped)
        assertEquals(listOf("Catatan"), vm.titles())

        vm.startRenameGroup(group)
        vm.confirmRenameGroup("Lagu")
        assertEquals("Lagu", vm.state.value.groups.single().name)

        vm.selectGroupFilter(GroupFilter.Group(group.id))
        vm.askDeleteGroup(vm.state.value.groups.single())
        vm.confirmDeleteGroup()

        assertTrue(vm.state.value.groups.isEmpty())
        assertEquals(GroupFilter.All, vm.state.value.groupFilter)
        assertEquals(3, vm.state.value.visible.size)
        assertNull(dao.get(a)?.project?.groupId)
        assertNull(dao.get(b)?.project?.groupId)
        assertNull(dao.get(c)?.project?.groupId)
    }

    @Test
    fun move_to_group_reports_uniform_for_single_or_same_group_and_mixed_for_different_groups() = libraryTest {
        val a = add("Satu")
        val b = add("Dua")
        val c = add("Tiga")
        val vm = viewModel()

        val groupId = repository.createGroup("Musik")
        repository.moveToGroup(listOf(a, b), groupId)

        // Filter aktif di "Ungrouped" supaya item `a` tidak sedang tampil di `visible` — tetap harus terbaca dari `all`.
        vm.selectGroupFilter(GroupFilter.Ungrouped)
        vm.startMoveToGroup(setOf(a))
        assertEquals(MoveGroupSelection.Uniform(groupId), vm.state.value.movingGroupSelection)

        vm.startMoveToGroup(setOf(a, b))
        assertEquals(MoveGroupSelection.Uniform(groupId), vm.state.value.movingGroupSelection)

        vm.startMoveToGroup(setOf(a, c))
        assertEquals(MoveGroupSelection.Mixed, vm.state.value.movingGroupSelection)

        vm.startMoveToGroup(setOf(c))
        assertEquals(MoveGroupSelection.Uniform(null), vm.state.value.movingGroupSelection)

        vm.dismissMoveToGroup()
        assertNull(vm.state.value.movingGroupSelection)
    }

}
