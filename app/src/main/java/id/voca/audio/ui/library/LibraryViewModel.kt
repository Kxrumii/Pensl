package id.voca.audio.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.voca.audio.core.audio.importer.ImportResult
import id.voca.audio.core.data.ProjectItem
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.text.UiText
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryState(
    val loading: Boolean = true,
    val query: String = "",
    /** Project yang cocok dengan [query], yang terakhir diubah lebih dulu. */
    val visible: List<ProjectItem> = emptyList(),
    val total: Int = 0,
    /** `null` bila tidak ada impor yang berjalan. */
    val importProgress: Float? = null,
    val renaming: ProjectItem? = null,
    val pendingDelete: ProjectItem? = null,
    val message: UiText? = null,
    /** Diisi sesudah impor berhasil; layar membukanya lalu memanggil [LibraryViewModel.projectOpened]. */
    val openProjectId: Long? = null,
)

class LibraryViewModel(
    private val repository: ProjectRepository,
    /** Judul yang ditampilkan, termasuk untuk project tanpa judul. */
    val titleOf: (ProjectItem) -> String,
    private val copyTitle: (String) -> String,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = mutableState.asStateFlow()

    private var all: List<ProjectItem> = emptyList()
    private var importJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeAll().collect { items ->
                all = items
                mutableState.update { it.copy(loading = false, total = items.size, visible = matching(it.query)) }
            }
        }
    }

    fun setQuery(query: String) = mutableState.update { it.copy(query = query, visible = matching(query)) }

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

    /** Menjalankan satu impor. Permintaan baru diabaikan selama yang lama belum selesai. */
    fun import(run: suspend (onProgress: (Float) -> Unit) -> ImportResult) {
        if (importJob?.isActive == true) return
        mutableState.update { it.copy(importProgress = 0f, message = null) }
        importJob = viewModelScope.launch {
            try {
                val result = run { progress ->
                    mutableState.update { if (it.importProgress == null) it else it.copy(importProgress = progress) }
                }
                mutableState.update {
                    when (result) {
                        is ImportResult.Success -> it.copy(openProjectId = result.projectId)
                        is ImportResult.Failure -> it.copy(message = result.reason)
                    }
                }
            } finally {
                mutableState.update { it.copy(importProgress = null) }
            }
        }
    }

    fun cancelImport() {
        importJob?.cancel()
    }

    fun dismissMessage() = mutableState.update { it.copy(message = null) }

    fun projectOpened() = mutableState.update { it.copy(openProjectId = null) }

    private fun matching(query: String): List<ProjectItem> {
        val needle = query.trim()
        return if (needle.isEmpty()) all else all.filter { titleOf(it).contains(needle, ignoreCase = true) }
    }
}
