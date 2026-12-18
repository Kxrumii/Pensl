package id.voca.audio.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.voca.audio.core.canvas.SessionSummary
import id.voca.audio.core.data.local.PracticeSessionEntity
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.repository.PracticeSessionRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.di.AppContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class SessionReviewUiState(
    val loaded: Boolean = false,
    val session: PracticeSessionEntity? = null,
    val projectTitle: String? = null,
    val takes: List<RecordingSessionEntity> = emptyList(),
    val summary: SessionSummary = SessionSummary.of(emptyList(), null),
)

class SessionReviewViewModel(
    sessionId: Long,
    sessions: PracticeSessionRepository,
    private val projects: ProjectRepository,
) : ViewModel() {

    val uiState: StateFlow<SessionReviewUiState> = combine(
        sessions.observeSession(sessionId),
        sessions.observeTakes(sessionId),
    ) { session, takes ->
        val title = session?.projectId?.let { projects.getById(it)?.title }
        SessionReviewUiState(
            loaded = true,
            session = session,
            projectTitle = title,
            takes = takes.sortedBy { it.takeIndex ?: Int.MAX_VALUE },
            summary = SessionSummary.of(takes, session?.targetDurationSecSnapshot),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionReviewUiState())

    companion object {
        fun factory(sessionId: Long, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SessionReviewViewModel(
                        sessionId = sessionId,
                        sessions = container.practiceSessionRepository,
                        projects = container.projectRepository,
                    ) as T
            }
    }
}
