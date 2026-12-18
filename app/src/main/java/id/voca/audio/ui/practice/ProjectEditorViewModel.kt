package id.voca.audio.ui.practice

import id.voca.audio.R
import id.voca.audio.core.text.UiText
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.voca.audio.core.data.local.PracticePresetEntity
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.ReferenceType
import id.voca.audio.core.data.repository.CanvasRepository
import id.voca.audio.core.data.repository.PracticePresetRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ProjectEditorUiState(
    val presets: List<PracticePresetEntity> = emptyList(),
    val existingProject: ProjectEntity? = null,
    val selectedPresetId: Long? = null,
    val title: String = "",
    val description: String = "",
    val targetMinutesText: String = "5",
    val targetSecondsText: String = "0",
    val scriptText: String = "",
    val referenceType: ReferenceType = ReferenceType.NONE,
    val referenceFileName: String? = null,
    val referenceDisplayName: String? = null,
    val statusNotice: UiText? = null,
    val isCompleted: Boolean = false,
)

class ProjectEditorViewModel(
    private val projectId: Long,
    private val presetRepository: PracticePresetRepository,
    private val projectRepository: ProjectRepository,
    private val audioFileManager: AudioFileManager,
    private val canvasRepository: CanvasRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProjectEditorUiState())
    val uiState: StateFlow<ProjectEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            presetRepository.observeAll().collect { presets ->
                _uiState.update { state ->
                    if (projectId == 0L && state.selectedPresetId == null && presets.isNotEmpty()) {
                        val first = presets.first()
                        state.copy(
                            presets = presets,
                            selectedPresetId = first.id,
                            targetMinutesText = (first.defaultTargetDurationSec / 60).toString(),
                            targetSecondsText = (first.defaultTargetDurationSec % 60).toString(),
                        )
                    } else {
                        state.copy(presets = presets)
                    }
                }
            }
        }

        if (projectId > 0L) {
            viewModelScope.launch {
                val loaded = withContext(Dispatchers.IO) { projectRepository.getById(projectId) }
                if (loaded != null) {
                    _uiState.update {
                        it.copy(
                            existingProject = loaded,
                            selectedPresetId = loaded.presetId,
                            title = loaded.title,
                            description = loaded.description,
                            targetMinutesText = (loaded.targetDurationSec / 60).toString(),
                            targetSecondsText = (loaded.targetDurationSec % 60).toString(),
                            scriptText = loaded.scriptText,
                            referenceType = runCatching { ReferenceType.valueOf(loaded.referenceType) }
                                .getOrDefault(ReferenceType.NONE),
                            referenceFileName = loaded.referenceFileName,
                            referenceDisplayName = loaded.referenceDisplayName,
                        )
                    }
                }
            }
        }
    }

    fun selectPreset(preset: PracticePresetEntity) {
        _uiState.update { state ->
            if (projectId == 0L) {
                state.copy(
                    selectedPresetId = preset.id,
                    targetMinutesText = (preset.defaultTargetDurationSec / 60).toString(),
                    targetSecondsText = (preset.defaultTargetDurationSec % 60).toString(),
                )
            } else {
                state.copy(selectedPresetId = preset.id)
            }
        }
    }

    fun updateTitle(value: String) {
        _uiState.update { it.copy(title = value) }
    }

    fun updateDescription(value: String) {
        _uiState.update { it.copy(description = value) }
    }

    fun updateTargetMinutes(value: String) {
        _uiState.update { it.copy(targetMinutesText = value.filter { ch -> ch.isDigit() }) }
    }

    fun updateTargetSeconds(value: String) {
        _uiState.update { it.copy(targetSecondsText = value.filter { ch -> ch.isDigit() }) }
    }

    fun updateScriptText(value: String) {
        _uiState.update { it.copy(scriptText = value) }
    }

    fun importReference(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                resolveReferenceMetadata(appContext, uri)
            }
            if (resolved == null) {
                _uiState.update {
                    it.copy(statusNotice = UiText.of(R.string.project_ref_unsupported))
                }
                return@launch
            }
            val (type, ext, displayName) = resolved
            runCatching {
                audioFileManager.importReferenceUri(appContext, uri, ext)
            }.onSuccess { importedFile ->
                val state = _uiState.value
                val oldFileName = state.referenceFileName
                if (oldFileName != null && oldFileName != state.existingProject?.referenceFileName) {
                    audioFileManager.deleteReferenceFileSafely(oldFileName)
                }
                _uiState.update {
                    it.copy(
                        referenceType = type,
                        referenceFileName = importedFile.name,
                        referenceDisplayName = displayName,
                        statusNotice = UiText.of(R.string.project_ref_saved_fmt, displayName),
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusNotice = UiText.of(R.string.project_ref_copy_failed_fmt, err.message ?: "")) }
            }
        }
    }

    fun clearReference() {
        val state = _uiState.value
        val fileToRemove = state.referenceFileName
        if (fileToRemove != null && fileToRemove != state.existingProject?.referenceFileName) {
            audioFileManager.deleteReferenceFileSafely(fileToRemove)
        }
        _uiState.update {
            it.copy(
                referenceType = ReferenceType.NONE,
                referenceFileName = null,
                referenceDisplayName = null,
            )
        }
    }

    fun saveProject() {
        val state = _uiState.value
        if (state.title.isBlank()) return
        val mins = state.targetMinutesText.toIntOrNull() ?: 0
        val secs = (state.targetSecondsText.toIntOrNull() ?: 0).coerceIn(0, 59)
        val totalDurationSec = (mins * 60 + secs).coerceAtLeast(10)

        viewModelScope.launch {
            val oldRef = state.existingProject?.referenceFileName
            if (oldRef != null && oldRef != state.referenceFileName) {
                withContext(Dispatchers.IO) {
                    audioFileManager.deleteReferenceFileSafely(oldRef)
                }
            }
            val now = System.currentTimeMillis()
            val entity = ProjectEntity(
                id = state.existingProject?.id ?: 0L,
                presetId = state.selectedPresetId,
                title = state.title.trim(),
                description = state.description.trim(),
                scriptText = state.scriptText,
                targetDurationSec = totalDurationSec,
                referenceType = state.referenceType.name,
                referenceFileName = state.referenceFileName,
                referenceDisplayName = state.referenceDisplayName,
                createdAt = state.existingProject?.createdAt ?: now,
                updatedAt = now,
            )
            withContext(Dispatchers.IO) {
                val savedId = projectRepository.saveProject(entity)
                // Project baru langsung punya satu halaman bawaan yang diturunkan dari isinya.
                canvasRepository.ensureDefaultPage(entity.copy(id = savedId))
            }
            _uiState.update { it.copy(isCompleted = true) }
        }
    }

    fun deleteProject() {
        if (projectId <= 0L) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                projectRepository.deleteProjectWithReference(projectId)
            }
            _uiState.update { it.copy(isCompleted = true) }
        }
    }

    private fun resolveReferenceMetadata(
        context: Context,
        uri: Uri,
    ): Triple<ReferenceType, String, String>? {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        val displayName = queryDisplayName(context, uri) ?: "referensi"
        val fallbackExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            ?: displayName.substringAfterLast('.', missingDelimiterValue = "")

        val type = when {
            mime == "application/pdf" || fallbackExt.equals("pdf", ignoreCase = true) -> ReferenceType.PDF
            mime.startsWith("image/") -> ReferenceType.IMAGE
            mime.startsWith("audio/") -> ReferenceType.AUDIO
            else -> return null
        }
        val safeExt = fallbackExt.ifBlank {
            when (type) {
                ReferenceType.PDF -> "pdf"
                ReferenceType.IMAGE -> "jpg"
                ReferenceType.AUDIO -> "mp3"
                else -> "bin"
            }
        }
        return Triple(type, safeExt, displayName)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else {
                        null
                    }
                }
        }.getOrNull()
    }

    companion object {
        fun factory(projectId: Long, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ProjectEditorViewModel(
                        projectId = projectId,
                        presetRepository = container.presetRepository,
                        projectRepository = container.projectRepository,
                        audioFileManager = container.audioFileManager,
                        canvasRepository = container.canvasRepository,
                    ) as T
            }
    }
}
