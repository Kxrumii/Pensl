package id.voca.audio.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import id.voca.audio.R
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.common.projectTitle
import id.voca.audio.ui.library.LibraryScreen
import id.voca.audio.ui.library.LibraryViewModel
import id.voca.audio.ui.models.ModelManagerScreen
import id.voca.audio.ui.settings.AboutSettingsScreen
import id.voca.audio.ui.settings.AppearanceSettingsScreen
import id.voca.audio.ui.settings.NoiseReductionSettingsScreen
import id.voca.audio.ui.settings.SettingsScreen
import id.voca.audio.ui.settings.StorageSettingsScreen
import id.voca.audio.ui.theme.VocaMotion
import id.voca.audio.ui.theme.rememberMotionEnabled

private const val FadeOutMillis = 90
private const val FadeInMillis = 180

private val FadeThroughOut: ExitTransition =
    fadeOut(tween(durationMillis = FadeOutMillis, easing = VocaMotion.Accelerate))
private val FadeThroughIn: EnterTransition =
    fadeIn(tween(durationMillis = FadeInMillis, delayMillis = FadeOutMillis, easing = VocaMotion.Decelerate))

object VocaRoutes {
    const val LIBRARY = "library"
    const val RECORD = "record"
    const val PROJECT = "project/{id}"
    fun project(id: Long) = "project/$id"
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
) {
    val motionEnabled by rememberMotionEnabled()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = VocaRoutes.LIBRARY,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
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
                            )
                        }
                    },
                )
                LibraryScreen(
                    viewModel = library,
                    onImport = { uri -> library.import { progress -> container.audioImporter.import(uri, progress) } },
                    onOpenProject = { navController.navigate(VocaRoutes.project(it)) { launchSingleTop = true } },
                    onRecord = { navController.navigate(VocaRoutes.RECORD) { launchSingleTop = true } },
                    onOpenSettings = { navController.navigate(VocaRoutes.SETTINGS) { launchSingleTop = true } },
                )
            }
            // Layar rekam dan project menyusul di Task 9.
            composable(route = VocaRoutes.RECORD) {
                VocaTopBar(title = stringResource(R.string.library_record), onBack = { navController.popBackStack() })
            }
            composable(route = VocaRoutes.PROJECT) {
                VocaTopBar(title = stringResource(R.string.home_title), onBack = { navController.popBackStack() })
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
