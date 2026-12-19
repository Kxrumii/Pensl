package id.voca.audio.ui.record

import id.voca.audio.core.text.UiText
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.voca.audio.R
import id.voca.audio.core.audio.AudioExporter
import id.voca.audio.core.audio.DenoiseOptions
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.ProcessingProgress
import id.voca.audio.core.audio.ProcessingReport
import id.voca.audio.core.audio.RecordingSessionController
import id.voca.audio.core.audio.StudioInputTooLongException
import id.voca.audio.core.audio.StudioProcessingCoordinator
import id.voca.audio.core.audio.StudioProcessingRequest
import id.voca.audio.core.audio.StudioProcessingService
import id.voca.audio.core.audio.StudioProcessingState
import id.voca.audio.core.audio.SyncedAbAudioPlayer
import id.voca.audio.core.audio.model.AiModelManager
import id.voca.audio.core.audio.model.NetworkState
import id.voca.audio.core.audio.model.ManagedModelState
import id.voca.audio.core.data.local.ModelDownloadStatus
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.settings.DefaultNoiseReductionModel
import id.voca.audio.core.settings.NoiseReductionPreferences
import id.voca.audio.di.AppContainer
import id.voca.audio.domain.model.AnalysisStatus
import id.voca.dsp.PracticeAudioAnalyzer
import id.voca.dsp.StudioPreset
import id.voca.dsp.WavCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class RecordStudioUiState(
    /** True setelah rekaman yang dibuka dari Riwayat selesai dimuat (langsung true untuk rekaman baru). */
    val loaded: Boolean = false,
    val activeSession: RecordingSessionEntity? = null,
    val rawFile: File? = null,
    val studioFile: File? = null,
    /** Cara memperbaiki suara yang dipilih. Bawaan: Noise Reduction lalu DSP. */
    val mode: EnhanceMode = EnhanceMode.AUTO,
    /** Model pilihan di bagian Lanjutan. Kosong berarti memakai [defaultModel]. */
    val modelOverride: DenoiserModel? = null,
    /** Model bawaan dari Settings. */
    val defaultModel: DenoiserModel = DefaultNoiseReductionModel,
    /** Status semua model, dipakai untuk tahu mana yang sudah diunduh. */
    val models: List<ManagedModelState> = emptyList(),
    /** Model yang sedang diunduh supaya pemrosesan langsung jalan begitu siap. */
    val awaitingModel: DenoiserModel? = null,
    /** True bila unduhan model untuk pemrosesan terakhir gagal, supaya layar menawarkan Poles saja. */
    val downloadFailed: Boolean = false,
    val attenuationLimitDb: Float = 30f,
    val wetMix: Float = 1.0f,
    val selectedPreset: StudioPreset = StudioPreset.NATURAL_CLEAN,
    val autoPostAiExpander: Boolean = true,
    val isProcessing: Boolean = false,
    val processingProgress: ProcessingProgress? = null,
    val processingReport: ProcessingReport? = null,
    val statusNotice: UiText? = null,
) {
    /** Pengaturan pemrosesan hasil dari [mode], [modelOverride], dan [defaultModel]. */
    val plan: EnhancePlan get() = planFor(mode, modelOverride, defaultModel)

    fun isReady(model: DenoiserModel): Boolean =
        models.any { it.spec.model == model && it.status == ModelDownloadStatus.READY }
}

class RecordStudioSessionViewModel(
    private val sessionId: Long,
    private val sessionRepository: RecordingSessionRepository,
    private val audioFileManager: AudioFileManager,
    private val modelManager: AiModelManager,
    private val studioProcessing: StudioProcessingCoordinator,
    private val audioExporter: AudioExporter,
    val recordingController: RecordingSessionController,
    private val noiseReductionPreferences: NoiseReductionPreferences,
    private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RecordStudioUiState(loaded = sessionId <= 0L))
    val uiState: StateFlow<RecordStudioUiState> = _uiState.asStateFlow()

    val abPlayer = SyncedAbAudioPlayer(viewModelScope)
    val modelsFlow = modelManager.observeModels()

    private var recordingStartMs: Long = 0L

    /** True sejak perekaman dimulai dari layar ini sampai pengguna menghentikan atau membatalkannya. */
    private var ownsRecording = false

    init {
        observeRecording()
        observeProcessing()
        observeModelsAndDefault()
        if (sessionId > 0L) {
            viewModelScope.launch {
                val loaded = withContext(Dispatchers.IO) { sessionRepository.getById(sessionId) }
                if (loaded != null) {
                    val loadedRaw = audioFileManager.resolveRecordingFile(loaded.rawAudioFileName)
                        .takeIf { it.exists() }
                    val loadedStudio = loaded.studioAudioFileName?.let {
                        audioFileManager.resolveRecordingFile(it)
                    }?.takeIf { it.exists() }

                    val loadedModel = loaded.appliedDenoiserModelId?.let { id ->
                        runCatching { DenoiserModel.valueOf(id) }.getOrNull()
                    }
                    val loadedMode = modeOf(
                        hasResult = loadedStudio != null,
                        modelId = loaded.appliedDenoiserModelId,
                        dspPreset = loaded.appliedDspPreset,
                        noDspMarker = StudioProcessingCoordinator.DSP_NONE,
                    )
                    val loadedPreset = loaded.appliedDspPreset?.let { presetName ->
                        runCatching { StudioPreset.valueOf(presetName) }.getOrDefault(StudioPreset.NATURAL_CLEAN)
                    } ?: StudioPreset.NATURAL_CLEAN

                    // Tanpa hasil Studio, pemutar memuat rekaman mentah di kedua sisi supaya bisa langsung diputar.
                    if (loadedRaw != null) {
                        withContext(Dispatchers.IO) {
                            runCatching { abPlayer.load(loadedRaw, loadedStudio ?: loadedRaw) }
                        }
                    }

                    _uiState.update {
                        it.copy(
                            activeSession = loaded,
                            rawFile = loadedRaw,
                            studioFile = loadedStudio,
                            mode = loadedMode,
                            modelOverride = loadedModel,
                            selectedPreset = loadedPreset,
                            loaded = true,
                        )
                    }
                } else {
                    _uiState.update { it.copy(loaded = true) }
                }
            }
        }
    }

    /**
     * Menampilkan peringatan service dan menyimpan rekaman yang terhenti sendiri (mis. mikrofon
     * direbut panggilan masuk) supaya bagian yang sudah terekam tidak hilang.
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
                val stoppedByItself = wasRecording && !capture.isRecording && capture.lastRecordedFile != null
                if (stoppedByItself && ownsRecording) {
                    stopAndSaveRecording(
                        shortRecordingNotice = UiText.of(R.string.recording_interrupted_too_short),
                        savedNotice = UiText.of(R.string.recording_interrupted_saved),
                    )
                }
                wasRecording = capture.isRecording
            }
        }
    }

    /** Mengikuti model bawaan dari Settings dan status unduhan, dan menjalankan pemrosesan yang menunggu unduhan. */
    private fun observeModelsAndDefault() {
        viewModelScope.launch {
            noiseReductionPreferences.defaultModel.collect { model ->
                _uiState.update { it.copy(defaultModel = model) }
            }
        }
        viewModelScope.launch {
            modelsFlow.collect { models ->
                _uiState.update { it.copy(models = models) }
                handleAwaitedModel(models)
            }
        }
    }

    private var awaitedSawProgress = false

    private fun handleAwaitedModel(models: List<ManagedModelState>) {
        val awaiting = _uiState.value.awaitingModel ?: return
        val state = models.firstOrNull { it.spec.model == awaiting } ?: return
        when (state.status) {
            ModelDownloadStatus.DOWNLOADING -> awaitedSawProgress = true
            ModelDownloadStatus.READY -> {
                _uiState.update { it.copy(awaitingModel = null) }
                awaitedSawProgress = false
                runProcessing()
            }
            ModelDownloadStatus.FAILED -> {
                _uiState.update {
                    it.copy(
                        awaitingModel = null,
                        downloadFailed = true,
                        statusNotice = UiText.of(R.string.enhance_download_failed),
                    )
                }
                awaitedSawProgress = false
            }
            // Dibatalkan setelah sempat berjalan. Sebelum itu status ini hanya jeda sebelum unduhan dimulai.
            ModelDownloadStatus.NOT_DOWNLOADED -> if (awaitedSawProgress) {
                _uiState.update { it.copy(awaitingModel = null) }
                awaitedSawProgress = false
            }
        }
    }

    fun setMode(mode: EnhanceMode) {
        _uiState.update { it.copy(mode = mode, downloadFailed = false) }
    }

    /** Menghapus pesan status, mis. saat pengguna pindah langkah. */
    fun clearNotice() {
        _uiState.update { it.copy(statusNotice = null, downloadFailed = false) }
    }

    fun selectModelOverride(model: DenoiserModel?) {
        _uiState.update { it.copy(modelOverride = model) }
    }

    /** Keadaan koneksi saat ini, supaya pengguna diberi tahu bila offline atau berbayar sebelum mengunduh. */
    fun networkState(): NetworkState = modelManager.networkState()

    /** Model yang harus diunduh dulu sebelum pemrosesan bisa jalan, atau kosong bila semuanya siap. */
    fun modelToDownload(): DenoiserModel? {
        val state = _uiState.value
        val model = state.plan.model ?: return null
        return model.takeIf { !state.isReady(it) }
    }

    fun cancelModelDownload() {
        val awaiting = _uiState.value.awaitingModel ?: return
        modelManager.cancelDownload(awaiting)
        awaitedSawProgress = false
        _uiState.update { it.copy(awaitingModel = null) }
    }

    fun updateAttenuationLimit(db: Float) {
        _uiState.update { it.copy(attenuationLimitDb = db) }
    }

    fun updateWetMix(mix: Float) {
        _uiState.update { it.copy(wetMix = mix) }
    }

    fun selectPreset(preset: StudioPreset) {
        _uiState.update { it.copy(selectedPreset = preset) }
    }

    fun setAutoPostAiExpander(enabled: Boolean) {
        _uiState.update { it.copy(autoPostAiExpander = enabled) }
    }

    fun startRecording() {
        abPlayer.stop()
        _uiState.update {
            it.copy(
                studioFile = null,
                processingReport = null,
                statusNotice = null,
            )
        }
        recordingStartMs = System.currentTimeMillis()
        val fileName = audioFileManager.createNewRawRecordingFileName()
        val target = audioFileManager.resolveRecordingFile(fileName)
        ownsRecording = true
        recordingController.start(target)
    }

    fun togglePauseResume() {
        if (recordingController.state.value.isPaused) {
            recordingController.resume()
        } else {
            recordingController.pause()
        }
    }

    fun stopAndSaveRecording(
        shortRecordingNotice: UiText = UiText.of(R.string.studio_short_recording_discarded),
        savedNotice: UiText? = null,
    ) {
        ownsRecording = false
        viewModelScope.launch {
            val result = recordingController.stop()
            if (result == null || result.durationMs < 1_000L) {
                result?.file?.delete()
                _uiState.update { it.copy(statusNotice = shortRecordingNotice) }
                return@launch
            }

            val endedAt = System.currentTimeMillis()
            val analysis = withContext(Dispatchers.Default) {
                runCatching {
                    val wav = WavCodec.readMono16Bit(result.file)
                    PracticeAudioAnalyzer.analyze(wav.samples, wav.sampleRate)
                }.getOrNull()
            }

            val entity = RecordingSessionEntity(
                projectId = null,
                mode = SessionMode.STUDIO_RECORD.name,
                title = "",
                rawAudioFileName = result.file.name,
                studioAudioFileName = null,
                sampleRateHz = result.sampleRateHz,
                channelCount = 1,
                recordedAudioDurationMs = result.durationMs,
                activeSpeakingDurationMs = analysis?.activeSpeakingDurationMs,
                pauseRatio = analysis?.pauseRatio,
                waveformPeaksCsv = analysis?.let { PracticeAudioAnalyzer.peaksToCsv(it.waveformPeaks) },
                analysisStatus = if (analysis != null) AnalysisStatus.COMPLETED.name else AnalysisStatus.FAILED.name,
                startedAt = recordingStartMs.takeIf { it > 0L } ?: (endedAt - result.durationMs),
                endedAt = endedAt,
            )
            val insertedId = withContext(Dispatchers.IO) { sessionRepository.insertSession(entity) }
            withContext(Dispatchers.IO) { runCatching { abPlayer.load(result.file, result.file) } }
            _uiState.update {
                it.copy(
                    activeSession = entity.copy(id = insertedId),
                    rawFile = result.file,
                    studioFile = null,
                    statusNotice = savedNotice,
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

    /** Memproses rekaman. Model yang belum diunduh diunduh dulu, lalu pemrosesan jalan otomatis. */
    fun processStudioAudio() {
        val state = _uiState.value
        val targetRaw = state.rawFile ?: return
        if (!targetRaw.exists() || state.isProcessing || state.awaitingModel != null) return
        val missing = modelToDownload()
        if (missing != null) {
            awaitedSawProgress = false
            _uiState.update { it.copy(awaitingModel = missing, statusNotice = null, downloadFailed = false) }
            modelManager.startDownload(missing)
            return
        }
        runProcessing()
    }

    private fun runProcessing() {
        val state = _uiState.value
        val targetRaw = state.rawFile ?: return
        if (!targetRaw.exists() || state.isProcessing) return
        val plan = state.plan

        abPlayer.stop()
        val request = StudioProcessingRequest(
            sessionId = state.activeSession?.id ?: 0L,
            rawFile = targetRaw,
            preset = state.selectedPreset,
            denoise = plan.model?.let {
                DenoiseOptions(
                    model = it,
                    attenuationLimitDb = state.attenuationLimitDb,
                    wetMix = state.wetMix,
                )
            },
            autoPostAiExpander = state.autoPostAiExpander,
            applyDsp = plan.applyDsp,
        )
        if (!studioProcessing.start(request)) {
            _uiState.update { it.copy(statusNotice = UiText.of(R.string.studio_processing_busy)) }
            return
        }
        _uiState.update { it.copy(isProcessing = true, statusNotice = null) }
        // Proses jalan di scope aplikasi; service menjaganya tetap hidup di latar belakang.
        StudioProcessingService.start(appContext)
    }

    fun cancelProcessing() {
        studioProcessing.cancel()
    }

    /** True bila hasil/state pemrosesan ini milik rekaman yang sedang dibuka di layar. */
    private fun belongsToThisScreen(request: StudioProcessingRequest): Boolean {
        val current = _uiState.value
        val activeId = current.activeSession?.id
        return if (request.sessionId > 0L) {
            request.sessionId == activeId
        } else {
            current.rawFile?.absolutePath == request.rawFile.absolutePath
        }
    }

    private fun observeProcessing() {
        viewModelScope.launch {
            combine(
                studioProcessing.state,
                _uiState.map { it.activeSession?.id to it.rawFile?.absolutePath }.distinctUntilChanged(),
            ) { state, _ -> state }.collect { state ->
                when (state) {
                    StudioProcessingState.Idle ->
                        if (_uiState.value.isProcessing) {
                            _uiState.update { it.copy(isProcessing = false, processingProgress = null) }
                        }
                    is StudioProcessingState.Running ->
                        if (belongsToThisScreen(state.request)) {
                            _uiState.update { it.copy(isProcessing = true, processingProgress = state.progress) }
                        }
                    is StudioProcessingState.Done ->
                        if (belongsToThisScreen(state.request)) onProcessingDone(state)
                    is StudioProcessingState.Failed ->
                        if (belongsToThisScreen(state.request)) {
                            _uiState.update {
                                it.copy(
                                    isProcessing = false,
                                    processingProgress = null,
                                    statusNotice = processingFailureNotice(state.error),
                                )
                            }
                            studioProcessing.acknowledge(state.request)
                        }
                    is StudioProcessingState.Cancelled ->
                        if (belongsToThisScreen(state.request)) {
                            _uiState.update {
                                it.copy(
                                    isProcessing = false,
                                    processingProgress = null,
                                    statusNotice = UiText.of(
                                        if (state.byTimeout) R.string.studio_processing_timeout else R.string.studio_processing_cancelled,
                                    ),
                                )
                            }
                            studioProcessing.acknowledge(state.request)
                        }
                }
            }
        }
    }

    private suspend fun onProcessingDone(done: StudioProcessingState.Done) {
        val report = done.report
        withContext(Dispatchers.IO) { runCatching { abPlayer.load(done.request.rawFile, report.studioFile) } }
        val refreshed = if (done.request.sessionId > 0L) {
            withContext(Dispatchers.IO) { sessionRepository.getById(done.request.sessionId) }
        } else {
            null
        }
        _uiState.update {
            it.copy(
                activeSession = refreshed ?: it.activeSession,
                studioFile = report.studioFile,
                processingReport = report,
                isProcessing = false,
                processingProgress = null,
            )
        }
        studioProcessing.acknowledge(done.request)
    }

    private fun processingFailureNotice(err: Throwable): UiText = when (err) {
        is StudioInputTooLongException -> UiText.of(
            R.string.studio_input_too_long_fmt,
            maxOf(1L, err.actualDurationMs / 60_000L),
            maxOf(1L, err.maxDurationMs / 60_000L),
        )
        is OutOfMemoryError -> UiText.of(R.string.studio_out_of_memory)
        else -> {
            Log.e(TAG, "Pemrosesan Studio gagal", err)
            UiText.of(R.string.studio_processing_failed)
        }
    }

    fun exportWav(uri: Uri) {
        val source = _uiState.value.studioFile ?: _uiState.value.rawFile ?: return
        if (!source.exists()) return
        viewModelScope.launch {
            runCatching { audioExporter.exportWav(source, uri) }
                .onSuccess { _uiState.update { it.copy(statusNotice = UiText.of(R.string.studio_export_wav_ok)) } }
                .onFailure { err ->
                    Log.e(TAG, "Ekspor WAV gagal", err)
                    _uiState.update { it.copy(statusNotice = UiText.of(R.string.studio_export_failed_fmt, "WAV")) }
                }
        }
    }

    fun exportM4a(uri: Uri) {
        val source = _uiState.value.studioFile ?: _uiState.value.rawFile ?: return
        if (!source.exists()) return
        viewModelScope.launch {
            _uiState.update { it.copy(statusNotice = UiText.of(R.string.studio_export_m4a_converting)) }
            runCatching { audioExporter.exportM4a(source, uri) }
                .onSuccess { _uiState.update { it.copy(statusNotice = UiText.of(R.string.studio_export_m4a_ok)) } }
                .onFailure { err ->
                    Log.e(TAG, "Ekspor M4A gagal", err)
                    _uiState.update { it.copy(statusNotice = UiText.of(R.string.studio_export_failed_fmt, "M4A")) }
                }
        }
    }

    override fun onCleared() {
        abPlayer.release()
        super.onCleared()
    }

    companion object {
        private const val TAG = "VocaStudioVm"

        fun factory(sessionId: Long, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    RecordStudioSessionViewModel(
                        sessionId = sessionId,
                        sessionRepository = container.sessionRepository,
                        audioFileManager = container.audioFileManager,
                        modelManager = container.modelManager,
                        studioProcessing = container.studioProcessing,
                        audioExporter = container.audioExporter,
                        recordingController = container.recordingController,
                        noiseReductionPreferences = container.noiseReductionPreferences,
                        appContext = container.appContext,
                    ) as T
            }
    }
}
