package id.voca.audio.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.unit.dp
import id.voca.audio.ui.theme.VocaMotion
import id.voca.audio.ui.theme.VocaTokens
import id.voca.audio.ui.theme.rememberMotionEnabled
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.voca.audio.R
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.history.HistoryScreen
import id.voca.audio.ui.home.HomeScreen
import id.voca.audio.ui.models.ModelManagerScreen
import id.voca.audio.ui.pages.PageOverviewScreen
import id.voca.audio.ui.practice.ProjectEditorScreen
import id.voca.audio.ui.record.RecordStudioHomeScreen
import id.voca.audio.ui.settings.SettingsScreen
import id.voca.audio.ui.record.RecordStudioSessionScreen
import id.voca.audio.ui.review.PracticeReviewScreen
import id.voca.audio.ui.review.SessionReviewScreen
import id.voca.audio.ui.workspace.WorkspaceScreen

object VocaRoutes {
    // Tab utama: Home, Studio, dan Riwayat. Layar model Noise Reduction (MODELS) dibuka dari Home dan Studio.
    const val HOME = "home"
    const val RECORD_STUDIO = "record_studio"
    const val HISTORY = "history"
    const val MODELS = "models"
    const val SETTINGS = "settings"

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

private data class TopLevelDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(
        route = VocaRoutes.HOME,
        labelRes = R.string.nav_home,
        iconRes = R.drawable.ic_home,
    ),
    TopLevelDestination(
        route = VocaRoutes.RECORD_STUDIO,
        labelRes = R.string.nav_record,
        iconRes = R.drawable.ic_mic,
    ),
    TopLevelDestination(
        route = VocaRoutes.HISTORY,
        labelRes = R.string.nav_history,
        iconRes = R.drawable.ic_history,
    ),
)

private fun isTabSwitch(from: String?, to: String?): Boolean =
    topLevelDestinations.any { it.route == from } && topLevelDestinations.any { it.route == to }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocaNavGraph(
    container: AppContainer,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = topLevelDestinations.any { it.route == currentDestination?.route }
    val motionEnabled by rememberMotionEnabled()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (showBottomBar) {
                val extras = VocaTokens.extras
                val barColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                )
                Column {
                    // Paper memakai garis tipis sebagai pemisah, Studio memakai perbedaan warna latar.
                    if (!extras.panelFilled) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    NavigationBar(
                        containerColor = if (extras.panelFilled) {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        } else {
                            MaterialTheme.colorScheme.background
                        },
                        tonalElevation = 0.dp,
                    ) {
                    topLevelDestinations.forEach { destination ->
                        val selected = currentDestination?.hierarchy?.any { it.route == destination.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(id = destination.iconRes),
                                    contentDescription = stringResource(id = destination.labelRes),
                                )
                            },
                            label = {
                                Text(text = stringResource(id = destination.labelRes))
                            },
                            colors = barColors,
                        )
                    }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = VocaRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            // Layar anak masuk dari kanan sedikit sambil memudar, layar induk bergeser pelan ke kiri.
            // Perpindahan antar tab hanya memudar karena tidak ada hubungan induk dan anak.
            // Predictive back memakai pasangan pop yang sama.
            enterTransition = {
                when {
                    !motionEnabled -> EnterTransition.None
                    isTabSwitch(initialState.destination.route, targetState.destination.route) ->
                        fadeIn(VocaMotion.enter(VocaMotion.Medium))
                    else -> slideInHorizontally(VocaMotion.enter(VocaMotion.Medium)) { it / 6 } +
                        fadeIn(VocaMotion.enter(VocaMotion.Medium))
                }
            },
            exitTransition = {
                when {
                    !motionEnabled -> ExitTransition.None
                    isTabSwitch(initialState.destination.route, targetState.destination.route) ->
                        fadeOut(VocaMotion.exit())
                    else -> slideOutHorizontally(VocaMotion.exit(VocaMotion.Medium)) { -it / 10 } +
                        fadeOut(VocaMotion.exit())
                }
            },
            popEnterTransition = {
                when {
                    !motionEnabled -> EnterTransition.None
                    isTabSwitch(initialState.destination.route, targetState.destination.route) ->
                        fadeIn(VocaMotion.enter(VocaMotion.Medium))
                    else -> slideInHorizontally(VocaMotion.enter(VocaMotion.Medium)) { -it / 10 } +
                        fadeIn(VocaMotion.enter(VocaMotion.Medium))
                }
            },
            popExitTransition = {
                when {
                    !motionEnabled -> ExitTransition.None
                    isTabSwitch(initialState.destination.route, targetState.destination.route) ->
                        fadeOut(VocaMotion.exit())
                    else -> slideOutHorizontally(VocaMotion.exit(VocaMotion.Medium)) { it / 6 } +
                        fadeOut(VocaMotion.exit())
                }
            },
        ) {
            composable(route = VocaRoutes.HOME) {
                HomeScreen(
                    projectRepository = container.projectRepository,
                    canvasRepository = container.canvasRepository,
                    sessionRepository = container.practiceSessionRepository,
                    modelManager = container.modelManager,
                    onProjectFromPreset = { projectId ->
                        navController.navigate(VocaRoutes.practiceSession(projectId))
                    },
                    onCreateProject = {
                        navController.navigate(VocaRoutes.practiceProjectEditor(0L))
                    },
                    onEditProject = { projectId ->
                        navController.navigate(VocaRoutes.practiceProjectEditor(projectId))
                    },
                    onStartPractice = { projectId ->
                        navController.navigate(VocaRoutes.practiceSession(projectId))
                    },
                    onOpenPages = { projectId ->
                        navController.navigate(VocaRoutes.projectPages(projectId))
                    },
                    onQuickRecord = {
                        navController.navigate(VocaRoutes.recordSessionStudio(0L))
                    },
                    onOpenStudio = {
                        navController.navigate(VocaRoutes.RECORD_STUDIO) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenModelManager = {
                        navController.navigate(VocaRoutes.MODELS) { launchSingleTop = true }
                    },
                    onOpenSettings = {
                        navController.navigate(VocaRoutes.SETTINGS) { launchSingleTop = true }
                    },
                )
            }
            composable(route = VocaRoutes.SETTINGS) {
                SettingsScreen(
                    repository = container.appearanceRepository,
                    onBack = { navController.popBackStack() },
                    onOpenModels = {
                        navController.navigate(VocaRoutes.MODELS) { launchSingleTop = true }
                    },
                )
            }
            composable(route = VocaRoutes.RECORD_STUDIO) {
                RecordStudioHomeScreen(
                    modelManager = container.modelManager,
                    sessionRepository = container.sessionRepository,
                    onStartNewStudioSession = {
                        navController.navigate(VocaRoutes.recordSessionStudio(0L))
                    },
                    onOpenSession = { sessionId ->
                        navController.navigate(VocaRoutes.recordSessionStudio(sessionId))
                    },
                    onOpenModelManager = {
                        navController.navigate(VocaRoutes.MODELS) { launchSingleTop = true }
                    },
                )
            }
            composable(route = VocaRoutes.HISTORY) {
                HistoryScreen(
                    sessionRepository = container.sessionRepository,
                    practiceSessionRepository = container.practiceSessionRepository,
                    projectRepository = container.projectRepository,
                    audioFileManager = container.audioFileManager,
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
                )
            }
            composable(route = VocaRoutes.MODELS) {
                Column(modifier = Modifier.fillMaxSize()) {
                    TopAppBar(
                        windowInsets = WindowInsets(0),
                        title = { Text(stringResource(R.string.models_title)) },
                        navigationIcon = {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_arrow_back),
                                    contentDescription = stringResource(R.string.studio_back_desc),
                                )
                            }
                        },
                    )
                    ModelManagerScreen(
                        modelManager = container.modelManager,
                        audioFileManager = container.audioFileManager,
                        sessionRepository = container.sessionRepository,
                        recordingController = container.recordingController,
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
