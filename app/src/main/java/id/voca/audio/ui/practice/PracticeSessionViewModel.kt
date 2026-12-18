package id.voca.audio.ui.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.voca.audio.R
import id.voca.audio.core.audio.RecordingSessionController
import id.voca.audio.core.data.local.BuiltInPresets
import id.voca.audio.core.data.local.MarkerSource
import id.voca.audio.core.data.local.PracticePresetEntity
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.core.data.local.TimelineMarkerEntity
import id.voca.audio.core.data.local.ValidatedMarkerType
import id.voca.audio.core.data.repository.PracticePresetRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.di.AppContainer
import id.voca.audio.domain.model.AnalysisStatus
import id.voca.dsp.PracticeAudioAnalyzer
import id.voca.dsp.WavCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PracticeSessionUiState(
    val project: ProjectEntity? = null,
    val preset: PracticePresetEntity? = null,
    val scriptFontSizeSp: Int = 16,
    val isTimerOnlyRunning: Boolean = false,
    val timerOnlyElapsedMs: Long = 0L,
    val pendingSectionMarkers: List<Long> = emptyList(),
    val isSavingAnalysis: Boolean = false,
    val statusNotice: String? = null,
    val completedSessionId: Long? = null,
)

class PracticeSessionViewModel(
    private val projectId: Long,
    private val projectRepository: ProjectRepository,
    private val presetRepository: PracticePresetRepository,
    private val sessionRepository: RecordingSessionRepository,
    private val audioFileManager: AudioFileManager,
    val recordingController: RecordingSessionController,
    private val interruptedTooShortNotice: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PracticeSessionUiState())
    val uiState: StateFlow<PracticeSessionUiState> = _uiState.asStateFlow()

    private var sessionStartMs: Long = 0L
    private var timerOnlyJob: Job? = null

    /** True sejak perekaman dimulai dari layar ini sampai pengguna menghentikan atau membatalkannya. */
    private var ownsRecording = false

    init {
        observeRecording()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val loadedProject = projectRepository.getById(projectId)
                val loadedPreset = loadedProject?.presetId?.let { presetRepository.getById(it) }
                    ?: BuiltInPresets.createDefaults(System.currentTimeMillis()).first()
                loadedProject to loadedPreset
            }.let { (loadedProject, loadedPreset) ->
                _uiState.update {
                    it.copy(project = loadedProject, preset = loadedPreset)
                }
            }
        }
    }

    /**
     * Menampilkan peringatan service dan galat perekam, dan menyimpan rekaman yang terhenti sendiri
     * (mis. mikrofon direbut panggilan masuk) supaya bagian yang sudah terekam tidak hilang.
     */
    private fun observeRecording() {
        viewModelScope.launch {
            recordingController.recordingWarning.collect { warning ->
                if (warning != null) _uiState.update { it.copy(statusNotice = warning) }
            }
        }
        viewModelScope.launch {
            var wasRecording = false
            recordingController.state.collect { capture ->
                capture.errorMessage?.let { msg -> _uiState.update { it.copy(statusNotice = msg) } }
                val stoppedByItself = wasRecording && !capture.isRecording && capture.lastRecordedFile != null
                if (stoppedByItself && ownsRecording) {
                    stopAndAnalyze(interruptedTooShortNotice)
                }
                wasRecording = capture.isRecording
            }
        }
    }

    fun decreaseFontSize() {
        _uiState.update { it.copy(scriptFontSizeSp = (it.scriptFontSizeSp - 2).coerceAtLeast(14)) }
    }

    fun increaseFontSize() {
        _uiState.update { it.copy(scriptFontSizeSp = (it.scriptFontSizeSp + 2).coerceAtMost(26)) }
    }

    fun toggleTimerOnly() {
        val nextRunning = !_uiState.value.isTimerOnlyRunning
        _uiState.update { it.copy(isTimerOnlyRunning = nextRunning) }
        timerOnlyJob?.cancel()
        if (nextRunning) {
            timerOnlyJob = viewModelScope.launch {
                while (isActive && _uiState.value.isTimerOnlyRunning) {
                    delay(500L)
                    _uiState.update { it.copy(timerOnlyElapsedMs = it.timerOnlyElapsedMs + 500L) }
                }
            }
        }
    }

    fun startRecording() {
        _uiState.update {
            it.copy(
                pendingSectionMarkers = emptyList(),
                statusNotice = null,
            )
        }
        sessionStartMs = System.currentTimeMillis()
        val rawName = audioFileManager.createNewRawRecordingFileName()
        val targetFile = audioFileManager.resolveRecordingFile(rawName)
        ownsRecording = true
        recordingController.start(targetFile)
    }

    fun togglePauseResume() {
        if (recordingController.state.value.isPaused) {
            recordingController.resume()
        } else {
            recordingController.pause()
        }
    }

    fun markSection() {
        val elapsed = recordingController.state.value.elapsedMs
        _uiState.update { it.copy(pendingSectionMarkers = it.pendingSectionMarkers + elapsed) }
    }

    fun stopAndAnalyze(shortRecordingNotice: String) {
        val proj = _uiState.value.project ?: return
        if (_uiState.value.isSavingAnalysis) return
        ownsRecording = false

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingAnalysis = true) }
            val result = recordingController.stop()
            if (result == null || result.durationMs < 1_000L) {
                result?.file?.delete()
                _uiState.update {
                    it.copy(
                        isSavingAnalysis = false,
                        statusNotice = shortRecordingNotice,
                    )
                }
                return@launch
            }

            val analysis = withContext(Dispatchers.Default) {
                runCatching {
                    val wav = WavCodec.readMono16Bit(result.file)
                    PracticeAudioAnalyzer.analyze(wav.samples, wav.sampleRate)
                }.getOrNull()
            }

            val endedAt = System.currentTimeMillis()
            val stamp = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(endedAt))

            val sessionEntity = RecordingSessionEntity(
                projectId = proj.id,
                mode = SessionMode.PRACTICE.name,
                title = "${proj.title} ($stamp)",
                rawAudioFileName = result.file.name,
                studioAudioFileName = null,
                sampleRateHz = result.sampleRateHz,
                channelCount = 1,
                recordedAudioDurationMs = result.durationMs,
                activeSpeakingDurationMs = analysis?.activeSpeakingDurationMs,
                pauseRatio = analysis?.pauseRatio,
                targetDurationSecSnapshot = proj.targetDurationSec,
                waveformPeaksCsv = analysis?.let { PracticeAudioAnalyzer.peaksToCsv(it.waveformPeaks) },
                analysisStatus = if (analysis != null) {
                    AnalysisStatus.COMPLETED.name
                } else {
                    AnalysisStatus.FAILED.name
                },
                startedAt = sessionStartMs.takeIf { it > 0L } ?: (endedAt - result.durationMs),
                endedAt = endedAt,
            )

            val markersSnapshot = _uiState.value.pendingSectionMarkers
            val savedSessionId = withContext(Dispatchers.IO) {
                val id = sessionRepository.insertSession(sessionEntity)
                val systemPauseMarkers = analysis?.longPauses.orEmpty().map { pause ->
                    TimelineMarkerEntity(
                        sessionId = id,
                        timestampMs = pause.timestampMs,
                        durationMs = pause.durationMs,
                        type = ValidatedMarkerType.LONG_PAUSE.name,
                        source = MarkerSource.SYSTEM.name,
                        label = String.format(
                            Locale.US,
                            "Jeda panjang (%.1f dtk)",
                            pause.durationMs / 1000.0,
                        ),
                    )
                }
                sessionRepository.replaceSystemMarkers(id, systemPauseMarkers)
                markersSnapshot.forEachIndexed { idx, ts ->
                    sessionRepository.addMarker(
                        TimelineMarkerEntity(
                            sessionId = id,
                            timestampMs = ts,
                            durationMs = 0L,
                            type = ValidatedMarkerType.SECTION_MARKER.name,
                            source = MarkerSource.USER.name,
                            label = "Bagian ${idx + 1}",
                        ),
                    )
                }
                id
            }

            _uiState.update {
                it.copy(
                    isSavingAnalysis = false,
                    completedSessionId = savedSessionId,
                )
            }
        }
    }

    fun cancelRecording(onCancelled: () -> Unit) {
        ownsRecording = false
        viewModelScope.launch {
            recordingController.cancelAndDelete()
            onCancelled()
        }
    }

    fun consumeCompletedSession() {
        _uiState.update { it.copy(completedSessionId = null) }
    }

    override fun onCleared() {
        timerOnlyJob?.cancel()
        super.onCleared()
    }

    companion object {
        fun factory(projectId: Long, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    PracticeSessionViewModel(
                        projectId = projectId,
                        projectRepository = container.projectRepository,
                        presetRepository = container.presetRepository,
                        sessionRepository = container.sessionRepository,
                        audioFileManager = container.audioFileManager,
                        recordingController = container.recordingController,
                        interruptedTooShortNotice =
                            container.appContext.getString(R.string.recording_interrupted_too_short),
                    ) as T
            }
    }
}
