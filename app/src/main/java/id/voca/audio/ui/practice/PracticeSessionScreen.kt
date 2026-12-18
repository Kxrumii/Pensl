package id.voca.audio.ui.practice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.voca.audio.R
import id.voca.audio.core.data.local.ReferenceType
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.common.KeepScreenOn
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PracticeSessionScreen(
    projectId: Long,
    container: AppContainer,
    onNavigateBack: () -> Unit,
    onSessionCompleted: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel: PracticeSessionViewModel = viewModel(
        key = "practice_session_$projectId",
        factory = PracticeSessionViewModel.factory(projectId, container),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val captureState by viewModel.recordingController.state.collectAsStateWithLifecycle()

    var showBackConfirm by remember { mutableStateOf(false) }
    val shortRecordingNotice = stringResource(R.string.studio_short_recording_discarded)

    KeepScreenOn(enabled = captureState.isRecording || uiState.isTimerOnlyRunning)

    LaunchedEffect(uiState.completedSessionId) {
        val completedId = uiState.completedSessionId
        if (completedId != null) {
            viewModel.consumeCompletedSession()
            onSessionCompleted(completedId)
        }
    }

    var hasRecordPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasRecordPermission = granted
        if (granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val activeProject = uiState.project
    val activePreset = uiState.preset
    val recordEnabled = activePreset?.enableRecordWhilePractice ?: true

    BackHandler(enabled = captureState.isRecording) {
        showBackConfirm = true
    }

    if (showBackConfirm) {
        AlertDialog(
            onDismissRequest = { showBackConfirm = false },
            title = { Text(text = stringResource(R.string.session_back_confirm_title)) },
            text = { Text(text = stringResource(R.string.session_back_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showBackConfirm = false
                        viewModel.cancelRecording(onNavigateBack)
                    },
                ) {
                    Text(text = stringResource(R.string.studio_back_confirm_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackConfirm = false }) {
                    Text(text = stringResource(R.string.studio_back_confirm_keep))
                }
            },
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = WindowInsets(0),
            title = { Text(text = activeProject?.title ?: stringResource(R.string.practice_title)) },
            navigationIcon = {
                IconButton(
                    onClick = {
                        if (captureState.isRecording) {
                            showBackConfirm = true
                        } else {
                            onNavigateBack()
                        }
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.studio_back_desc),
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            uiState.statusNotice?.let { notice ->
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            if (activePreset?.enableTimer == true && activeProject != null) {
                item {
                    val elapsedMs = if (recordEnabled) captureState.elapsedMs else uiState.timerOnlyElapsedMs
                    val targetMs = activeProject.targetDurationSec.toLong() * 1_000L
                    val ratio = if (targetMs > 0L) elapsedMs.toFloat() / targetMs.toFloat() else 0f

                    val (containerColor, contentColor) = when {
                        ratio > 1.0f -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                        ratio >= 0.85f -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                    }

                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = containerColor,
                            contentColor = contentColor,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.session_timer_label),
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(
                                text = "${formatDurationMs(elapsedMs)} / ${formatDurationMs(targetMs)}",
                                style = MaterialTheme.typography.headlineMedium,
                            )
                        }
                    }
                }
            }

            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (recordEnabled) {
                            if (!hasRecordPermission) {
                                Text(
                                    text = stringResource(R.string.studio_permission_rationale),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        },
                                    ) {
                                        Text(text = stringResource(R.string.studio_permission_grant))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val intent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null),
                                            )
                                            context.startActivity(intent)
                                        },
                                    ) {
                                        Text(text = stringResource(R.string.studio_permission_settings))
                                    }
                                }
                            } else {
                                LinearProgressIndicator(
                                    progress = { if (captureState.isRecording) captureState.levelNormalized else 0f },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (!captureState.isRecording) {
                                        Button(
                                            enabled = !uiState.isSavingAnalysis && activeProject != null,
                                            onClick = {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    val notifGranted = ContextCompat.checkSelfPermission(
                                                        context,
                                                        Manifest.permission.POST_NOTIFICATIONS,
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (!notifGranted) {
                                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                    }
                                                }
                                                viewModel.startRecording()
                                            },
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_mic),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.studio_action_record),
                                                modifier = Modifier.padding(start = 6.dp),
                                            )
                                        }
                                    } else {
                                        OutlinedButton(onClick = viewModel::togglePauseResume) {
                                            Text(
                                                text = stringResource(
                                                    if (captureState.isPaused) {
                                                        R.string.studio_action_resume
                                                    } else {
                                                        R.string.studio_action_pause
                                                    },
                                                ),
                                            )
                                        }

                                        OutlinedButton(onClick = viewModel::markSection) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_bookmark),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.session_mark_section),
                                                modifier = Modifier.padding(start = 6.dp),
                                            )
                                        }

                                        Button(
                                            enabled = !uiState.isSavingAnalysis,
                                            onClick = { viewModel.stopAndAnalyze(shortRecordingNotice) },
                                        ) {
                                            Text(text = stringResource(R.string.session_finish_analyze))
                                        }
                                    }
                                }

                                if (uiState.pendingSectionMarkers.isNotEmpty()) {
                                    Text(
                                        text = "Bagian ditandai: ${uiState.pendingSectionMarkers.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = viewModel::toggleTimerOnly) {
                                    Text(
                                        text = if (uiState.isTimerOnlyRunning) {
                                            stringResource(R.string.studio_action_pause)
                                        } else {
                                            stringResource(R.string.studio_action_resume)
                                        },
                                    )
                                }
                                OutlinedButton(onClick = onNavigateBack) {
                                    Text(text = stringResource(R.string.session_finish_no_audio))
                                }
                            }
                        }

                        if (uiState.isSavingAnalysis) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            if (activePreset?.enableReference == true && activeProject != null) {
                val refType = runCatching { ReferenceType.valueOf(activeProject.referenceType) }
                    .getOrDefault(ReferenceType.NONE)
                val refFile: File? = activeProject.referenceFileName?.let {
                    runCatching { container.audioFileManager.resolveReferenceFile(it) }.getOrNull()
                }
                if (refType != ReferenceType.NONE && refFile != null && refFile.exists()) {
                    item {
                        ReferenceViewer(
                            referenceType = refType,
                            file = refFile,
                            displayName = activeProject.referenceDisplayName,
                        )
                    }
                }
            }

            if (activePreset?.enableText == true && activeProject != null && activeProject.scriptText.isNotBlank()) {
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.project_script_label),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = viewModel::decreaseFontSize) {
                                        Text(text = stringResource(R.string.session_text_smaller))
                                    }
                                    OutlinedButton(onClick = viewModel::increaseFontSize) {
                                        Text(text = stringResource(R.string.session_text_larger))
                                    }
                                }
                            }
                            Text(
                                text = activeProject.scriptText,
                                fontSize = uiState.scriptFontSizeSp.sp,
                                lineHeight = (uiState.scriptFontSizeSp + 8).sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
}
