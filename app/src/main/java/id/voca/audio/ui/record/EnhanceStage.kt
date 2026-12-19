package id.voca.audio.ui.record

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.audio.DenoiserBackend
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.labelRes
import id.voca.audio.core.audio.model.AiModelCatalog
import id.voca.audio.core.audio.model.NetworkState
import id.voca.audio.ui.models.NoConnectionDialog
import id.voca.audio.ui.models.formatBytes
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.dsp.StudioPreset
import kotlin.math.roundToInt

/** Batas atas redaman untuk model DPDFNet. Slider menampilkannya sebagai persen dari nilai ini. */
private const val MaxAttenuationDb = 40f

/**
 * Langkah Perbaiki suara. Bawaannya "Bersihkan otomatis" dan cukup satu ketukan. Pilihan model,
 * kekuatan, dan gaya ada di Opsi lanjutan yang terlipat. Model yang belum diunduh diunduh di sini
 * lalu pemrosesan jalan sendiri.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EnhanceStage(
    viewModel: RecordStudioSessionViewModel,
    uiState: RecordStudioUiState,
    isRecording: Boolean,
    onOpenModelManager: () -> Unit,
) {
    val context = LocalContext.current
    var advanced by rememberSaveable { mutableStateOf(false) }
    var confirmMetered by remember { mutableStateOf<DenoiserModel?>(null) }
    var showOffline by remember { mutableStateOf(false) }
    val plan = uiState.plan
    val missing = plan.model?.takeIf { !uiState.isReady(it) }
    val busy = uiState.isProcessing || uiState.awaitingModel != null

    if (showOffline) NoConnectionDialog(onDismiss = { showOffline = false })

    confirmMetered?.let { model ->
        AlertDialog(
            onDismissRequest = { confirmMetered = null },
            title = { Text(stringResource(R.string.models_metered_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.models_metered_body_fmt,
                        formatBytes(AiModelCatalog.specFor(model).expectedSizeBytes),
                    ),
                )
            },
            confirmButton = {
                VocaButton(onClick = {
                    confirmMetered = null
                    viewModel.processStudioAudio()
                }) { Text(stringResource(R.string.enhance_cta_download)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmMetered = null }) { Text(stringResource(R.string.models_dialog_cancel)) }
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.enhance_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )

            ModeOption(
                selected = uiState.mode == EnhanceMode.AUTO,
                title = stringResource(R.string.enhance_mode_auto_title),
                description = stringResource(R.string.enhance_mode_auto_desc),
                enabled = !busy,
                onClick = { viewModel.setMode(EnhanceMode.AUTO) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ModeOption(
                selected = uiState.mode == EnhanceMode.POLISH_ONLY,
                title = stringResource(R.string.enhance_mode_polish_title),
                description = stringResource(R.string.enhance_mode_polish_desc),
                enabled = !busy,
                onClick = { viewModel.setMode(EnhanceMode.POLISH_ONLY) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ModeOption(
                selected = uiState.mode == EnhanceMode.NR_ONLY,
                title = stringResource(R.string.enhance_mode_nr_title),
                description = stringResource(R.string.enhance_mode_nr_desc),
                enabled = !busy,
                onClick = { viewModel.setMode(EnhanceMode.NR_ONLY) },
            )

            plan.model?.let { model ->
                ModelStatusLine(uiState = uiState, model = model)
            }

            TextButton(onClick = { advanced = !advanced }, modifier = Modifier.padding(top = 4.dp)) {
                Text(stringResource(if (advanced) R.string.enhance_advanced_hide else R.string.enhance_advanced_show))
            }
            AnimatedVisibility(visible = advanced) {
                AdvancedOptions(
                    viewModel = viewModel,
                    uiState = uiState,
                    enabled = !busy,
                    onOpenModelManager = onOpenModelManager,
                )
            }
        }

        // Bagian bawah: tombol proses, atau progres saat berjalan.
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                uiState.isProcessing -> ProcessingPanel(viewModel = viewModel, uiState = uiState)
                uiState.awaitingModel != null -> {
                    LinearProgressIndicator(
                        progress = { uiState.models.firstOrNull { it.spec.model == uiState.awaitingModel }?.downloadProgress ?: 0f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    VocaOutlinedButton(onClick = viewModel::cancelModelDownload, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.enhance_cancel_download), textAlign = TextAlign.Center)
                    }
                }
                else -> {
                    if (uiState.downloadFailed && missing != null) {
                        // Unduhan gagal: tawarkan jalan keluar tanpa model.
                        VocaOutlinedButton(
                            onClick = { viewModel.setMode(EnhanceMode.POLISH_ONLY) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.enhance_mode_polish_title), textAlign = TextAlign.Center) }
                    }
                    VocaButton(
                        enabled = !isRecording && uiState.rawFile?.exists() == true,
                        onClick = {
                            val needs = viewModel.modelToDownload()
                            val network = if (needs != null) viewModel.networkState() else NetworkState.UNMETERED
                            when {
                                network == NetworkState.OFFLINE -> showOffline = true
                                network == NetworkState.METERED -> confirmMetered = needs
                                else -> viewModel.processStudioAudio()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(if (missing != null) R.string.enhance_cta_download else R.string.enhance_cta),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeOption(
    selected: Boolean,
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .selectable(selected = selected, enabled = enabled, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Satu baris status model: siap, belum diunduh (dengan ukuran), atau sedang diunduh. */
@Composable
private fun ModelStatusLine(uiState: RecordStudioUiState, model: DenoiserModel) {
    val context = LocalContext.current
    val state = uiState.models.firstOrNull { it.spec.model == model }
    val text = when {
        state?.downloadProgress != null -> stringResource(
            R.string.enhance_model_downloading_fmt,
            model.displayName,
            (state.downloadProgress * 100).roundToInt(),
        )
        uiState.isReady(model) -> stringResource(R.string.enhance_model_ready_fmt, model.displayName)
        else -> stringResource(
            R.string.enhance_model_missing_fmt,
            model.displayName,
            formatBytes(AiModelCatalog.specFor(model).expectedSizeBytes),
        )
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedOptions(
    viewModel: RecordStudioSessionViewModel,
    uiState: RecordStudioUiState,
    enabled: Boolean,
    onOpenModelManager: () -> Unit,
) {
    val plan = uiState.plan
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        if (uiState.mode != EnhanceMode.POLISH_ONLY) {
            Text(
                text = stringResource(R.string.enhance_model_section),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp),
            )
            val effective = uiState.modelOverride ?: uiState.defaultModel
            DenoiserModel.entries.forEach { model ->
                val ready = uiState.isReady(model)
                val parts = buildList {
                    add(stringResource(model.levelLabelRes))
                    if (model == uiState.defaultModel) add(stringResource(R.string.enhance_model_default_suffix))
                    if (!ready) add(stringResource(R.string.enhance_model_not_downloaded))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(
                            selected = effective == model,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = {
                                viewModel.selectModelOverride(if (model == uiState.defaultModel) null else model)
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RadioButton(selected = effective == model, onClick = null, enabled = enabled)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = model.displayName, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = parts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (plan.model?.backend == DenoiserBackend.SHERPA_DPDFNET) {
                val percent = (uiState.attenuationLimitDb / MaxAttenuationDb * 100f).roundToInt().coerceIn(0, 100)
                SliderLabel(stringResource(R.string.enhance_strength_fmt, percent))
                Slider(
                    value = uiState.attenuationLimitDb / MaxAttenuationDb,
                    onValueChange = { viewModel.updateAttenuationLimit(it * MaxAttenuationDb) },
                    enabled = enabled,
                )
            }
            SliderLabel(stringResource(R.string.enhance_mix_fmt, (uiState.wetMix * 100f).roundToInt()))
            Slider(
                value = uiState.wetMix,
                onValueChange = viewModel::updateWetMix,
                valueRange = 0f..1f,
                enabled = enabled,
            )
        }

        if (plan.applyDsp) {
            Text(
                text = stringResource(R.string.enhance_style_section),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StudioPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = uiState.selectedPreset == preset,
                        onClick = { viewModel.selectPreset(preset) },
                        enabled = enabled,
                        label = { Text(preset.displayName) },
                    )
                }
            }
            if (uiState.mode == EnhanceMode.AUTO) {
                ToggleRow(
                    label = stringResource(R.string.enhance_gap_cleanup),
                    checked = uiState.autoPostAiExpander,
                    onCheckedChange = viewModel::setAutoPostAiExpander,
                    enabled = enabled,
                )
            }
        }

        TextButton(onClick = onOpenModelManager) { Text(stringResource(R.string.enhance_manage_models)) }
    }
}

/** Progres pemrosesan dengan tahap, persen, petunjuk boleh pindah aplikasi, dan tombol batal. */
@Composable
private fun ProcessingPanel(viewModel: RecordStudioSessionViewModel, uiState: RecordStudioUiState) {
    val progress = uiState.processingProgress
    val context = LocalContext.current
    val notificationsOn = remember { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    VocaPanel(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (progress != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(progress.stage.labelRes()),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    progress.percent?.let {
                        NumericText(text = "$it%", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
            val fraction = progress?.fraction
            if (fraction != null) {
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Text(
                text = stringResource(if (notificationsOn) R.string.studio_processing_hint else R.string.studio_processing_hint_no_notif),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VocaOutlinedButton(onClick = viewModel::cancelProcessing, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.studio_processing_cancel), textAlign = TextAlign.Center)
            }
        }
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
