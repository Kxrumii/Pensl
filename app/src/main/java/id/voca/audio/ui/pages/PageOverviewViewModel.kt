package id.voca.audio.ui.pages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.ToolType
import id.voca.audio.core.data.repository.CanvasRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.di.AppContainer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Ringkasan satu halaman untuk daftar Page Overview. [number] dimulai dari 1. */
data class PageRow(
    val id: Long,
    val number: Int,
    val title: String,
    val tools: List<ToolType>,
    val isFirst: Boolean,
    val isLast: Boolean,
)

data class PageOverviewUiState(
    val project: ProjectEntity? = null,
    val pages: List<PageRow> = emptyList(),
    val canDelete: Boolean = false,
    val loaded: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class PageOverviewViewModel(
    private val projectId: Long,
    private val projectRepository: ProjectRepository,
    private val canvasRepository: CanvasRepository,
) : ViewModel() {

    private val project = MutableStateFlow<ProjectEntity?>(null)

    val uiState: StateFlow<PageOverviewUiState> = combine(
        project,
        canvasRepository.observePages(projectId).flatMapLatest { pages ->
            if (pages.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(pages.map { page -> canvasRepository.observeTools(page.id) }) { toolLists ->
                    pages.mapIndexed { index, page ->
                        PageRow(
                            id = page.id,
                            number = index + 1,
                            title = page.title,
                            tools = toolLists[index].mapNotNull { tool -> ToolType.entries.firstOrNull { it.name == tool.type } },
                            isFirst = index == 0,
                            isLast = index == pages.lastIndex,
                        )
                    }
                }
            }
        },
    ) { project, rows ->
        PageOverviewUiState(project = project, pages = rows, canDelete = rows.size > 1, loaded = project != null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PageOverviewUiState())

    init {
        viewModelScope.launch {
            val loaded = projectRepository.getById(projectId)
            project.update { loaded }
            // Project yang dibuat sebelum ada halaman (atau dari editor) tetap punya minimal satu halaman.
            if (loaded != null) canvasRepository.ensureDefaultPage(loaded)
        }
    }

    fun addPage() = viewModelScope.launch { canvasRepository.addPage(projectId) }

    fun addPageFromPreset(code: String) = viewModelScope.launch { canvasRepository.addPageFromPreset(projectId, code) }

    fun applyPreset(pageId: Long, code: String) = viewModelScope.launch { canvasRepository.applyPresetToEmptyPage(pageId, code) }

    fun rename(pageId: Long, title: String) = viewModelScope.launch { canvasRepository.renamePage(pageId, title) }

    fun move(pageId: Long, delta: Int) = viewModelScope.launch { canvasRepository.movePage(pageId, delta) }

    fun duplicate(pageId: Long) = viewModelScope.launch { canvasRepository.duplicatePage(pageId) }

    fun delete(pageId: Long) = viewModelScope.launch { canvasRepository.deletePage(pageId) }

    companion object {
        fun factory(projectId: Long, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    PageOverviewViewModel(
                        projectId = projectId,
                        projectRepository = container.projectRepository,
                        canvasRepository = container.canvasRepository,
                    ) as T
            }
    }
}
