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
    val modelStates by viewModel.modelsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val readyModels = remember(modelStates) {
        modelStates.filter { it.status == ModelDownloadStatus.READY }.map { it.spec.model }
    }

    var step by rememberSaveable { mutableStateOf(RecordStep.RECORD) }
    var routed by rememberSaveable { mutableStateOf(false) }
    var showBackConfirmDialog by remember { mutableStateOf(false) }

    KeepScreenOn(enabled = isRecording)

    LaunchedEffect(readyModels) {
        viewModel.syncReadyModels(readyModels)
    }

    // Rekaman yang dibuka dari Riwayat dan sudah punya hasil Studio langsung membuka Hasil.
    LaunchedEffect(uiState.loaded) {
        if (uiState.loaded && !routed) {
            routed = true
            if (sessionId > 0L && uiState.studioFile != null) step = RecordStep.RESULT
        }
    }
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
                        readyModels = readyModels,
                        onOpenModelManager = onOpenModelManager,
                    )
                    RecordStep.RESULT -> ResultStage(
                        viewModel = viewModel,
                        uiState = uiState,
                        canExport = canExport,
                        baseName = baseName,
                        exportWavLauncher = exportWavLauncher,
                        exportM4aLauncher = exportM4aLauncher,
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

/** Langkah Perbaiki suara. Isinya masih kontrol lama dan didesain ulang di issue berikutnya. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnhanceStage(
    viewModel: RecordStudioSessionViewModel,
    uiState: RecordStudioUiState,
    isRecording: Boolean,
    readyModels: List<id.voca.audio.core.audio.DenoiserModel>,
    onOpenModelManager: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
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
                            !isRecording &&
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
    }
}

/** Langkah Hasil: A/B dan ekspor. Isinya masih kontrol lama dan didesain ulang di issue berikutnya. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultStage(
    viewModel: RecordStudioSessionViewModel,
    uiState: RecordStudioUiState,
    canExport: Boolean,
    baseName: String,
    exportWavLauncher: ManagedActivityResultLauncher<String, Uri?>,
    exportM4aLauncher: ManagedActivityResultLauncher<String, Uri?>,
) {
    val abState by viewModel.abPlayer.state.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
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

private fun formatDurationMs(ms: Long): String = formatClock(ms)
