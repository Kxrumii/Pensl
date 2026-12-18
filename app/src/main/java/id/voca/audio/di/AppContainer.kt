package id.voca.audio.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import id.voca.audio.R
import id.voca.audio.core.audio.AudioExporter
import id.voca.audio.core.audio.MossFormerSpeechDenoiser
import id.voca.audio.core.audio.RecordingSessionController
import id.voca.audio.core.audio.SherpaSpeechDenoiser
import id.voca.audio.core.audio.StudioProcessingCoordinator
import id.voca.audio.core.audio.StudioProcessingPipeline
import id.voca.audio.core.audio.model.AiModelManager
import id.voca.audio.core.audio.model.DeviceCapabilityChecker
import id.voca.audio.core.data.local.VocaDatabase
import id.voca.audio.core.data.repository.CanvasRepository
import id.voca.audio.core.data.repository.PracticePresetRepository
import id.voca.audio.core.data.repository.PracticeSessionRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.settings.AppearanceRepository
import id.voca.audio.core.settings.NoiseReductionPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Kontainer Dependency Injection manual aplikasi VOCA (tanpa Hilt).
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: VocaDatabase by lazy { VocaDatabase.build(appContext) }
    val audioFileManager: AudioFileManager by lazy { AudioFileManager(appContext) }

    val appearanceRepository: AppearanceRepository by lazy {
        AppearanceRepository(
            PreferenceDataStoreFactory.create(scope = applicationScope) {
                appContext.preferencesDataStoreFile("appearance")
            },
        )
    }

    val noiseReductionPreferences: NoiseReductionPreferences by lazy {
        NoiseReductionPreferences(
            PreferenceDataStoreFactory.create(scope = applicationScope) {
                appContext.preferencesDataStoreFile("noise_reduction")
            },
        )
    }

    val presetRepository: PracticePresetRepository by lazy {
        PracticePresetRepository(database.practicePresetDao())
    }
    val projectRepository: ProjectRepository by lazy {
        ProjectRepository(
            projectDao = database.projectDao(),
            audioFileManager = audioFileManager,
            toolDao = database.pageToolDao(),
        )
    }
    val canvasRepository: CanvasRepository by lazy {
        CanvasRepository(
            pageDao = database.projectPageDao(),
            toolDao = database.pageToolDao(),
            audioFileManager = audioFileManager,
        )
    }
    val sessionRepository: RecordingSessionRepository by lazy {
        RecordingSessionRepository(
            sessionDao = database.recordingSessionDao(),
            markerDao = database.timelineMarkerDao(),
            audioFileManager = audioFileManager,
        )
    }

    val practiceSessionRepository: PracticeSessionRepository by lazy {
        PracticeSessionRepository(
            sessionDao = database.practiceSessionDao(),
            recordingDao = database.recordingSessionDao(),
            recordings = sessionRepository,
        )
    }

    val deviceCapabilityChecker: DeviceCapabilityChecker by lazy { DeviceCapabilityChecker() }
    val modelManager: AiModelManager by lazy {
        AiModelManager(
            context = appContext,
            modelDao = database.downloadedModelDao(),
            audioFileManager = audioFileManager,
            deviceCapabilityChecker = deviceCapabilityChecker,
            scope = applicationScope,
        )
    }

    val sherpaDenoiser: SherpaSpeechDenoiser by lazy { SherpaSpeechDenoiser(appContext) }
    val mossFormerDenoiser: MossFormerSpeechDenoiser by lazy { MossFormerSpeechDenoiser(appContext) }
    val studioPipeline: StudioProcessingPipeline by lazy {
        StudioProcessingPipeline(
            sherpaDenoiser = sherpaDenoiser,
            mossFormerDenoiser = mossFormerDenoiser,
        )
    }
    val studioProcessing: StudioProcessingCoordinator by lazy {
        StudioProcessingCoordinator(
            scope = applicationScope,
            process = { request, onProgress ->
                studioPipeline.processRecording(
                    rawWavFile = request.rawFile,
                    preset = request.preset,
                    dspConfig = request.preset.toDspConfig(),
                    denoiseOptions = request.denoise,
                    autoPostAiExpander = request.autoPostAiExpander,
                    applyDsp = request.applyDsp,
                    onProgress = onProgress,
                )
            },
            persist = StudioProcessingCoordinator.sessionPersister(sessionRepository),
        )
    }
    val audioExporter: AudioExporter by lazy { AudioExporter(appContext) }
    val recordingController: RecordingSessionController by lazy {
        RecordingSessionController(
            context = appContext,
            scope = applicationScope,
        )
    }

    fun initializeAsync() {
        applicationScope.launch(Dispatchers.IO) {
            presetRepository.ensureBuiltInPresetsSeeded()
            modelManager.syncWithDisk()
            sessionRepository.recoverOrphanRecordings(
                excludedFileNames = recordingController.inUseFileNames(),
            )
        }
    }
}
