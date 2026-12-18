package id.voca.audio.ui.review

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.voca.audio.core.data.local.MarkerSource
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.TimelineMarkerEntity
import id.voca.audio.core.data.local.ValidatedMarkerType
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PracticeReviewUiState(
    val session: RecordingSessionEntity? = null,
    val audioFile: File? = null,
    val noteInput: String = "",
    val generalNotesInput: String = "",
    val selfRatingInput: Int? = null,
    val playbackSpeed: Float = 1.0f,
    val statusNotice: UiText? = null,
)

class PracticeReviewViewModel(
    private val sessionId: Long,
    private val sessionRepository: RecordingSessionRepository,
    private val audioFileManager: AudioFileManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PracticeReviewUiState())
    val uiState: StateFlow<PracticeReviewUiState> = _uiState.asStateFlow()

    val markersFlow = sessionRepository.observeMarkers(sessionId)

    init {
        reloadSession()
    }

    fun reloadSession() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { sessionRepository.getById(sessionId) }
            if (loaded != null) {
                val resolvedAudio = (loaded.studioAudioFileName ?: loaded.rawAudioFileName).let { name ->
                    runCatching { audioFileManager.resolveRecordingFile(name) }.getOrNull()
                }?.takeIf { it.exists() }

                _uiState.update { state ->
                    val isFirstLoad = state.session == null
                    state.copy(
                        session = loaded,
                        audioFile = resolvedAudio,
                        generalNotesInput = if (isFirstLoad) loaded.generalNotes else state.generalNotesInput,
                        selfRatingInput = if (isFirstLoad) loaded.selfRating else state.selfRatingInput,
                    )
                }
            }
        }
    }

    fun updateNoteInput(value: String) {
        _uiState.update { it.copy(noteInput = value) }
    }

    fun updateGeneralNotes(value: String) {
        _uiState.update { it.copy(generalNotesInput = value) }
    }

    fun selectRating(rating: Int) {
        _uiState.update { it.copy(selfRatingInput = rating) }
    }

    fun setPlaybackSpeed(speed: Float) {
        _uiState.update { it.copy(playbackSpeed = speed.coerceIn(0.75f, 1.5f)) }
    }

    fun addTimestampNote(positionMs: Long) {
        val currentSession = _uiState.value.session ?: return
        val text = _uiState.value.noteInput.trim()
        if (text.isEmpty()) return

        _uiState.update { it.copy(noteInput = "") }
        viewModelScope.launch {
            sessionRepository.addMarker(
                TimelineMarkerEntity(
                    sessionId = currentSession.id,
                    timestampMs = positionMs,
                    durationMs = 0L,
                    type = ValidatedMarkerType.USER_NOTE.name,
                    source = MarkerSource.USER.name,
                    label = text,
                ),
            )
        }
    }

    fun deleteMarker(markerId: Long) {
        viewModelScope.launch {
            sessionRepository.deleteMarker(markerId)
        }
    }

    fun saveEvaluation(savedNotice: UiText = UiText.of(R.string.review_notes_saved)) {
        val currentSession = _uiState.value.session ?: return
        val state = _uiState.value
        viewModelScope.launch {
            val updated = currentSession.copy(
                selfRating = state.selfRatingInput,
                generalNotes = state.generalNotesInput.trim(),
            )
            withContext(Dispatchers.IO) {
                sessionRepository.updateSession(updated)
            }
            _uiState.update {
                it.copy(
                    session = updated,
                    statusNotice = savedNotice,
                )
            }
        }
    }

    companion object {
        val PLAYBACK_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f)

        fun factory(sessionId: Long, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    PracticeReviewViewModel(
                        sessionId = sessionId,
                        sessionRepository = container.sessionRepository,
                        audioFileManager = container.audioFileManager,
                    ) as T
            }
    }
}
