package id.voca.audio.ui.library

import id.voca.audio.R
import id.voca.audio.core.audio.importer.ImportResult
import id.voca.audio.core.data.FakeLibraryDao
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.AssetOrigin
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.text.UiText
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val dao = FakeLibraryDao()
    private var now = 1_000L
    private lateinit var repository: ProjectRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = ProjectRepository(dao, AudioFileManager(tmp.newFolder("files"))) { now }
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
}
