package id.voca.audio.ui.project

import android.net.Uri
import id.voca.audio.core.audio.export.ExportFormat
import id.voca.audio.core.audio.export.ExportState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.playback.PlaybackState
import id.voca.audio.core.audio.playback.registerNoisyReceiver
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.KeepScreenOn
import id.voca.audio.ui.common.durationText
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.SectionLabel
import id.voca.audio.ui.components.VocaTopBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectScreen(
    projectId: Long,
    viewModel: ProjectViewModel,
    export: ExportState,
    onExport: (ExportFormat, Uri) -> Unit,
    onCancelExport: () -> Unit,
    onExportSeen: () -> Unit,
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback = viewModel.playback.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Berhenti saat headphone dicabut (supaya tidak berbunyi di speaker) dan saat layar tidak lagi terlihat.
    DisposableEffect(viewModel) {
        val unregister = registerNoisyReceiver(context.applicationContext, viewModel::pause)
        onDispose { unregister() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.pause() }
    LaunchedEffect(state.missing) { if (state.missing) onBack() }
    KeepScreenOn(enabled = state.busy != null)

    val idle = state.ready && state.busy == null

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = state.title, onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            WaveformSeekBar(levels = state.waveform, playback = playback, onSeek = viewModel::seek)
            Transport(playback = playback, ready = state.ready, onToggle = viewModel::togglePlay)

            FlowRow(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                val original = playback.value.original
                FilterChip(
                    selected = !original,
                    onClick = { viewModel.setOriginal(false) },
                    enabled = state.ready,
                    label = { Text(stringResource(R.string.project_with_effects)) },
                )
                FilterChip(
                    selected = original,
                    onClick = { viewModel.setOriginal(true) },
                    enabled = state.ready,
                    label = { Text(stringResource(R.string.project_without_effects)) },
                )
            }

            state.busy?.let { BusyRow(it, onCancel = if (state.ready) viewModel::cancelWork else null) }
            state.error?.let { message ->
                Row(
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = message.asString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::dismissError) { Text(stringResource(R.string.library_dismiss)) }
                }
            }

            SectionLabel(stringResource(R.string.project_presets))
            FlowRow(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EffectPresets.all.forEach { preset ->
                    FilterChip(
                        selected = preset.id == state.presetId,
                        onClick = { viewModel.selectPreset(preset.id) },
                        enabled = idle,
                        label = { Text(stringResource(preset.nameRes)) },
                    )
                }
            }

            val cleaning = state.busy is ProjectBusy.Cleaning
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = state.nrEnabled || cleaning,
                        enabled = idle,
                        role = Role.Switch,
                        onValueChange = viewModel::setNoiseReduction,
                    )
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.project_noise_reduction), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = stringResource(R.string.project_noise_reduction_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = state.nrEnabled || cleaning, onCheckedChange = null, enabled = idle)
            }

            ExportSection(
                projectId = projectId,
                fileName = state.title,
                export = export,
                enabled = idle,
                onExport = onExport,
                onCancel = onCancelExport,
                onSeen = onExportSeen,
            )
        }
    }

    if (state.modelMissing) {
        AlertDialog(
            onDismissRequest = viewModel::dismissModelMissing,
            title = { Text(stringResource(R.string.project_model_missing_title)) },
            text = { Text(stringResource(R.string.project_model_missing_body)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissModelMissing()
                    onOpenModels()
                }) { Text(stringResource(R.string.project_open_models)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissModelMissing) { Text(stringResource(R.string.library_cancel)) }
            },
        )
    }
}

@Composable
private fun Transport(playback: State<PlaybackState>, ready: Boolean, onToggle: () -> Unit) {
    val playing = playback.value.playing
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NumericText(text = durationText(playback.value.positionMs), modifier = Modifier.weight(1f))
        FilledIconButton(onClick = onToggle, enabled = ready, modifier = Modifier.size(64.dp)) {
            Icon(
                painter = painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = stringResource(if (playing) R.string.project_pause else R.string.project_play),
                modifier = Modifier.size(32.dp),
            )
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
            NumericText(
                text = durationText(playback.value.durationMs),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** [onCancel] `null` saat layar masih dibuka; di situ tombol kembali yang membatalkan. */
@Composable
private fun BusyRow(busy: ProjectBusy, onCancel: (() -> Unit)?) {
    val label = stringResource(
        when (busy) {
            is ProjectBusy.Preparing -> R.string.project_preparing
            ProjectBusy.Analyzing -> R.string.project_analyzing
            is ProjectBusy.Cleaning -> R.string.project_cleaning
        },
    )
    val progress = when (busy) {
        is ProjectBusy.Preparing -> busy.progress
        is ProjectBusy.Cleaning -> busy.progress
        ProjectBusy.Analyzing -> null
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            val bar = Modifier.fillMaxWidth().padding(top = 8.dp)
            if (progress == null) LinearProgressIndicator(bar) else LinearProgressIndicator({ progress }, bar)
        }
        if (onCancel != null) {
            TextButton(onClick = onCancel, modifier = Modifier.padding(start = 8.dp)) {
                Text(stringResource(R.string.library_cancel))
            }
        }
    }
}
