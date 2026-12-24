package id.voca.audio.ui.project

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import id.voca.audio.ui.project.editor.EditorWorkspace
import id.voca.audio.core.audio.export.ExportJob
import id.voca.audio.core.audio.export.ExportState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.ui.export.ExportViewModel
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.KeepScreenOn
import id.voca.audio.ui.common.durationText
import id.voca.audio.ui.components.NumericText

@Composable
fun ProjectScreen(
    projectId: Long,
    viewModel: ProjectViewModel,
    export: ExportState,
    exportForm: ExportViewModel,
    onExport: (ExportJob) -> Unit,
    onCancelExport: () -> Unit,
    onExportSeen: () -> Unit,
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback = viewModel.playback.collectAsStateWithLifecycle()
    val formState by exportForm.state.collectAsStateWithLifecycle()

    val activity = androidx.activity.compose.LocalActivity.current
    DisposableEffect(viewModel, activity) {
        onDispose { if (activity?.isChangingConfigurations != true) viewModel.onStop() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.checkpoint() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) viewModel.onStop()
    }
    LaunchedEffect(state.missing) { if (state.missing) onBack() }
    KeepScreenOn(enabled = state.busy != null)

    val idle = state.ready && state.busy == null
    val doc = state.document
    var stereoWarning by rememberSaveable { mutableStateOf(false) }
    val snapshot = remember(doc) { doc?.takeIf { it.complete }?.encode() }
    val presetName = stringResource(if (doc?.edited == true) R.string.editor_custom else EffectPresets.byId(state.presetId).nameRes)
    val running = export as? ExportState.Running
    val exportEnabled = idle && snapshot != null && !state.preview && !state.unresolved && running == null && formState.ready
    val openExport = rememberExportController(projectId, state.title, snapshot, presetName, exportForm, onExport)
    val isSimple = doc?.simpleMode == true
    val tailStart = state.waveformData?.tailStartFraction ?: 1f

    BoxWithConstraints(modifier.fillMaxSize()) {
        val horizontal = maxWidth > maxHeight
        val short = maxHeight < 480.dp
        val waveHeight = if (maxHeight > 740.dp) 68.dp else 48.dp
        val wide = maxWidth >= 640.dp
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.studio_back_desc))
                }
                Text(
                    state.title,
                    Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = viewModel::undo, enabled = idle && state.canUndo && !state.preview) {
                    Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.editor_undo))
                }
                IconButton(onClick = viewModel::redo, enabled = idle && state.canRedo && !state.preview) {
                    Icon(painterResource(R.drawable.ic_redo), stringResource(R.string.editor_redo))
                }
                if (doc != null) {
                    IconButton(
                        onClick = { viewModel.setSimpleMode(!isSimple) },
                        enabled = idle && !state.unresolved,
                    ) {
                        Icon(
                            painterResource(if (isSimple) R.drawable.ic_canvas else R.drawable.ic_simple_mode),
                            stringResource(if (isSimple) R.string.mode_switch_to_canvas else R.string.mode_switch_to_simple),
                        )
                    }
                }
                IconButton(onClick = openExport, enabled = exportEnabled) {
                    Icon(painterResource(R.drawable.ic_export), stringResource(R.string.export_action))
                }
            }

            state.busy?.let { BusyRow(it, onCancel = if (state.ready) viewModel::cancelWork else null) }
            if (state.unsaved && !state.preview) TextButton(onClick = viewModel::retrySave) {
                Text(stringResource(R.string.editor_failure), color = MaterialTheme.colorScheme.error)
            }
            state.error?.let { message ->
                Row(Modifier.fillMaxWidth().padding(start = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(message.asString(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = viewModel::dismissError) { Text(stringResource(R.string.library_dismiss)) }
                }
            }
            ExportProgressBanner(projectId, export, onCancelExport, onExportSeen)

            when {
                doc == null -> Spacer(Modifier.weight(1f))
                isSimple -> SimpleProjectWorkspace(
                    doc = doc,
                    state = state,
                    playback = playback,
                    idle = idle,
                    exportEnabled = exportEnabled,
                    onSeek = viewModel::seek,
                    onTogglePlay = viewModel::togglePlay,
                    onToggleLoop = viewModel::setLooping,
                    onCompareOriginal = { viewModel.setOriginal(true) },
                    onCompareClean = { viewModel.compare(true, true) },
                    onCompareResult = { viewModel.setOriginal(false) },
                    onToggleNr = { enable ->
                        if (state.stereo && enable) stereoWarning = true
                        else viewModel.setNoiseReduction(enable)
                    },
                    onOpenModels = onOpenModels,
                    onSelectPreset = viewModel::selectPreset,
                    onApplyPreview = viewModel::applyPreview,
                    onCancelPreview = viewModel::cancelPreview,
                    onOpenCanvas = { viewModel.setSimpleMode(false) },
                    onOpenExport = openExport,
                    modifier = Modifier.weight(1f),
                )
                else -> {
                    if (!short) WaveformSeekBar(
                        state.waveform, playback, viewModel::seek,
                        tailStartFraction = tailStart,
                        modifier = Modifier.padding(horizontal = 16.dp).height(waveHeight),
                    )
                    EditorWorkspace(doc, viewModel, idle, wide, horizontal, short, Modifier.weight(1f))
                    HorizontalDivider()
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val playing = playback.value.playing
                        FilledIconButton(onClick = viewModel::togglePlay, enabled = state.ready, modifier = Modifier.size(48.dp)) {
                            Icon(painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                                stringResource(if (playing) R.string.project_pause else R.string.project_play))
                        }
                        IconToggleButton(
                            checked = playback.value.looping,
                            onCheckedChange = viewModel::setLooping,
                            enabled = state.ready,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_loop),
                                stringResource(if (playback.value.looping) R.string.playback_loop_on else R.string.playback_loop_off),
                                tint = if (playback.value.looping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(playback.value.original && state.raw, { viewModel.setOriginal(true) },
                                label = { Text(stringResource(R.string.editor_original)) }, enabled = idle)
                            if (state.nrEnabled) FilterChip(playback.value.original && !state.raw, { viewModel.compare(true, true) },
                                label = { Text(stringResource(R.string.editor_clean)) }, enabled = idle)
                            FilterChip(!playback.value.original, { viewModel.setOriginal(false) },
                                label = { Text(stringResource(R.string.editor_result)) }, enabled = idle)
                        }
                    }
                    if (!short) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        NumericText(durationText(playback.value.positionMs))
                        if (playback.value.inTail)
                            Text(stringResource(R.string.playback_tail_badge), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary)
                        NumericText(durationText(maxOf(playback.value.durationMs, state.waveformData?.totalDurationMs ?: playback.value.durationMs)))
                    }
                }
            }
        }
    }
    if (stereoWarning) AlertDialog(onDismissRequest = { stereoWarning = false },
        text = { Text(stringResource(R.string.editor_stereo)) },
        confirmButton = { TextButton(onClick = { stereoWarning = false; viewModel.setNoiseReduction(true) }) {
            Text(stringResource(R.string.editor_apply))
        } }, dismissButton = { TextButton(onClick = { stereoWarning = false }) { Text(stringResource(R.string.editor_cancel)) } })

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
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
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
