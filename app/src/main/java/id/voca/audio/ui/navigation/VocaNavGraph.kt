package id.voca.audio.ui.navigation

import android.content.Context
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.data.local.ModelDownloadStatus
import id.voca.audio.core.settings.DefaultNoiseReductionModel
import id.voca.audio.core.audio.importer.sampleMelody
import androidx.navigation.NavType
import androidx.navigation.navArgument
import id.voca.audio.core.audio.playback.AudioEnginePort
import id.voca.audio.core.audio.playback.PendingPlayback
import id.voca.audio.core.audio.playback.PlaybackController
import id.voca.audio.core.audio.playback.registerNoisyReceiver
import id.voca.audio.core.audio.playback.SystemAudioFocus
import id.voca.audio.core.audio.waveformDisplayLevels
import id.voca.audio.core.audio.waveformPeaks
import id.voca.audio.core.audio.waveformProcessed
import java.io.File
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import id.voca.audio.ui.convert.ConvertFile
import id.voca.audio.ui.convert.ConvertReportDialog
import id.voca.audio.ui.convert.ConvertScreen
import id.voca.audio.ui.convert.ConvertViewModel
import id.voca.audio.ui.convert.convertReport
import id.voca.audio.ui.convert.documentName
import id.voca.audio.ui.share.ShareDialog
import id.voca.audio.ui.share.ShareViewModel
import id.voca.audio.ui.share.reportRejectedShare
import id.voca.audio.ui.export.ExportViewModel
import id.voca.audio.ui.project.ProjectScreen
import id.voca.audio.ui.project.ProjectViewModel
import id.voca.audio.ui.record.RecordScreen
import id.voca.audio.ui.record.RecordViewModel
import id.voca.engine.AutoLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.lifecycle.SavedStateHandle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.core.net.toUri
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import id.voca.audio.R
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.common.projectTitle
import id.voca.audio.ui.library.ImportRun
import id.voca.audio.ui.library.LibraryScreen
import id.voca.audio.ui.library.LibraryViewModel
import id.voca.audio.ui.models.ModelManagerScreen
import id.voca.audio.ui.settings.AboutSettingsScreen
import id.voca.audio.ui.settings.AppearanceSettingsScreen
import id.voca.audio.ui.settings.NoiseReductionSettingsScreen
import id.voca.audio.ui.settings.SettingsScreen
import id.voca.audio.ui.settings.StorageSettingsScreen
import id.voca.audio.ui.theme.Appearance
import id.voca.audio.ui.theme.LocalMotionEnabled
import id.voca.audio.ui.theme.VocaMotion
import id.voca.audio.ui.theme.rememberMotionEnabled
import id.voca.audio.ui.theme.sketchSurfaceBackground

private const val FadeOutMillis = 90
private const val FadeInMillis = 180
private const val WaveformBars = 120

private val FadeThroughOut: ExitTransition =
    fadeOut(tween(durationMillis = FadeOutMillis, easing = VocaMotion.Accelerate))
private val FadeThroughIn: EnterTransition =
    fadeIn(tween(durationMillis = FadeInMillis, delayMillis = FadeOutMillis, easing = VocaMotion.Decelerate))

object VocaRoutes {
    const val LIBRARY = "library"
    const val RECORD = "record"
    const val PROJECT = "project/{id}?mode={mode}&preset={preset}"
    fun project(id: Long, mode: String? = null, preset: String? = null): String {
        val params = buildList {
            if (mode != null) add("mode=$mode")
            if (preset != null) add("preset=$preset")
        }
        return if (params.isEmpty()) "project/$id" else "project/$id?${params.joinToString("&")}"
    }
    const val CONVERT = "convert"
    const val MODELS = "models"
    const val SETTINGS = "settings"
    const val SETTINGS_APPEARANCE = "settings_appearance"
    const val SETTINGS_NOISE_REDUCTION = "settings_noise_reduction"
    const val SETTINGS_STORAGE = "settings_storage"
    const val SETTINGS_ABOUT = "settings_about"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocaNavGraph(
    container: AppContainer,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    share: ShareViewModel = viewModel(),
) {
    val appearance by container.appearanceRepository.appearance.collectAsStateWithLifecycle(initialValue = Appearance())
    val motionEnabled by rememberMotionEnabled(reduceMotionOverride = appearance.reduceMotion)
    val shared by share.state.collectAsStateWithLifecycle()
    val shareContext = LocalContext.current
    val route = navController.currentBackStackEntryAsState().value?.destination?.route

    val interrupted by container.interruptedExport.collectAsStateWithLifecycle()
    if (interrupted && shared.asking.isEmpty() && route != VocaRoutes.RECORD) {
        fun dismiss() { container.interruptedExport.value = false }
        AlertDialog(onDismissRequest = ::dismiss, text = { Text(stringResource(R.string.editor_interrupted)) },
            confirmButton = {
                TextButton(onClick = ::dismiss) { Text(stringResource(R.string.library_dismiss)) }
            })
    }

    val batchReport by container.exportCoordinator.batchReport.collectAsStateWithLifecycle()
    batchReport?.let(::convertReport)?.let { report ->
        ConvertReportDialog(report, onClose = container.exportCoordinator::acknowledgeBatch)
    }

    // Selama merekam, pertanyaannya menunggu: pindah layar akan memutus layar rekam.
    if (shared.asking.isNotEmpty() && route != null && route != VocaRoutes.RECORD) {
        ShareDialog(
            count = shared.asking.size,
            onEffects = {
                shareContext.reportRejectedShare(share.toLibrary())
                if (route != VocaRoutes.LIBRARY) navController.navigate(VocaRoutes.LIBRARY) { launchSingleTop = true }
            },
            onConvert = {
                shareContext.reportRejectedShare(share.toConverter())
                navController.navigate(VocaRoutes.CONVERT) { launchSingleTop = true }
            },
            onDismiss = share::dismiss,
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalMotionEnabled provides motionEnabled) {
        Scaffold(
            modifier = modifier.fillMaxSize().sketchSurfaceBackground(),
            containerColor = Color.Transparent,
            contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
        ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = VocaRoutes.LIBRARY,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            // Fade-through: layar lama memudar dulu, baru layar baru muncul. Tanpa geser, jadi tidak ada dua layar
            // setengah transparan yang bertumpuk dan komposisi pertama layar tujuan tidak berebut dengan gerak.
            // Pasangan pop sama persis, supaya predictive back konsisten. Tanpa gerak bila animasi sistem dimatikan.
            enterTransition = { if (motionEnabled) FadeThroughIn else EnterTransition.None },
            exitTransition = { if (motionEnabled) FadeThroughOut else ExitTransition.None },
            popEnterTransition = { if (motionEnabled) FadeThroughIn else EnterTransition.None },
            popExitTransition = { if (motionEnabled) FadeThroughOut else ExitTransition.None },
        ) {
            composable(route = VocaRoutes.LIBRARY) {
                val context = LocalContext.current.applicationContext
                val library = viewModel<LibraryViewModel>(
                    factory = viewModelFactory {
                        initializer {
                            LibraryViewModel(
                                repository = container.projectRepository,
                                titleOf = { projectTitle(context, it) },
                                copyTitle = { context.getString(R.string.library_copy_title_fmt, it) },
                                originals = container.originals,
                            )
                        }
                    },
                )
                // Impor lain yang masih jalan ditunggu dulu.
                val importing = library.state.collectAsStateWithLifecycle().value.importProgress != null
                LaunchedEffect(shared.forLibrary, importing) {
                    if (shared.forLibrary.isNotEmpty() && !importing) {
                        library.importAll(
                            share.libraryTook().map<String, ImportRun> { uri ->
                                { progress -> container.audioImporter.import(uri.toUri(), progress) }
                            },
                        )
                    }
                }
                val lastSimpleMode by container.appearanceRepository.lastSimpleMode.collectAsStateWithLifecycle(initialValue = true)
                LibraryScreen(
                    viewModel = library,
                    onSample = {
                        library.importSample { progress ->
                            val sample = withContext(Dispatchers.Default) {
                                sampleMelody(context.getString(R.string.editor_demo_name)) { context.resources.openRawResource(R.raw.sketsa_terakhir) }
                            }
                            container.audioImporter.import(sample, progress)
                        }
                    },
                    onImport = { uri -> library.import { progress -> container.audioImporter.import(uri, progress) } },
                    onOpenProject = { navController.navigate(VocaRoutes.project(it)) { launchSingleTop = true } },
                    onOpenImported = { id ->
                        val mode = if (lastSimpleMode) "simple" else "canvas"
                        navController.navigate(VocaRoutes.project(id, mode = mode)) { launchSingleTop = true }
                    },
                    onOpenSample = { id ->
                        navController.navigate(VocaRoutes.project(id, mode = "canvas", preset = "pendar")) { launchSingleTop = true }
                    },
                    onRecord = { navController.navigate(VocaRoutes.RECORD) { launchSingleTop = true } },
                    onOpenConverter = { navController.navigate(VocaRoutes.CONVERT) { launchSingleTop = true } },
                    onOpenSettings = { navController.navigate(VocaRoutes.SETTINGS) { launchSingleTop = true } },
                )
            }
            composable(route = VocaRoutes.RECORD) {
                val record = viewModel<RecordViewModel>(
                    factory = viewModelFactory {
                        initializer {
                            RecordViewModel(
                                recorder = container.recordingController,
                                repository = container.projectRepository,
                                newFile = {
                                    container.audioFileManager.resolveRecordingFile("rec_${System.currentTimeMillis()}_raw.wav")
                                },
                            )
                        }
                    },
                )
                RecordScreen(
                    viewModel = record,
                    onBack = { navController.popBackStack() },
                    onSaved = { id ->
                        navController.navigate(VocaRoutes.project(id, mode = "simple")) { popUpTo(VocaRoutes.LIBRARY) }
                    },
                )
            }
            composable(
                route = VocaRoutes.PROJECT,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("mode") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("preset") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val projectId = entry.arguments?.getLong("id") ?: 0L
                val initialMode = entry.arguments?.getString("mode")
                val initialPreset = entry.arguments?.getString("preset")
                val context = LocalContext.current.applicationContext
                val scope = rememberCoroutineScope()
                val project = viewModel<ProjectViewModel>(
                    factory = viewModelFactory {
                        initializer {
                            projectViewModel(
                                context, container, projectId, createSavedStateHandle(),
                                initialMode = initialMode,
                                initialPreset = initialPreset,
                                onModeChanged = { simple -> scope.launch { container.appearanceRepository.setLastSimpleMode(simple) } },
                            )
                        }
                    },
                )
                val export by container.exportCoordinator.state.collectAsStateWithLifecycle()
                val modelList by container.modelManager.observeModels().collectAsStateWithLifecycle(initialValue = emptyList())
                val readyModels = modelList.filter { it.status == ModelDownloadStatus.READY }.map { it.spec.model }.toSet()
                val defaultNrModel by container.noiseReductionPreferences.defaultModel.collectAsStateWithLifecycle(
                    initialValue = DefaultNoiseReductionModel,
                )
                ProjectScreen(
                    projectId = projectId,
                    viewModel = project,
                    export = export,
                    exportForm = viewModel<ExportViewModel>(
                        factory = viewModelFactory {
                            initializer { ExportViewModel(container.exportPreferences, container::exportCodecs) }
                        },
                    ),
                    onExport = { container.exportCoordinator.start(listOf(it)) },
                    onCancelExport = container.exportCoordinator::cancel,
                    onExportSeen = container.exportCoordinator::acknowledge,
                    onBack = { navController.popBackStack() },
                    onOpenModels = { navController.navigate(VocaRoutes.MODELS) { launchSingleTop = true } },
                    readyModels = readyModels,
                    defaultNrModel = defaultNrModel,
                    onSelectDefaultNrModel = { model ->
                        scope.launch { container.noiseReductionPreferences.setDefaultModel(model) }
                    },
                )
            }
            composable(route = VocaRoutes.CONVERT) {
                val convert = viewModel<ConvertViewModel>(
                    factory = viewModelFactory {
                        initializer {
                            ConvertViewModel(startExport = container.exportCoordinator::start, savedState = createSavedStateHandle())
                        }
                    },
                )
                val export by container.exportCoordinator.state.collectAsStateWithLifecycle()
                val context = LocalContext.current.applicationContext
                LaunchedEffect(shared.forConverter) {
                    val uris = shared.forConverter
                    if (uris.isEmpty()) return@LaunchedEffect
                    convert.add(
                        uris.map {
                            val uri = it.toUri()
                            ConvertFile(it, context.documentName(uri) ?: uri.lastPathSegment.orEmpty())
                        },
                    )
                    share.converterTook(uris)
                }
                ConvertScreen(
                    viewModel = convert,
                    form = viewModel<ExportViewModel>(
                        factory = viewModelFactory {
                            initializer { ExportViewModel(container.exportPreferences, container::exportCodecs) }
                        },
                    ),
                    export = export,
                    batchReport = batchReport,
                    onCancel = container.exportCoordinator::cancel,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(route = VocaRoutes.SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAppearance = { navController.navigate(VocaRoutes.SETTINGS_APPEARANCE) { launchSingleTop = true } },
                    onOpenNoiseReduction = {
                        navController.navigate(VocaRoutes.SETTINGS_NOISE_REDUCTION) { launchSingleTop = true }
                    },
                    onOpenStorage = { navController.navigate(VocaRoutes.SETTINGS_STORAGE) { launchSingleTop = true } },
                    onOpenAbout = { navController.navigate(VocaRoutes.SETTINGS_ABOUT) { launchSingleTop = true } },
                )
            }
            composable(route = VocaRoutes.SETTINGS_APPEARANCE) {
                AppearanceSettingsScreen(
                    repository = container.appearanceRepository,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(route = VocaRoutes.SETTINGS_NOISE_REDUCTION) {
                NoiseReductionSettingsScreen(
                    preferences = container.noiseReductionPreferences,
                    modelManager = container.modelManager,
                    onBack = { navController.popBackStack() },
                    onOpenModels = { navController.navigate(VocaRoutes.MODELS) { launchSingleTop = true } },
                )
            }
            composable(route = VocaRoutes.SETTINGS_STORAGE) {
                StorageSettingsScreen(
                    audioFileManager = container.audioFileManager,
                    projectRepository = container.projectRepository,
                    recordingController = container.recordingController,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(route = VocaRoutes.SETTINGS_ABOUT) {
                AboutSettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(route = VocaRoutes.MODELS) {
                Column(modifier = Modifier.fillMaxSize()) {
                    VocaTopBar(
                        title = stringResource(R.string.models_title),
                        onBack = { navController.popBackStack() },
                    )
                    ModelManagerScreen(
                        modelManager = container.modelManager,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        }
    }
}

private fun projectViewModel(
    context: Context,
    container: AppContainer,
    projectId: Long,
    session: SavedStateHandle,
    initialMode: String? = null,
    initialPreset: String? = null,
    onModeChanged: (Boolean) -> Unit = {},
) = ProjectViewModel(
    session = session,
    projectId = projectId,
    repository = container.projectRepository,
    newPlayback = { scope ->
        lateinit var controller: PlaybackController
        val focus = SystemAudioFocus(context) { controller.onFocusLost() }
        controller = PlaybackController(null, focus, scope, sourceFactory = { PendingPlayback(AudioEnginePort()) }) { onNoisy ->
            registerNoisyReceiver(context.applicationContext, onNoisy)
        }
        controller
    },
    preparePcm = container.pcmCacheProvider::ensure,
    autoLevel = { file, preset -> AutoLevel.compute(file, preset) },
    noiseReduction = container.noiseReduction,
    levels = { file -> withContext(Dispatchers.IO) { waveformDisplayLevels(waveformPeaks(file, WaveformBars)) } },
    titleOf = { projectTitle(context, it) },
    initialMode = initialMode,
    initialPreset = initialPreset,
    onModeChanged = onModeChanged,
    processedLevels = { file, graph ->
        withContext(Dispatchers.Default) {
            waveformProcessed(file, graph, File(context.cacheDir, "pcm"), bars = 360)
        }
    },
)
