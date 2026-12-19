package id.voca.audio.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.voca.audio.R
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.history.HistoryScreen
import id.voca.audio.ui.home.HomeScreen
import id.voca.audio.ui.models.ModelManagerScreen
import id.voca.audio.ui.pages.PageOverviewScreen
import id.voca.audio.ui.practice.ProjectEditorScreen
import id.voca.audio.ui.practice.ProjectListScreen
import id.voca.audio.ui.record.RecordStudioSessionScreen
import id.voca.audio.ui.review.PracticeReviewScreen
import id.voca.audio.ui.review.SessionReviewScreen
import id.voca.audio.ui.settings.AboutSettingsScreen
import id.voca.audio.ui.settings.AppearanceSettingsScreen
import id.voca.audio.ui.settings.NoiseReductionSettingsScreen
import id.voca.audio.ui.settings.SettingsScreen
import id.voca.audio.ui.settings.StorageSettingsScreen
import id.voca.audio.ui.theme.VocaMotion
import id.voca.audio.ui.theme.rememberMotionEnabled
import id.voca.audio.ui.workspace.WorkspaceScreen

object VocaRoutes {
    // Home adalah hub tanpa navbar. Latihan dan Riwayat dibuka dari baris di Home, Settings lewat ikon.
    const val HOME = "home"
    const val PROJECTS = "projects"
    const val HISTORY = "history"
    const val MODELS = "models"
    const val SETTINGS = "settings"
    const val SETTINGS_APPEARANCE = "settings_appearance"
    const val SETTINGS_NOISE_REDUCTION = "settings_noise_reduction"
    const val SETTINGS_STORAGE = "settings_storage"
    const val SETTINGS_ABOUT = "settings_about"

    // Sub-routes
    const val PRACTICE_PROJECT_EDITOR = "practice_project_editor"
    const val PROJECT_PAGES = "project_pages"
    const val PRACTICE_SESSION = "practice_session"
    const val PRACTICE_REVIEW = "practice_review"
    const val SESSION_REVIEW = "session_review"
    const val RECORD_SESSION_STUDIO = "record_session_studio"

    const val ARG_PROJECT_ID = "projectId"
    const val ARG_SESSION_ID = "sessionId"

    const val PRACTICE_PROJECT_EDITOR_PATTERN = "$PRACTICE_PROJECT_EDITOR/{$ARG_PROJECT_ID}"
    const val PROJECT_PAGES_PATTERN = "$PROJECT_PAGES/{$ARG_PROJECT_ID}"
    const val ARG_PAGE_ID = "pageId"
    const val PRACTICE_SESSION_PATTERN = "$PRACTICE_SESSION/{$ARG_PROJECT_ID}?$ARG_PAGE_ID={$ARG_PAGE_ID}"
    const val PRACTICE_REVIEW_PATTERN = "$PRACTICE_REVIEW/{$ARG_SESSION_ID}"
    const val SESSION_REVIEW_PATTERN = "$SESSION_REVIEW/{$ARG_SESSION_ID}"
    const val RECORD_SESSION_STUDIO_PATTERN = "$RECORD_SESSION_STUDIO/{$ARG_SESSION_ID}"

    fun practiceProjectEditor(projectId: Long = 0L): String = "$PRACTICE_PROJECT_EDITOR/$projectId"
    fun projectPages(projectId: Long): String = "$PROJECT_PAGES/$projectId"
    fun practiceSession(projectId: Long, pageId: Long = 0L): String = "$PRACTICE_SESSION/$projectId?$ARG_PAGE_ID=$pageId"
    fun practiceReview(sessionId: Long): String = "$PRACTICE_REVIEW/$sessionId"

    fun sessionReview(practiceSessionId: Long): String = "$SESSION_REVIEW/$practiceSessionId"
    fun recordSessionStudio(sessionId: Long = 0L): String = "$RECORD_SESSION_STUDIO/$sessionId"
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
            startDestination = VocaRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            // Layar anak masuk dari kanan sedikit sambil memudar, layar induk bergeser pelan ke kiri.
            // Predictive back memakai pasangan pop yang sama. Tanpa gerak bila animasi sistem dimatikan.
            enterTransition = {
                if (!motionEnabled) {
                    EnterTransition.None
                } else {
                    slideInHorizontally(VocaMotion.enter(VocaMotion.Medium)) { it / 6 } +
                        fadeIn(VocaMotion.enter(VocaMotion.Medium))
                }
            },
            exitTransition = {
                if (!motionEnabled) {
                    ExitTransition.None
                } else {
                    slideOutHorizontally(VocaMotion.exit(VocaMotion.Medium)) { -it / 10 } +
                        fadeOut(VocaMotion.exit())
                }
            },
            popEnterTransition = {
                if (!motionEnabled) {
                    EnterTransition.None
                } else {
                    slideInHorizontally(VocaMotion.enter(VocaMotion.Medium)) { -it / 10 } +
                        fadeIn(VocaMotion.enter(VocaMotion.Medium))
                }
            },
            popExitTransition = {
                if (!motionEnabled) {
                    ExitTransition.None
                } else {
                    slideOutHorizontally(VocaMotion.exit(VocaMotion.Medium)) { it / 6 } +
                        fadeOut(VocaMotion.exit())
                }
            },
        ) {
            composable(route = VocaRoutes.HOME) {
                HomeScreen(
                    projectRepository = container.projectRepository,
                    practiceSessionRepository = container.practiceSessionRepository,
                    recordingRepository = container.sessionRepository,
                    onRecord = { navController.navigate(VocaRoutes.recordSessionStudio(0L)) },
                    onContinuePractice = { projectId ->
                        navController.navigate(VocaRoutes.practiceSession(projectId))
                    },
                    onOpenProjects = { navController.navigate(VocaRoutes.PROJECTS) { launchSingleTop = true } },
                    onOpenHistory = { navController.navigate(VocaRoutes.HISTORY) { launchSingleTop = true } },
                    onOpenSettings = { navController.navigate(VocaRoutes.SETTINGS) { launchSingleTop = true } },
                )
            }
            composable(route = VocaRoutes.PROJECTS) {
                ProjectListScreen(
                    projectRepository = container.projectRepository,
                    practiceSessionRepository = container.practiceSessionRepository,
                    canvasRepository = container.canvasRepository,
                    onBack = { navController.popBackStack() },
                    onStartPractice = { projectId -> navController.navigate(VocaRoutes.practiceSession(projectId)) },
                    onEditProject = { projectId -> navController.navigate(VocaRoutes.practiceProjectEditor(projectId)) },
                    onOpenPages = { projectId -> navController.navigate(VocaRoutes.projectPages(projectId)) },
                    onCreateBlank = { navController.navigate(VocaRoutes.practiceProjectEditor(0L)) },
                    onProjectFromPreset = { projectId -> navController.navigate(VocaRoutes.practiceSession(projectId)) },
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
                    processingCoordinator = container.studioProcessing,
                    sessionRepository = container.sessionRepository,
                    recordingController = container.recordingController,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(route = VocaRoutes.SETTINGS_ABOUT) {
                AboutSettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(route = VocaRoutes.HISTORY) {
                HistoryScreen(
                    sessionRepository = container.sessionRepository,
                    practiceSessionRepository = container.practiceSessionRepository,
                    projectRepository = container.projectRepository,
                    onOpenRecording = { session ->
                        if (session.mode == SessionMode.PRACTICE.name) {
                            navController.navigate(VocaRoutes.practiceReview(session.id))
                        } else {
                            navController.navigate(VocaRoutes.recordSessionStudio(session.id))
                        }
                    },
                    onOpenPracticeSession = { practiceSessionId ->
                        navController.navigate(VocaRoutes.sessionReview(practiceSessionId))
                    },
                    onBack = { navController.popBackStack() },
                )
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
            composable(
                route = VocaRoutes.PRACTICE_PROJECT_EDITOR_PATTERN,
                arguments = listOf(
                    navArgument(VocaRoutes.ARG_PROJECT_ID) {
                        type = NavType.LongType
                        defaultValue = 0L
                    },
                ),
            ) { backStackEntry ->
                val projectId = backStackEntry.arguments?.getLong(VocaRoutes.ARG_PROJECT_ID) ?: 0L
                ProjectEditorScreen(
                    projectId = projectId,
                    container = container,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable(
                route = VocaRoutes.PROJECT_PAGES_PATTERN,
                arguments = listOf(
                    navArgument(VocaRoutes.ARG_PROJECT_ID) {
                        type = NavType.LongType
                    },
                ),
            ) { backStackEntry ->
                val projectId = backStackEntry.arguments?.getLong(VocaRoutes.ARG_PROJECT_ID) ?: 0L
                PageOverviewScreen(
                    projectId = projectId,
                    container = container,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPage = { pageId -> navController.navigate(VocaRoutes.practiceSession(projectId, pageId)) },
                )
            }
            composable(
                route = VocaRoutes.PRACTICE_SESSION_PATTERN,
                arguments = listOf(
                    navArgument(VocaRoutes.ARG_PROJECT_ID) { type = NavType.LongType },
                    navArgument(VocaRoutes.ARG_PAGE_ID) {
                        type = NavType.LongType
                        defaultValue = 0L
                    },
                ),
            ) { backStackEntry ->
                val projectId = backStackEntry.arguments?.getLong(VocaRoutes.ARG_PROJECT_ID) ?: 0L
                val pageId = backStackEntry.arguments?.getLong(VocaRoutes.ARG_PAGE_ID)?.takeIf { it > 0L }
                WorkspaceScreen(
                    projectId = projectId,
                    pageId = pageId,
                    container = container,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenTake = { recordingId -> navController.navigate(VocaRoutes.practiceReview(recordingId)) },
                    onOpenSessionReview = { practiceSessionId ->
                        navController.navigate(VocaRoutes.sessionReview(practiceSessionId))
                    },
                )
            }
            composable(
                route = VocaRoutes.SESSION_REVIEW_PATTERN,
                arguments = listOf(navArgument(VocaRoutes.ARG_SESSION_ID) { type = NavType.LongType }),
            ) { backStackEntry ->
                SessionReviewScreen(
                    sessionId = backStackEntry.arguments?.getLong(VocaRoutes.ARG_SESSION_ID) ?: 0L,
                    container = container,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenTake = { recordingId -> navController.navigate(VocaRoutes.practiceReview(recordingId)) },
                )
            }
            composable(
                route = VocaRoutes.PRACTICE_REVIEW_PATTERN,
                arguments = listOf(
                    navArgument(VocaRoutes.ARG_SESSION_ID) {
                        type = NavType.LongType
                    },
                ),
            ) { backStackEntry ->
                val sessionId = backStackEntry.arguments?.getLong(VocaRoutes.ARG_SESSION_ID) ?: 0L
                PracticeReviewScreen(
                    sessionId = sessionId,
                    container = container,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenInStudio = { studioSessionId ->
                        navController.navigate(VocaRoutes.recordSessionStudio(studioSessionId))
                    },
                )
            }
            composable(
                route = VocaRoutes.RECORD_SESSION_STUDIO_PATTERN,
                arguments = listOf(
                    navArgument(VocaRoutes.ARG_SESSION_ID) {
                        type = NavType.LongType
                        defaultValue = 0L
                    },
                ),
            ) { backStackEntry ->
                val sessionId = backStackEntry.arguments?.getLong(VocaRoutes.ARG_SESSION_ID) ?: 0L
                RecordStudioSessionScreen(
                    sessionId = sessionId,
                    container = container,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenModelManager = {
                        navController.navigate(VocaRoutes.MODELS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
        }
    }
}
