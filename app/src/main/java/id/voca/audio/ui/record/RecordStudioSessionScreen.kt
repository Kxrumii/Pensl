package id.voca.audio.ui.record

import id.voca.audio.ui.common.displayTitle
import id.voca.audio.core.text.asString
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.State
import androidx.compose.runtime.saveable.rememberSaveable
import id.voca.audio.core.audio.CaptureState
import id.voca.audio.ui.components.RecordHeroButton
import id.voca.audio.ui.theme.VocaMotion
import id.voca.audio.ui.theme.VocaTokens
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.voca.audio.R
import id.voca.audio.core.audio.AbSource
import id.voca.audio.core.audio.DenoiserBackend
import id.voca.audio.core.audio.labelRes
import id.voca.audio.core.data.local.ModelDownloadStatus
import id.voca.audio.di.AppContainer
import id.voca.audio.ui.common.KeepScreenOn
import id.voca.audio.ui.components.LevelMeter
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.RecordButton
import id.voca.audio.ui.components.SectionLabel
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.components.VocaTopBar
import id.voca.dsp.StudioPreset
import java.util.Locale
import kotlin.math.roundToInt

private enum class RecordStep { RECORD, ENHANCE, RESULT }

/**
 * Satu layar untuk seluruh alur rekaman, dengan tiga langkah di dalamnya: rekam (siap, merekam,
 * selesai), perbaiki suara, dan hasil. Langkah berpindah di tempat tanpa mengganti rute, dan
 * pemutar serta ekspor tersedia sejak rekaman selesai.
 */
@Composable
fun RecordStudioSessionScreen(
    sessionId: Long,
    container: AppContainer,
    onNavigateBack: () -> Unit,
    onOpenModelManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel: RecordStudioSessionViewModel = viewModel(
        key = "record_studio_$sessionId",
        factory = RecordStudioSessionViewModel.factory(sessionId, container),
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Hanya status merekam yang dibaca di sini. Waktu dan level dibaca oleh panel yang menampilkannya,
    // supaya seluruh layar tidak dikomposisi ulang tiap pembaruan level.
    val isRecording by remember(viewModel) {
        viewModel.recordingController.state.map { it.isRecording }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    var step by rememberSaveable { mutableStateOf(RecordStep.RECORD) }
    var routed by rememberSaveable { mutableStateOf(false) }
    var showBackConfirmDialog by remember { mutableStateOf(false) }

    KeepScreenOn(enabled = isRecording)

    // Rekaman yang dibuka dari Riwayat dan sudah punya hasil Studio langsung membuka Hasil.
    LaunchedEffect(uiState.loaded) {
        if (uiState.loaded && !routed) {
            routed = true
            if (sessionId > 0L && uiState.studioFile != null) step = RecordStep.RESULT
        }
    }
    // Pesan status milik satu langkah, jadi dihapus saat pindah langkah.
    LaunchedEffect(step) { viewModel.clearNotice() }
    // Setelah pemrosesan selesai, tampilkan hasilnya.
    LaunchedEffect(uiState.processingReport) {
        if (uiState.processingReport != null && step == RecordStep.ENHANCE) step = RecordStep.RESULT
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

    fun startRecordingWithNotificationPermission() {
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
    }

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

    val exportWavLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav"),
    ) { uri ->
        if (uri != null) viewModel.exportWav(uri)
    }

    val exportM4aLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/mp4"),
    ) { uri ->
        if (uri != null) viewModel.exportM4a(uri)
    }

    // Back: saat merekam minta konfirmasi, di langkah dalam kembali satu langkah.
    BackHandler(enabled = isRecording) { showBackConfirmDialog = true }
    BackHandler(enabled = !isRecording && step == RecordStep.RESULT) { step = RecordStep.ENHANCE }
    BackHandler(enabled = !isRecording && step == RecordStep.ENHANCE) { step = RecordStep.RECORD }

    if (showBackConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showBackConfirmDialog = false },
            title = { Text(text = stringResource(R.string.studio_back_confirm_title)) },
            text = { Text(text = stringResource(R.string.studio_back_confirm_body)) },
            confirmButton = {
                VocaButton(
                    onClick = {
                        showBackConfirmDialog = false
                        viewModel.cancelRecording(onNavigateBack)
                    },
                ) {
                    Text(text = stringResource(R.string.studio_back_confirm_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackConfirmDialog = false }) {
                    Text(text = stringResource(R.string.studio_back_confirm_keep))
                }
            },
        )
    }

    val baseName = (uiState.activeSession?.displayTitle() ?: "voca_studio")
        .lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .ifBlank { "voca_studio" }
    val canExport = (uiState.studioFile?.exists() == true) || (uiState.rawFile?.exists() == true)

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(
            title = when (step) {
                RecordStep.RECORD -> uiState.activeSession?.displayTitle() ?: stringResource(R.string.studio_title)
                RecordStep.ENHANCE -> stringResource(R.string.record_stage_enhance_title)
                RecordStep.RESULT -> stringResource(R.string.record_stage_result_title)
            },
            onBack = {
                when {
                    isRecording -> showBackConfirmDialog = true
                    step == RecordStep.RESULT -> step = RecordStep.ENHANCE
                    step == RecordStep.ENHANCE -> step = RecordStep.RECORD
                    else -> onNavigateBack()
                }
            },
        )

        uiState.statusNotice?.let { notice ->
            VocaPanel(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                contentPadding = PaddingValues(12.dp),
            ) {
                Text(text = notice.asString(), style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (uiState.loaded) {
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    (fadeIn(VocaMotion.enter(VocaMotion.Medium)) + scaleIn(VocaMotion.enter(VocaMotion.Medium), initialScale = 0.97f))
                        .togetherWith(fadeOut(VocaMotion.exit()))
                },
                label = "recordStep",
            ) { current ->
                when (current) {
                    RecordStep.RECORD -> RecordStage(
                        viewModel = viewModel,
                        uiState = uiState,
                        isRecording = isRecording,
                        hasRecordPermission = hasRecordPermission,
                        onRequestPermission = { recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onStartRecording = ::startRecordingWithNotificationPermission,
                        onEnhance = { step = RecordStep.ENHANCE },
                        canExport = canExport,
                        onSaveM4a = { exportM4aLauncher.launch("$baseName.m4a") },
                        onSaveWav = { exportWavLauncher.launch("$baseName.wav") },
                    )
                    RecordStep.ENHANCE -> EnhanceStage(
                        viewModel = viewModel,
                        uiState = uiState,
                        isRecording = isRecording,
                        onOpenModelManager = onOpenModelManager,
                    )
                    RecordStep.RESULT -> ResultStage(
                        viewModel = viewModel,
                        uiState = uiState,
                        canExport = canExport && !uiState.isProcessing,
                        onSaveM4a = { exportM4aLauncher.launch("$baseName.m4a") },
                        onSaveWav = { exportWavLauncher.launch("$baseName.wav") },
                        onEnhanceAgain = { step = RecordStep.ENHANCE },
                    )
                }
            }
        }
    }
}

/** Langkah rekam: siap merekam, sedang merekam, atau rekaman selesai dengan pemutar dan ekspor. */
@Composable
private fun RecordStage(
    viewModel: RecordStudioSessionViewModel,
    uiState: RecordStudioUiState,
    isRecording: Boolean,
    hasRecordPermission: Boolean,
    onRequestPermission: () -> Unit,
    onStartRecording: () -> Unit,
    onEnhance: () -> Unit,
    canExport: Boolean,
    onSaveM4a: () -> Unit,
    onSaveWav: () -> Unit,
) {
    val context = LocalContext.current
    val phase = when {
        isRecording -> 1
        uiState.rawFile != null -> 2
        else -> 0
    }
    AnimatedContent(
        targetState = phase,
        transitionSpec = {
            (fadeIn(VocaMotion.enter(VocaMotion.Medium)) + scaleIn(VocaMotion.enter(VocaMotion.Medium), initialScale = 0.96f))
                .togetherWith(fadeOut(VocaMotion.exit()))
        },
        label = "recordPhase",
    ) { current ->
        when (current) {
            1 -> RecordingPhase(viewModel = viewModel)
            2 -> DonePhase(
                viewModel = viewModel,
                uiState = uiState,
                hasRecordPermission = hasRecordPermission,
                onRequestPermission = onRequestPermission,
                onStartRecording = onStartRecording,
                onEnhance = onEnhance,
                canExport = canExport && !uiState.isProcessing,
                onSaveM4a = onSaveM4a,
                onSaveWav = onSaveWav,
            )
            else -> Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (!hasRecordPermission) PermissionPanel(onRequestPermission = onRequestPermission, context = context)
                Spacer(Modifier.height(24.dp))
                NumericText(text = formatClock(0L), style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(16.dp))
                RecordHeroButton(
                    label = stringResource(R.string.studio_action_record),
                    onClick = if (hasRecordPermission) onStartRecording else onRequestPermission,
                    size = 168.dp,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.record_idle_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.record_idle_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun PermissionPanel(onRequestPermission: () -> Unit, context: android.content.Context) {
    VocaPanel(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.studio_permission_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.studio_permission_rationale),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VocaButton(onClick = onRequestPermission) {
                    Text(text = stringResource(R.string.studio_permission_grant))
                }
                VocaOutlinedButton(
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
        }
    }
}

/** Sedang merekam: waktu, level, jeda atau lanjut, dan berhenti. Hanya panel ini yang membaca waktu dan level. */
@Composable
private fun RecordingPhase(viewModel: RecordStudioSessionViewModel) {
    val capture by viewModel.recordingController.state.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.record_recording_title),
            style = MaterialTheme.typography.labelLarge,
            color = VocaTokens.extras.recordText,
        )
        NumericText(text = formatClock(capture.elapsedMs), style = MaterialTheme.typography.displayMedium)
        if (capture.audioSourceLabel.isNotBlank()) {
            Text(
                text = capture.audioSourceLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
        val levelDesc = stringResource(R.string.pb_level_desc)
        LevelMeter(
            level = capture.levelNormalized,
            modifier = Modifier.semantics { contentDescription = levelDesc },
        )
        capture.errorMessage?.let { err ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = err.asString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(32.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VocaOutlinedButton(onClick = viewModel::togglePauseResume) {
                Icon(
                    painter = painterResource(if (capture.isPaused) R.drawable.ic_play else R.drawable.ic_pause),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(if (capture.isPaused) R.string.studio_action_resume else R.string.studio_action_pause),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            RecordButton(
                recording = true,
                label = stringResource(R.string.studio_action_stop_save),
                onClick = { viewModel.stopAndSaveRecording() },
            )
        }
    }
}

/** Rekaman selesai: pemutar, lalu Perbaiki suara sebagai aksi utama, simpan langsung, dan rekam ulang. */
@Composable
private fun DonePhase(
    viewModel: RecordStudioSessionViewModel,
    uiState: RecordStudioUiState,
    hasRecordPermission: Boolean,
    onRequestPermission: () -> Unit,
    onStartRecording: () -> Unit,
    onEnhance: () -> Unit,
    canExport: Boolean,
    onSaveM4a: () -> Unit,
    onSaveWav: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = stringResource(R.string.record_done_title), style = MaterialTheme.typography.titleLarge)
            NumericText(
                text = formatClock(uiState.activeSession?.recordedAudioDurationMs ?: 0L),
                style = MaterialTheme.typography.displaySmall,
            )
        }
        RecordPlayer(player = viewModel.abPlayer, waveformPeaksCsv = uiState.activeSession?.waveformPeaksCsv)

        VocaButton(onClick = onEnhance, enabled = !uiState.isProcessing, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(R.string.record_enhance_cta), textAlign = TextAlign.Center)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            VocaOutlinedButton(onClick = onSaveM4a, enabled = canExport, modifier = Modifier.weight(1f)) {
                Icon(painter = painterResource(R.drawable.ic_export), contentDescription = null, modifier = Modifier.size(18.dp))
                Text(text = stringResource(R.string.record_save_m4a), modifier = Modifier.padding(start = 6.dp), textAlign = TextAlign.Center)
            }
            VocaOutlinedButton(onClick = onSaveWav, enabled = canExport, modifier = Modifier.weight(1f)) {
                Icon(painter = painterResource(R.drawable.ic_export), contentDescription = null, modifier = Modifier.size(18.dp))
                Text(text = stringResource(R.string.record_save_wav), modifier = Modifier.padding(start = 6.dp), textAlign = TextAlign.Center)
            }
        }
        TextButton(
            onClick = if (hasRecordPermission) onStartRecording else onRequestPermission,
            enabled = !uiState.isProcessing,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Text(text = stringResource(R.string.record_again))
        }
    }
}
