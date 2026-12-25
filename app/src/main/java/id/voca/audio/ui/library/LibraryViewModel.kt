package id.voca.audio.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.voca.audio.R
import id.voca.audio.core.audio.export.FileNamePattern
import id.voca.audio.core.audio.export.ORIGINAL_HEAD_BYTES
import id.voca.audio.core.audio.export.Originals
import id.voca.audio.core.audio.export.originalType
import id.voca.audio.core.audio.importer.ImportResult
import id.voca.audio.core.data.ProjectItem
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.ProjectGroupEntity
import id.voca.audio.core.text.UiText
import id.voca.audio.ui.export.NewDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed interface GroupFilter {
    data object All : GroupFilter
    data object Ungrouped : GroupFilter
    data class Group(val id: Long) : GroupFilter
}

sealed interface MoveGroupSelection {
    data class Uniform(val groupId: Long?) : MoveGroupSelection
    data object Mixed : MoveGroupSelection
}

data class LibraryState(
    val loading: Boolean = true,
    val query: String = "",
    /** Project yang cocok dengan [query] dan [groupFilter], yang terakhir diubah lebih dulu. */
    val visible: List<ProjectItem> = emptyList(),
    val total: Int = 0,
    val groups: List<ProjectGroupEntity> = emptyList(),
    val groupFilter: GroupFilter = GroupFilter.All,
    val selectedIds: Set<Long> = emptySet(),
    val pendingBatchDelete: Boolean = false,
    val movingProjectIds: Set<Long>? = null,
    val movingGroupSelection: MoveGroupSelection? = null,
    val creatingGroup: Boolean = false,
    val creatingGroupAndMoving: Set<Long>? = null,
    val renamingGroup: ProjectGroupEntity? = null,
    val pendingDeleteGroup: ProjectGroupEntity? = null,
    /** `null` bila tidak ada impor yang berjalan. */
    val importProgress: Float? = null,
    val renaming: ProjectItem? = null,
    val pendingDelete: ProjectItem? = null,
    val message: UiText? = null,
    /** Diisi sesudah impor berhasil; layar membukanya lalu memanggil [LibraryViewModel.projectOpened]. */
    val openProjectId: Long? = null,
    val openIsSample: Boolean = false,
    /** Kabar baik singkat, misalnya salinan sudah tersimpan. */
    val notice: UiText? = null,
    val savingOriginals: Int = 0,
    /** Ada project baru; layar menggulir ke atas lalu memanggil [LibraryViewModel.newestRevealed]. */
    val revealNewest: Boolean = false,
    val videoImport: VideoImportPrompt? = null,
)

data class VideoImportPrompt(val displayName: String?, val sizeBytes: Long)

/** Satu impor yang belum dijalankan. */
typealias ImportRun = suspend (onProgress: (Float) -> Unit) -> ImportResult

class LibraryViewModel(
    private val repository: ProjectRepository,
    /** Judul yang ditampilkan, termasuk untuk project tanpa judul. */
    val titleOf: (ProjectItem) -> String,
    private val copyTitle: (String) -> String,
    private val originals: Originals,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = mutableState.asStateFlow()

    private var all: List<ProjectItem> = emptyList()
    private var newestId = 0L
    private var importJob: Job? = null
    private var videoDecision: CompletableDeferred<Boolean>? = null

    init {
        viewModelScope.launch {
            repository.observeAll().collect { items ->
                val newest = items.maxOfOrNull { it.id } ?: 0L
                val added = all.isNotEmpty() && newest > newestId
                newestId = maxOf(newestId, newest)
                all = items
                val existingIds = items.mapTo(mutableSetOf()) { it.id }
                mutableState.update {
                    val prunedSelection = it.selectedIds.intersect(existingIds)
                    it.copy(
                        loading = false,
                        total = items.size,
                        selectedIds = prunedSelection,
                        pendingBatchDelete = it.pendingBatchDelete && prunedSelection.isNotEmpty(),
                        movingGroupSelection = it.movingProjectIds?.let(::groupSelectionOf),
                        visible = matching(it.query, it.groupFilter),
                        revealNewest = it.revealNewest || added,
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.observeGroups().collect { groups ->
                val groupIds = groups.mapTo(mutableSetOf()) { it.id }
                mutableState.update {
                    val filter = if (it.groupFilter is GroupFilter.Group && it.groupFilter.id !in groupIds) {
                        GroupFilter.All
                    } else {
                        it.groupFilter
                    }
                    it.copy(
                        groups = groups,
                        groupFilter = filter,
                        visible = matching(it.query, filter),
                    )
                }
            }
        }
    }

    fun setQuery(query: String) = mutableState.update {
        it.copy(query = query, visible = matching(query, it.groupFilter))
    }

    fun selectGroupFilter(filter: GroupFilter) = mutableState.update {
        it.copy(groupFilter = filter, visible = matching(it.query, filter))
    }

    fun toggleSelection(id: Long) = mutableState.update {
        val next = if (id in it.selectedIds) it.selectedIds - id else it.selectedIds + id
        it.copy(selectedIds = next, pendingBatchDelete = it.pendingBatchDelete && next.isNotEmpty())
    }

    fun selectAllVisible() = mutableState.update {
        val visibleIds = it.visible.mapTo(mutableSetOf()) { item -> item.id }
        val allSelected = visibleIds.isNotEmpty() && visibleIds.all { id -> id in it.selectedIds }
        it.copy(selectedIds = if (allSelected) emptySet() else it.selectedIds + visibleIds)
    }

    fun clearSelection() = mutableState.update { it.copy(selectedIds = emptySet(), pendingBatchDelete = false) }

    fun askBatchDelete() = mutableState.update {
        if (it.selectedIds.isEmpty()) it else it.copy(pendingBatchDelete = true)
    }

    fun dismissBatchDelete() = mutableState.update { it.copy(pendingBatchDelete = false) }

    fun confirmBatchDelete() {
        val ids = mutableState.value.selectedIds
        if (ids.isEmpty()) return
        mutableState.update { it.copy(selectedIds = emptySet(), pendingBatchDelete = false) }
        viewModelScope.launch { repository.deleteAll(ids) }
    }

    fun startCreateGroup() = mutableState.update { it.copy(creatingGroup = true, creatingGroupAndMoving = null) }

    fun startCreateGroupForMove(ids: Set<Long>) = mutableState.update {
        it.copy(movingProjectIds = null, movingGroupSelection = null, creatingGroup = true, creatingGroupAndMoving = ids)
    }

    fun dismissCreateGroup() = mutableState.update { it.copy(creatingGroup = false, creatingGroupAndMoving = null) }

    fun confirmCreateGroup(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val moveIds = mutableState.value.creatingGroupAndMoving
        mutableState.update {
            it.copy(
                creatingGroup = false,
                creatingGroupAndMoving = null,
                selectedIds = if (moveIds != null) emptySet() else it.selectedIds,
            )
        }
        viewModelScope.launch {
            val newId = repository.createGroup(trimmed)
            if (newId != 0L && !moveIds.isNullOrEmpty()) {
                repository.moveToGroup(moveIds, newId)
            }
        }
    }

    fun startRenameGroup(group: ProjectGroupEntity) = mutableState.update { it.copy(renamingGroup = group) }

    fun dismissRenameGroup() = mutableState.update { it.copy(renamingGroup = null) }

    fun confirmRenameGroup(name: String) {
        val group = mutableState.value.renamingGroup ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        mutableState.update { it.copy(renamingGroup = null) }
        viewModelScope.launch { repository.renameGroup(group.id, trimmed) }
    }

    fun askDeleteGroup(group: ProjectGroupEntity) = mutableState.update { it.copy(pendingDeleteGroup = group) }

    fun dismissDeleteGroup() = mutableState.update { it.copy(pendingDeleteGroup = null) }

    fun confirmDeleteGroup() {
        val group = mutableState.value.pendingDeleteGroup ?: return
        mutableState.update { it.copy(pendingDeleteGroup = null) }
        viewModelScope.launch { repository.deleteGroup(group.id) }
    }

    fun startMoveToGroup(ids: Set<Long>) = mutableState.update {
        if (ids.isEmpty()) it else it.copy(movingProjectIds = ids, movingGroupSelection = groupSelectionOf(ids))
    }

    fun dismissMoveToGroup() = mutableState.update { it.copy(movingProjectIds = null, movingGroupSelection = null) }

    fun confirmMoveToGroup(groupId: Long?) {
        val ids = mutableState.value.movingProjectIds ?: return
        mutableState.update { it.copy(movingProjectIds = null, movingGroupSelection = null, selectedIds = emptySet()) }
        viewModelScope.launch { repository.moveToGroup(ids, groupId) }
    }

    private fun groupSelectionOf(ids: Set<Long>): MoveGroupSelection {
        val distinctGroups = all.asSequence().filter { it.id in ids }.map { it.groupId }.distinct().toList()
        return if (distinctGroups.size == 1) {
            MoveGroupSelection.Uniform(distinctGroups.first())
        } else {
            MoveGroupSelection.Mixed
        }
    }

    fun startRename(item: ProjectItem) = mutableState.update { it.copy(renaming = item) }

    fun dismissRename() = mutableState.update { it.copy(renaming = null) }

    /** Judul kosong diabaikan, dialognya tetap terbuka. */
    fun confirmRename(title: String) {
        val item = mutableState.value.renaming ?: return
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        mutableState.update { it.copy(renaming = null) }
        viewModelScope.launch { repository.rename(item.id, trimmed) }
    }

    fun duplicate(id: Long) {
        val source = all.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            val copy = repository.duplicate(id)
            if (copy != 0L) repository.rename(copy, copyTitle(titleOf(source)))
        }
    }

    fun askDelete(item: ProjectItem) = mutableState.update { it.copy(pendingDelete = item) }

    fun dismissDelete() = mutableState.update { it.copy(pendingDelete = null) }

    fun confirmDelete() {
        val item = mutableState.value.pendingDelete ?: return
        mutableState.update { it.copy(pendingDelete = null) }
        viewModelScope.launch { repository.delete(item.id) }
    }

    fun import(run: ImportRun) = importAll(listOf(run))

    fun importSample(run: ImportRun) = importAll(listOf(run), fromSample = true)

    /**
     * Menjalankan impor satu per satu; yang gagal tidak menghentikan sisanya. Permintaan baru diabaikan selama
     * yang lama belum selesai.
     */
    fun importAll(runs: List<ImportRun>, fromSample: Boolean = false) {
        if (runs.isEmpty() || importJob?.isActive == true) return
        mutableState.update { it.copy(importProgress = 0f, message = null) }
        importJob = viewModelScope.launch {
            try {
                val results = runs.mapIndexed { index, run ->
                    fun report(progress: Float) {
                        val total = (index + progress) / runs.size
                        mutableState.update { if (it.importProgress == null) it else it.copy(importProgress = total) }
                    }
                    report(0f)
                    var result = run(::report)
                    while (result is ImportResult.ConfirmVideo) {
                        if (!awaitVideoConfirmation(result)) return@mapIndexed null
                        result = result.resume(::report)
                    }
                    result
                }
                val failures = results.filterIsInstance<ImportResult.Failure>()
                mutableState.update {
                    if (runs.size == 1) {
                        when (val result = results.single()) {
                            is ImportResult.Success -> it.copy(openProjectId = result.projectId, openIsSample = fromSample)
                            is ImportResult.Failure -> it.copy(message = result.reason)
                            else -> it
                        }
                    } else if (failures.isNotEmpty()) {
                        val reason = failures.first().reason
                        val message = UiText.of(R.string.library_import_failed_fmt, failures.size, runs.size, reason)
                        it.copy(message = message)
                    } else {
                        it
                    }
                }
            } finally {
                mutableState.update { it.copy(importProgress = null) }
            }
        }
    }

    private suspend fun awaitVideoConfirmation(result: ImportResult.ConfirmVideo): Boolean {
        val decision = CompletableDeferred<Boolean>()
        videoDecision = decision
        mutableState.update { it.copy(videoImport = VideoImportPrompt(result.displayName, result.sizeBytes)) }
        return try {
            decision.await()
        } finally {
            videoDecision = null
            mutableState.update { it.copy(videoImport = null) }
        }
    }

    fun confirmVideoImport() {
        videoDecision?.complete(true)
    }

    fun dismissVideoImport() {
        videoDecision?.complete(false)
    }

    fun cancelImport() {
        importJob?.cancel()
    }

    fun dismissMessage() = mutableState.update { it.copy(message = null, notice = null) }

    /** Nama dan jenis yang diusulkan untuk salinan berkas asli [item]. */
    fun originalDocument(item: ProjectItem): NewDocument {
        val head = runCatching {
            originals.file(item.asset.fileName).inputStream().use { input ->
                val buffer = ByteArray(ORIGINAL_HEAD_BYTES)
                var size = 0
                while (size < buffer.size) {
                    val n = input.read(buffer, size, buffer.size - size)
                    if (n < 0) break
                    size += n
                }
                buffer.copyOf(size)
            }
        }.getOrDefault(ByteArray(0))
        val type = originalType(head)
        val name = FileNamePattern.apply(FileNamePattern.DEFAULT, titleOf(item), preset = "", date = LocalDate.now())
        return NewDocument("$name.${type.extension}", type.mimeType)
    }

    /**
     * Menyalin berkas asli project [id] apa adanya ke [targetUri], termasuk yang terlalu panjang untuk dibuka.
     * Bersihkan hanya tujuan yang masih kosong ketika operasi dimulai.
     */
    fun saveOriginal(id: Long, targetUri: String) {
        mutableState.update { it.copy(savingOriginals = it.savingOriginals + 1, message = null, notice = null) }
        viewModelScope.launch {
            var initiallyEmpty = false
            var writing = false
            var done = false
            try {
                initiallyEmpty = originals.documents.isEmpty(targetUri)
                val asset = checkNotNull(repository.get(id)).asset
                val file = originals.file(asset.fileName)
                check(file.isFile)
                check(!initiallyEmpty || originals.documents.isEmpty(targetUri))
                repository.holdSource(asset).use {
                    originals.documents.write(file, targetUri) { writing = true }
                }
                done = true
                mutableState.update { it.copy(notice = UiText.of(R.string.library_original_saved)) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(message = UiText.of(R.string.library_original_failed)) }
            } finally {
                if (!done && initiallyEmpty && (writing || originals.documents.isEmpty(targetUri))) originals.documents.delete(targetUri)
                mutableState.update { it.copy(savingOriginals = it.savingOriginals - 1) }
            }
        }
    }

    fun projectOpened() = mutableState.update { it.copy(openProjectId = null, openIsSample = false) }

    fun newestRevealed() = mutableState.update { it.copy(revealNewest = false) }

    private fun matching(query: String, filter: GroupFilter): List<ProjectItem> {
        val byGroup = when (filter) {
            GroupFilter.All -> all
            GroupFilter.Ungrouped -> all.filter { it.groupId == null }
            is GroupFilter.Group -> all.filter { it.groupId == filter.id }
        }
        val needle = query.trim()
        return if (needle.isEmpty()) byGroup else byGroup.filter { titleOf(it).contains(needle, ignoreCase = true) }
    }
}
