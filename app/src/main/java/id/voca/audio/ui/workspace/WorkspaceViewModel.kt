package id.voca.audio.ui.workspace

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.voca.audio.R
import id.voca.audio.core.audio.RecordingSessionController
import id.voca.audio.core.canvas.RecordingEvent
import id.voca.audio.core.canvas.TimerRecordingSync
import id.voca.audio.core.canvas.ToolRegistry
import id.voca.audio.core.canvas.TimerState
import id.voca.audio.core.data.local.MarkerSource
import id.voca.audio.core.data.local.PageToolEntity
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.ProjectPageEntity
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.core.data.local.TimelineMarkerEntity
import id.voca.audio.core.data.local.TimerMode
import id.voca.audio.core.data.local.ToolSize
import id.voca.audio.core.data.local.ToolType
import id.voca.audio.core.data.local.ValidatedMarkerType
import id.voca.audio.core.data.repository.CanvasRepository
import id.voca.audio.core.data.repository.PracticeSessionRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.text.UiText
import id.voca.audio.di.AppContainer
import id.voca.audio.domain.model.AnalysisStatus
import id.voca.dsp.PracticeAudioAnalyzer
import id.voca.dsp.WavCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Take yang sudah tersimpan di sesi yang sedang berjalan, untuk ditampilkan di panel rekaman. */
data class TakeSummary(val recordingId: Long, val takeIndex: Int, val durationMs: Long)

data class WorkspaceUiState(
    val project: ProjectEntity? = null,
    val pages: List<ProjectPageEntity> = emptyList(),
    val selectedPageId: Long? = null,
    val tools: List<PageToolEntity> = emptyList(),
    /** Benar setelah daftar alat halaman terpilih sampai untuk pertama kali; sebelum itu "halaman kosong" belum boleh tampil. */
    val toolsLoaded: Boolean = false,
    /**
     * Mode berlatih: toolbar editor disembunyikan dan layar tetap menyala. Menjadi tampilan awal supaya
     * layar bersih; mode Edit dibuka dari bar atas.
     */
    val practiceMode: Boolean = true,
    /** Layout Lock: ukuran, urutan, tambah, dan hapus alat dikunci. Isi alat tetap bisa diubah. */
    val layoutLocked: Boolean = false,
    val sessionId: Long? = null,
    val takes: List<TakeSummary> = emptyList(),
    val nextTakeNumber: Int = 1,
    val isSavingTake: Boolean = false,
    val pendingSectionMarkers: List<Long> = emptyList(),
    val statusNotice: UiText? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceViewModel(
    private val projectId: Long,
    private val initialPageId: Long?,
    private val projectRepository: ProjectRepository,
    private val canvasRepository: CanvasRepository,
    private val practiceSessions: PracticeSessionRepository,
    private val sessionRepository: RecordingSessionRepository,
    private val audioFileManager: AudioFileManager,
    val recordingController: RecordingSessionController,
    /** Dipakai menutup sesi saat ViewModel dibuang, karena viewModelScope sudah dibatalkan saat itu. */
    private val appScope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkspaceUiState())
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    private val _timers = MutableStateFlow<Map<Long, TimerState>>(emptyMap())

    /** State semua Timer sumber (kunci: id alat). Tampilan Linked Timer membaca state sumbernya. */
    val timers: StateFlow<Map<Long, TimerState>> = _timers.asStateFlow()

    private val _nowMs = MutableStateFlow(clock())

    /** Jam yang diperbarui selama ada Timer berjalan; composable membacanya untuk menghitung ulang tampilan. */
    val nowMs: StateFlow<Long> = _nowMs.asStateFlow()

    private val _timerAlarms = MutableSharedFlow<Long>(extraBufferCapacity = 8)

    /** Satu kejadian per Timer hitung mundur yang habis (id alat sumber), sekali per putaran. */
    val timerAlarms: SharedFlow<Long> = _timerAlarms.asSharedFlow()

    private var sessionStartMs = 0L
    private var ownsRecording = false
    private var tickerRunning = false

    init {
        observeRecording()
        viewModelScope.launch {
            val project = withContext(Dispatchers.IO) { projectRepository.getById(projectId) }
            _uiState.update { it.copy(project = project) }
            if (project != null) withContext(Dispatchers.IO) { canvasRepository.ensureDefaultPage(project) }
        }
        viewModelScope.launch {
            canvasRepository.observePages(projectId).collect { pages ->
                _uiState.update { state ->
                    val keep = state.selectedPageId?.takeIf { id -> pages.any { it.id == id } }
                    val preferred = initialPageId?.takeIf { id -> state.selectedPageId == null && pages.any { it.id == id } }
                    state.copy(pages = pages, selectedPageId = keep ?: preferred ?: pages.firstOrNull()?.id)
                }
            }
        }
        viewModelScope.launch {
            _uiState.map { it.selectedPageId }.distinctUntilChanged()
                .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else canvasRepository.observeTools(id) }
                .collect { tools ->
                    _uiState.update { it.copy(tools = tools, toolsLoaded = it.toolsLoaded || it.selectedPageId != null) }
                    syncTimers(tools)
                }
        }
    }

    // --- Timer ---

    /** Menyelaraskan state Timer dengan alat di halaman: Timer baru dibuat, yang berubah pengaturan dan tidak berjalan di-reset. */
    private fun syncTimers(tools: List<PageToolEntity>) {
        _timers.update { current ->
            val next = current.toMutableMap()
            for (tool in tools) {
                if (tool.type != ToolType.TIMER.name || tool.linkedTimerToolId != null) continue
                val mode = TimerMode.entries.firstOrNull { it.name == tool.timerMode } ?: TimerMode.COUNTDOWN
                val existing = next[tool.id]
                val targetMs = tool.timerTargetSec.coerceAtLeast(0) * 1_000L
                if (existing == null || (!existing.isRunning && (existing.mode != mode || existing.targetMs != targetMs))) {
                    next[tool.id] = TimerState.create(mode, tool.timerTargetSec)
                }
            }
            next
        }
    }

    /** Id Timer sumber untuk sebuah alat Timer: dirinya sendiri, atau Timer yang ditautinya. */
    fun timerSourceOf(tool: PageToolEntity): Long = tool.linkedTimerToolId ?: tool.id

    fun toggleTimer(sourceId: Long) {
        val now = clock()
        _nowMs.value = now
        var started = false
        _timers.update { map ->
            val state = map[sourceId] ?: return@update map
            val next = if (state.isRunning) state.pause(now) else state.start(now)
            started = next.isRunning
            map + (sourceId to next)
        }
        if (started) {
            viewModelScope.launch { ensureSession() }
            startTicker()
        }
    }

    fun resetTimer(sourceId: Long) {
        _timers.update { map ->
            val state = map[sourceId] ?: return@update map
            map + (sourceId to state.reset())
        }
        _nowMs.value = clock()
    }

    private fun startTicker() {
        if (tickerRunning) return
        tickerRunning = true
        viewModelScope.launch {
            try {
                while (isActive && _timers.value.values.any { it.isRunning }) {
                    val now = clock()
                    _nowMs.value = now
                    val finished = _timers.value.filter { (_, s) -> s.isRunning && s.isFinished(now) && !s.alarmed }
                    if (finished.isNotEmpty()) {
                        _timers.update { map ->
                            map.mapValues { (id, s) -> if (id in finished) s.pause(now).markAlarmed() else s }
                        }
                        finished.keys.forEach { _timerAlarms.tryEmit(it) }
                    }
                    delay(TICK_MS)
                }
            } finally {
                tickerRunning = false
            }
        }
    }

    // --- Mode dan halaman ---

    fun selectPage(pageId: Long) = _uiState.update { it.copy(selectedPageId = pageId) }

    /** Menambah halaman di akhir (kosong, atau dari preset bila [presetCode] diberikan) lalu langsung membukanya. */
    fun addPage(presetCode: String?) {
        viewModelScope.launch {
            val id = if (presetCode == null) {
                canvasRepository.addPage(projectId)
            } else {
                canvasRepository.addPageFromPreset(projectId, presetCode)
            }
            if (id != null) selectPage(id)
        }
    }

    fun setPracticeMode(enabled: Boolean) = _uiState.update { it.copy(practiceMode = enabled) }

    fun setLayoutLocked(locked: Boolean) = _uiState.update { it.copy(layoutLocked = locked) }

    fun dismissNotice() = _uiState.update { it.copy(statusNotice = null) }

    // --- Edit alat ---

    private fun layoutEditAllowed(): Boolean = !_uiState.value.layoutLocked && !_uiState.value.practiceMode

    fun addTool(type: ToolType) {
        val pageId = _uiState.value.selectedPageId ?: return
        if (!layoutEditAllowed()) return
        viewModelScope.launch(Dispatchers.IO) { canvasRepository.addTool(pageId, type) }
    }

    fun setToolSize(toolId: Long, size: ToolSize) {
        if (!layoutEditAllowed()) return
        viewModelScope.launch(Dispatchers.IO) { canvasRepository.setToolSize(toolId, size) }
    }

    fun moveTool(toolId: Long, delta: Int) {
        if (!layoutEditAllowed()) return
        viewModelScope.launch(Dispatchers.IO) { canvasRepository.moveTool(toolId, delta) }
    }

    fun deleteTool(toolId: Long) {
        if (!layoutEditAllowed()) return
        viewModelScope.launch(Dispatchers.IO) {
            canvasRepository.deleteTool(toolId)
            _timers.update { it - toolId }
        }
    }

    fun setText(toolId: Long, text: String) {
        viewModelScope.launch(Dispatchers.IO) { canvasRepository.setText(toolId, text) }
    }

    fun changeFontSize(tool: PageToolEntity, deltaSp: Int) {
        viewModelScope.launch(Dispatchers.IO) { canvasRepository.setText(tool.id, tool.textContent, tool.fontSizeSp + deltaSp) }
    }

    fun setTimer(toolId: Long, mode: TimerMode, targetSec: Int, startsWithRecording: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { canvasRepository.setTimer(toolId, mode, targetSec, startsWithRecording) }
    }

    fun setLinkedTimer(toolId: Long, targetToolId: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = canvasRepository.setLinkedTimer(toolId, targetToolId)
            if (!ok) _uiState.update { it.copy(statusNotice = UiText.of(R.string.workspace_link_invalid)) }
        }
    }

    fun attachMedia(context: Context, tool: PageToolEntity, uri: Uri) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val type = ToolType.entries.firstOrNull { it.name == tool.type } ?: return@launch
            val resolved = withContext(Dispatchers.IO) { resolveMedia(appContext, uri, type) }
            if (resolved == null) {
                _uiState.update { it.copy(statusNotice = UiText.of(R.string.project_ref_unsupported)) }
                return@launch
            }
            val (extension, displayName) = resolved
            runCatching {
                withContext(Dispatchers.IO) { canvasRepository.attachMedia(appContext, tool.id, uri, displayName, extension) }
            }.onSuccess {
                _uiState.update { it.copy(statusNotice = UiText.of(R.string.project_ref_saved_fmt, displayName)) }
            }.onFailure { err ->
                _uiState.update { it.copy(statusNotice = UiText.of(R.string.project_ref_copy_failed_fmt, err.message.orEmpty())) }
            }
        }
    }

    /** Memeriksa jenis berkas dari picker sesuai alatnya. Mengembalikan (ekstensi, nama tampil) atau null bila tidak cocok. */
    private fun resolveMedia(context: Context, uri: Uri, type: ToolType): Pair<String, String>? {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        val displayName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "file"
        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        val ext = extFromMime ?: displayName.substringAfterLast('.', "")
        val matches = when (type) {
            ToolType.PDF -> mime == "application/pdf" || ext.equals("pdf", ignoreCase = true)
            ToolType.IMAGE -> mime.startsWith("image/")
            ToolType.AUDIO -> mime.startsWith("audio/")
            else -> false
        }
        if (!matches) return null
        return ext.ifBlank { ToolRegistry.spec(type).mediaExtension ?: "bin" } to displayName
    }

    // --- Sesi, take, dan rekaman ---

    private suspend fun ensureSession(): Long? {
        _uiState.value.sessionId?.let { return it }
        val project = _uiState.value.project ?: return null
        val id = withContext(Dispatchers.IO) {
            practiceSessions.startSession(
                projectId = project.id,
                pageId = _uiState.value.selectedPageId,
                targetDurationSec = project.targetDurationSec.takeIf { it > 0 },
            )
        }
        _uiState.update { it.copy(sessionId = id) }
        observeTakes(id)
        return id
    }

    private fun observeTakes(sessionId: Long) {
        viewModelScope.launch {
            practiceSessions.observeTakes(sessionId).collect { takes ->
                _uiState.update {
                    it.copy(
                        takes = takes.map { t -> TakeSummary(t.id, t.takeIndex ?: 0, t.recordedAudioDurationMs) },
                        nextTakeNumber = (takes.maxOfOrNull { t -> t.takeIndex ?: 0 } ?: 0) + 1,
                    )
                }
            }
        }
    }

    private fun observeRecording() {
        viewModelScope.launch {
            recordingController.recordingWarning.collect { warning ->
                if (warning != null) _uiState.update { it.copy(statusNotice = warning) }
            }
        }
        viewModelScope.launch {
            var wasRecording = false
            var wasPaused = false
            var followingRecording = false
            recordingController.state.collect { capture ->
                capture.errorMessage?.let { msg -> _uiState.update { it.copy(statusNotice = msg) } }
                val stoppedByItself = wasRecording && !capture.isRecording && capture.lastRecordedFile != null
                if (stoppedByItself && ownsRecording) {
                    stopRecording(UiText.of(R.string.recording_interrupted_too_short))
                }
                // Timer yang menyala "Mulai bersama rekaman" mengikuti rekaman milik layar ini.
                when {
                    capture.isRecording && !wasRecording && ownsRecording -> {
                        followingRecording = true
                        followRecording(RecordingEvent.STARTED)
                    }
                    followingRecording && !capture.isRecording && wasRecording -> {
                        followingRecording = false
                        followRecording(RecordingEvent.STOPPED)
                    }
                    followingRecording && capture.isPaused && !wasPaused -> followRecording(RecordingEvent.PAUSED)
                    followingRecording && !capture.isPaused && wasPaused -> followRecording(RecordingEvent.RESUMED)
                }
                wasRecording = capture.isRecording
                wasPaused = capture.isPaused
            }
        }
    }

    private fun followRecording(event: RecordingEvent) {
        val now = clock()
        val followed = TimerRecordingSync.followedSources(_uiState.value.tools)
        _nowMs.value = now
        _timers.update { TimerRecordingSync.apply(it, followed, event, now) }
        if (event == RecordingEvent.STARTED || event == RecordingEvent.RESUMED) startTicker()
    }

    /** Take baru: sesi dibuat bila belum ada, lalu rekaman ke berkas baru. Rekam tidak pernah mulai otomatis. */
    fun startRecording() {
        if (recordingController.state.value.isRecording) return
        viewModelScope.launch {
            ensureSession() ?: return@launch
            _uiState.update { it.copy(pendingSectionMarkers = emptyList(), statusNotice = null) }
            sessionStartMs = clock()
            val rawName = audioFileManager.createNewRawRecordingFileName()
            ownsRecording = true
            recordingController.start(audioFileManager.resolveRecordingFile(rawName))
        }
    }

    /** Pause dan Resume melanjutkan take yang sama. */
    fun togglePauseResume() {
        if (recordingController.state.value.isPaused) recordingController.resume() else recordingController.pause()
    }

    fun markSection() {
        val elapsed = recordingController.state.value.elapsedMs
        _uiState.update { it.copy(pendingSectionMarkers = it.pendingSectionMarkers + elapsed) }
    }

    /** Stop menutup take dan menyimpannya ke sesi. Start berikutnya membuat take baru. */
    fun stopRecording(shortRecordingNotice: UiText = UiText.of(R.string.studio_short_recording_discarded)) {
        val project = _uiState.value.project ?: return
        val sessionId = _uiState.value.sessionId ?: return
        if (_uiState.value.isSavingTake) return
        ownsRecording = false

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingTake = true) }
            val result = recordingController.stop()
            if (result == null || result.durationMs < MIN_TAKE_MS) {
                result?.file?.delete()
                _uiState.update { it.copy(isSavingTake = false, statusNotice = shortRecordingNotice) }
                return@launch
            }
            val analysis = withContext(Dispatchers.Default) {
                runCatching {
                    val wav = WavCodec.readMono16Bit(result.file)
                    PracticeAudioAnalyzer.analyze(wav.samples, wav.sampleRate)
                }.getOrNull()
            }
            val endedAt = clock()
            val entity = RecordingSessionEntity(
                projectId = project.id,
                mode = SessionMode.PRACTICE.name,
                title = "",
                rawAudioFileName = result.file.name,
                sampleRateHz = result.sampleRateHz,
                channelCount = 1,
                recordedAudioDurationMs = result.durationMs,
                activeSpeakingDurationMs = analysis?.activeSpeakingDurationMs,
                pauseRatio = analysis?.pauseRatio,
                targetDurationSecSnapshot = project.targetDurationSec.takeIf { it > 0 },
                waveformPeaksCsv = analysis?.let { PracticeAudioAnalyzer.peaksToCsv(it.waveformPeaks) },
                analysisStatus = if (analysis != null) AnalysisStatus.COMPLETED.name else AnalysisStatus.FAILED.name,
                startedAt = sessionStartMs.takeIf { it > 0L } ?: (endedAt - result.durationMs),
                endedAt = endedAt,
            )
            val markers = _uiState.value.pendingSectionMarkers
            withContext(Dispatchers.IO) {
                val takeId = practiceSessions.saveTake(sessionId, entity)
                val pauseMarkers = analysis?.longPauses.orEmpty().map { pause ->
                    TimelineMarkerEntity(
                        sessionId = takeId,
                        timestampMs = pause.timestampMs,
                        durationMs = pause.durationMs,
                        type = ValidatedMarkerType.LONG_PAUSE.name,
                        source = MarkerSource.SYSTEM.name,
                    )
                }
                sessionRepository.replaceSystemMarkers(takeId, pauseMarkers)
                markers.forEach { ts ->
                    sessionRepository.addMarker(
                        TimelineMarkerEntity(
                            sessionId = takeId,
                            timestampMs = ts,
                            type = ValidatedMarkerType.SECTION_MARKER.name,
                            source = MarkerSource.USER.name,
                        ),
                    )
                }
            }
            _uiState.update { it.copy(isSavingTake = false, pendingSectionMarkers = emptyList()) }
        }
    }

    /** Membatalkan take yang sedang direkam dan membuang berkasnya. */
    fun cancelRecording(onCancelled: () -> Unit) {
        ownsRecording = false
        viewModelScope.launch {
            recordingController.cancelAndDelete()
            onCancelled()
        }
    }

    override fun onCleared() {
        // Sesi ditutup di appScope karena viewModelScope sudah dibatalkan. Take yang sedang direkam
        // tidak dilanjutkan oleh layar ini; berkasnya ditangani pemulihan rekaman terputus.
        _uiState.value.sessionId?.let { id -> appScope.launch(Dispatchers.IO) { practiceSessions.closeSession(id) } }
        super.onCleared()
    }

    companion object {
        const val TICK_MS = 250L
        const val MIN_TAKE_MS = 1_000L

        fun factory(projectId: Long, pageId: Long?, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    WorkspaceViewModel(
                        projectId = projectId,
                        initialPageId = pageId,
                        projectRepository = container.projectRepository,
                        canvasRepository = container.canvasRepository,
                        practiceSessions = container.practiceSessionRepository,
                        sessionRepository = container.sessionRepository,
                        audioFileManager = container.audioFileManager,
                        recordingController = container.recordingController,
                        appScope = container.applicationScope,
                    ) as T
            }
    }
}
