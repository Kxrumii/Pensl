package id.voca.audio.di

import android.content.Context
import kotlinx.coroutines.withContext
import android.os.Build
import id.voca.engine.AudioMaster
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.net.toUri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import id.voca.audio.core.audio.AppNoiseReduction
import id.voca.audio.core.audio.AudioExporter
import id.voca.audio.core.audio.BackendDenoiseEngine
import id.voca.audio.core.audio.MossFormerDenoiseAdapter
import id.voca.audio.core.audio.NoiseReductionPort
import id.voca.audio.core.audio.NoiseReductionRenderer
import id.voca.audio.core.audio.SherpaDenoiseAdapter
import id.voca.audio.core.audio.MossFormerSpeechDenoiser
import id.voca.audio.core.audio.RecordingSessionController
import id.voca.audio.core.audio.importer.AudioImporter
import id.voca.audio.core.audio.importer.ImportSource
import id.voca.audio.core.audio.importer.MediaCodecDecoder
import id.voca.audio.core.audio.importer.PcmCacheProvider
import id.voca.audio.core.audio.SherpaSpeechDenoiser
import id.voca.audio.core.audio.export.ExportCoordinator
import id.voca.audio.core.audio.export.ExportPlanner
import id.voca.audio.core.audio.export.AudioEncoder
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportOptions
import id.voca.audio.core.audio.export.Originals
import id.voca.audio.core.audio.export.hasEncoder
import id.voca.audio.core.settings.ExportPreferences
import id.voca.audio.core.audio.export.ExportPipeline
import id.voca.audio.core.audio.export.ExportService
import id.voca.engine.AutoLevel
import id.voca.engine.OfflineExport
import id.voca.audio.core.audio.model.AiModelManager
import id.voca.audio.core.audio.model.DeviceCapabilityChecker
import id.voca.audio.core.data.LegacyCleanup
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.local.VocaDatabase
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.settings.AppearanceRepository
import id.voca.audio.core.settings.NoiseReductionPreferences
import java.io.File
import java.io.FileNotFoundException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Kontainer Dependency Injection manual aplikasi VOCA (tanpa Hilt).
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    private val startedAt = System.currentTimeMillis()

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

    val projectRepository: ProjectRepository by lazy {
        ProjectRepository(database.libraryDao(), audioFileManager)
    }

    val pcmCacheProvider: PcmCacheProvider by lazy {
        PcmCacheProvider(appContext.cacheDir, audioFileManager, MediaCodecDecoder())
    }
    val audioImporter: AudioImporter by lazy {
        AudioImporter(
            files = audioFileManager,
            cache = pcmCacheProvider,
            repository = projectRepository,
            freeBytes = { appContext.filesDir.usableSpace },
            resolve = ::importSourceOf,
        )
    }

    private fun importSourceOf(uri: Uri): ImportSource {
        val resolver = appContext.contentResolver
        var name: String? = null
        var size: Long? = null
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) {
                name = it.getString(0)
                size = if (it.isNull(1)) null else it.getLong(1)
            }
        }
        return ImportSource(name, size) { resolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString()) }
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
    private val noiseReductionRenderer: NoiseReductionRenderer by lazy {
        NoiseReductionRenderer(
            engine = BackendDenoiseEngine(
                SherpaDenoiseAdapter(sherpaDenoiser),
                MossFormerDenoiseAdapter(mossFormerDenoiser),
            ),
            cacheDir = File(appContext.cacheDir, "nr"),
        )
    }
    val noiseReduction: NoiseReductionPort by lazy {
        AppNoiseReduction(noiseReductionPreferences, audioFileManager, noiseReductionRenderer)
    }

    val exportPreferences: ExportPreferences by lazy {
        ExportPreferences(PreferenceDataStoreFactory.create { appContext.preferencesDataStoreFile("export") })
    }

    /** Format yang punya encoder di perangkat ini. */
    suspend fun exportCodecs(): List<ExportCodec> = withContext(Dispatchers.Default) {
        ExportOptions.codecs(Build.VERSION.SDK_INT, ::hasEncoder)
    }

    private val audioExporter: AudioExporter by lazy { AudioExporter(appContext) }
    val originals: Originals by lazy { Originals(audioFileManager::resolveRecordingFile, audioExporter) }
    private val exports = id.voca.audio.core.audio.export.ExportWorkspace(File(appContext.cacheDir, "export"))
    internal val interruptedExport = kotlinx.coroutines.flow.MutableStateFlow(false)
    val exportCoordinator: ExportCoordinator by lazy {
        val planner = ExportPlanner(
            repository = projectRepository,
            preparePcm = pcmCacheProvider::ensure,
            noiseReduction = noiseReduction,
            autoLevel = { file, preset -> AutoLevel.compute(file, preset) },
        )
        val freeBytes = { appContext.cacheDir.usableSpace }
        val decoder = MediaCodecDecoder()
        val pipeline = ExportPipeline(
            plan = planner::plan,
            render = { graph, source, out, onProgress -> OfflineExport.render(graph, source, out, onProgress) },
            open = { uri -> decoder.open { it.setDataSource(appContext, uri.toUri(), null) } },
            encoder = AudioEncoder(),
            master = { input, output, mono, targetLufs, ceilingDbtp, onProgress ->
                AudioMaster.process(input, output, mono, targetLufs, ceilingDbtp, onProgress)
            },
            freeBytes = freeBytes,
        )
        ExportCoordinator(
            scope = applicationScope,
            produce = { job, dir, progress ->
                val item = job.projectId?.let { projectRepository.get(it) }
                val source = item?.let { audioFileManager.resolveRecordingFile(it.asset.fileName) }
                source?.let { id.voca.audio.core.audio.AudioLeases.acquire(it) }.use {
                    pipeline.produce(job, dir, progress)
                }
            },
            target = audioExporter,
            workDir = exports.directory,
            freeBytes = freeBytes,
            // Service hanya pelindung: bila gagal dimulai, ekspor tetap jalan selama aplikasi terbuka.
            onStarted = { read, write -> ExportService.start(appContext, read, write) },
        )
    }
    val recordingController: RecordingSessionController by lazy {
        RecordingSessionController(
            context = appContext,
            scope = applicationScope,
        )
    }

    fun initializeAsync() {
        applicationScope.launch(Dispatchers.IO) {
            startupStep("model") { modelManager.syncWithDisk() }
            startupStep("cache") {
                noiseReductionRenderer.pruneCache()
                audioFileManager.deleteInterruptedCacheFiles(startedAt)
                pcmCacheProvider.prune()
            }
            startupStep("ekspor") {
                interruptedExport.value = exports.recover()
            }
            // Pembersihan dulu, supaya berkas yang harus dihapus tidak dipulihkan sebagai rekaman.
            startupStep("pembersihan") {
                LegacyCleanup(database.libraryDao(), audioFileManager, appContext.filesDir).run()
            }
            startupStep("pemulihan") { projectRepository.recoverOrphans(recordingController::inUseFileNames) }
        }
    }

    /** Kegagalan satu langkah (misalnya penyimpanan penuh) tidak boleh menutup aplikasi atau menahan langkah lain. */
    private suspend fun startupStep(name: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AppContainer", "Langkah awal '$name' gagal", e)
        }
    }
}
