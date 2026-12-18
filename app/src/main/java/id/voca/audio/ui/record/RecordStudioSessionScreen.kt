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

@OptIn(ExperimentalLayoutApi::class)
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
    val captureState by viewModel.recordingController.state.collectAsStateWithLifecycle()
    val modelStates by viewModel.modelsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val readyModels = remember(modelStates) {
        modelStates.filter { it.status == ModelDownloadStatus.READY }.map { it.spec.model }
    }
    val abState by viewModel.abPlayer.state.collectAsStateWithLifecycle()

    var showBackConfirmDialog by remember { mutableStateOf(false) }

    KeepScreenOn(enabled = captureState.isRecording)

    LaunchedEffect(readyModels) {
        viewModel.syncReadyModels(readyModels)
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

    BackHandler(enabled = captureState.isRecording) {
        showBackConfirmDialog = true
    }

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

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(
            title = uiState.activeSession?.displayTitle() ?: stringResource(R.string.studio_title),
            onBack = {
                if (captureState.isRecording) {
                    showBackConfirmDialog = true
                } else {
                    onNavigateBack()
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            if (!hasRecordPermission) {
                item {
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
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VocaButton(
                                    onClick = {
                                        recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                ) {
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
            }

            uiState.statusNotice?.let { notice ->
                item {
                    VocaPanel(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                        Text(
                            text = notice.asString(),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            // Bagian 1: rekam 48 kHz
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionLabel(text = stringResource(R.string.studio_step_record))

                    val displayedMs = when {
                        captureState.isRecording -> captureState.elapsedMs
                        uiState.activeSession != null -> uiState.activeSession!!.recordedAudioDurationMs
                        else -> 0L
                    }
                    NumericText(
                        text = formatDurationMs(displayedMs),
                        style = MaterialTheme.typography.displaySmall,
                    )

                    if (captureState.audioSourceLabel.isNotBlank()) {
                        Text(
                            text = captureState.audioSourceLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val levelDesc = stringResource(R.string.pb_level_desc)
                    LevelMeter(
                        level = if (captureState.isRecording) captureState.levelNormalized else 0f,
                        modifier = Modifier.semantics { contentDescription = levelDesc },
                    )

                    captureState.errorMessage?.let { err ->
                        Text(
                            text = err.asString(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!captureState.isRecording) {
                            RecordButton(
                                recording = false,
                                label = stringResource(R.string.studio_action_record),
                                enabled = hasRecordPermission && !uiState.isProcessing,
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
                            )
                        } else {
                            VocaOutlinedButton(onClick = viewModel::togglePauseResume) {
                                Icon(
                                    painter = painterResource(
                                        if (captureState.isPaused) R.drawable.ic_play else R.drawable.ic_pause,
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(
                                        if (captureState.isPaused) {
                                            R.string.studio_action_resume
                                        } else {
                                            R.string.studio_action_pause
                                        },
                                    ),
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
            }

            // Bagian 2: pilihan model Noise Reduction (hanya yang sudah diunduh)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(text = stringResource(R.string.studio_step_denoiser))

                    ModelChoiceRow(
                        selected = uiState.selectedModel == null,
                        label = stringResource(R.string.studio_denoiser_none),
                        onClick = { viewModel.selectModel(null) },
                    )
                    readyModels.forEach { model ->
                        ModelChoiceRow(
                            selected = uiState.selectedModel == model,
                            label = model.displayName,
                            onClick = { viewModel.selectModel(model) },
                        )
                    }

                    uiState.selectedModel?.let { activeModel ->
                        if (activeModel.backend == DenoiserBackend.SHERPA_DPDFNET) {
                            SliderLabel(
                                text = stringResource(
                                    R.string.studio_atten_limit_fmt,
                                    uiState.attenuationLimitDb.roundToInt(),
                                ),
                            )
                            Slider(
                                value = uiState.attenuationLimitDb,
                                onValueChange = viewModel::updateAttenuationLimit,
                                valueRange = 0f..40f,
                            )
                        }

                        SliderLabel(
                            text = stringResource(
                                R.string.studio_wet_mix_fmt,
                                (uiState.wetMix * 100f).roundToInt(),
                            ),
                        )
                        Slider(
                            value = uiState.wetMix,
                            onValueChange = viewModel::updateWetMix,
                            valueRange = 0f..1f,
                        )
                    }

                    VocaOutlinedButton(onClick = onOpenModelManager, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.studio_denoiser_manage_cta),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // Bagian 3: efek DSP dan tombol proses
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionLabel(text = stringResource(R.string.studio_step_dsp))

                    ToggleRow(
                        label = stringResource(R.string.studio_apply_dsp),
                        checked = uiState.applyDsp,
                        onCheckedChange = viewModel::setApplyDsp,
                    )
                    if (!uiState.applyDsp) {
                        Text(
                            text = stringResource(
                                if (uiState.selectedModel == null) R.string.studio_need_model_or_dsp else R.string.studio_apply_dsp_off_hint,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StudioPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = uiState.selectedPreset == preset,
                                onClick = { viewModel.selectPreset(preset) },
                                enabled = uiState.applyDsp,
                                label = { Text(preset.displayName) },
                            )
                        }
                    }

                    ToggleRow(
                        label = stringResource(R.string.studio_auto_expander),
                        checked = uiState.autoPostAiExpander,
                        onCheckedChange = viewModel::setAutoPostAiExpander,
                        enabled = uiState.applyDsp,
                    )

                    val modeRes = when {
                        uiState.selectedModel != null && uiState.applyDsp -> R.string.pb_mode_nr_dsp
                        uiState.applyDsp -> R.string.pb_mode_dsp
                        uiState.selectedModel != null -> R.string.pb_mode_nr
                        else -> null
                    }
                    if (modeRes != null) {
                        Column {
                            Text(
                                text = stringResource(R.string.pb_mode_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(modeRes),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }

                    val currentRaw = uiState.rawFile
                    VocaButton(
                        enabled = currentRaw != null &&
                            currentRaw.exists() &&
                            !captureState.isRecording &&
                            !uiState.isProcessing &&
                            (uiState.applyDsp || uiState.selectedModel != null),
                        onClick = viewModel::processStudioAudio,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(
                                if (uiState.isProcessing) R.string.studio_processing else R.string.studio_process_cta,
                            ),
                            textAlign = TextAlign.Center,
                        )
                    }

                    if (uiState.isProcessing) {
                        val progress = uiState.processingProgress
                        val fraction = progress?.fraction
                        VocaPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (progress != null) {
                                    val stage = stringResource(progress.stage.labelRes())
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            text = stage,
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        progress.percent?.let {
                                            NumericText(
                                                text = "$it%",
                                                style = MaterialTheme.typography.titleLarge,
                                            )
                                        }
                                    }
                                }
                                if (fraction != null) {
                                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                                Text(
                                    text = stringResource(R.string.studio_processing_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                VocaOutlinedButton(
                                    onClick = viewModel::cancelProcessing,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = stringResource(R.string.studio_processing_cancel),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }

                    uiState.processingReport?.let { report ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = report.aiStatusMessage.asString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(
                                R.string.studio_report_fmt,
                                formatDb(report.rawNoiseFloorDb, "%.1f"),
                                formatDb(report.postAiNoiseFloorDb, "%.1f"),
                                formatDb(report.outputLufs, "%.1f"),
                                formatDb(report.peakAfterLimitDb, "%.2f"),
                                report.totalMs,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!report.dspApplied) {
                            Text(
                                text = stringResource(R.string.studio_dsp_skipped),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Bagian 4: A/B player dan export
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionLabel(text = stringResource(R.string.studio_step_ab_export))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = abState.activeSource == AbSource.ORIGINAL,
                            enabled = abState.isLoaded,
                            onClick = { viewModel.abPlayer.selectSource(AbSource.ORIGINAL) },
                            label = { Text(stringResource(R.string.studio_ab_original)) },
                        )
                        FilterChip(
                            selected = abState.activeSource == AbSource.STUDIO,
                            enabled = abState.isLoaded,
                            onClick = { viewModel.abPlayer.selectSource(AbSource.STUDIO) },
                            label = { Text(stringResource(R.string.studio_ab_studio)) },
                        )
                    }

                    val seekDesc = stringResource(R.string.pb_seek_desc)
                    Slider(
                        value = abState.positionMs.toFloat(),
                        enabled = abState.isLoaded && abState.durationMs > 0L,
                        onValueChange = { viewModel.abPlayer.seekToMs(it.toLong()) },
                        valueRange = 0f..(abState.durationMs.coerceAtLeast(1L)).toFloat(),
                        modifier = Modifier.semantics { contentDescription = seekDesc },
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        NumericText(
                            text = formatDurationMs(abState.positionMs),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        NumericText(
                            text = formatDurationMs(abState.durationMs),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VocaButton(
                            enabled = abState.isLoaded,
                            onClick = {
                                if (abState.isPlaying) {
                                    viewModel.abPlayer.pause()
                                } else {
                                    viewModel.abPlayer.play()
                                }
                            },
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (abState.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                                ),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(if (abState.isPlaying) R.string.studio_ab_pause else R.string.studio_ab_play),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                        VocaOutlinedButton(
                            enabled = abState.isLoaded,
                            onClick = { viewModel.abPlayer.stop() },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_stop),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.studio_ab_stop),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    val canExport = (uiState.studioFile?.exists() == true) || (uiState.rawFile?.exists() == true)
                    val baseName = (uiState.activeSession?.displayTitle() ?: "voca_studio")
                        .lowercase(Locale.US)
                        .replace(Regex("[^a-z0-9]+"), "_")
                        .trim('_')
                        .ifBlank { "voca_studio" }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VocaOutlinedButton(
                            enabled = canExport && !uiState.isProcessing,
                            onClick = { exportWavLauncher.launch("$baseName.wav") },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_export),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.studio_export_wav),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                        VocaButton(
                            enabled = canExport && !uiState.isProcessing,
                            onClick = { exportM4aLauncher.launch("$baseName.m4a") },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_export),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.studio_export_m4a),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelChoiceRow(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.38f)
            },
        )
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun SliderLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun formatDb(value: Double, pattern: String): String {
    if (!value.isFinite()) return "-∞"
    return String.format(Locale.getDefault(), pattern, value)
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
