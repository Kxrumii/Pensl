package id.voca.audio.ui.project

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.export.ExportJob
import id.voca.audio.core.audio.export.ExportState
import id.voca.audio.core.audio.playback.PlaybackState
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.KeepScreenOn
import id.voca.audio.ui.common.durationText
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.export.ExportViewModel
import id.voca.audio.ui.project.editor.EditorWorkspace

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
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (state.unresolved) viewModel.recheckUnresolvedModel()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) viewModel.onStop()
    }
    LaunchedEffect(state.missing) { if (state.missing) onBack() }
    KeepScreenOn(enabled = state.busy != null)

    val idle = state.ready && state.busy == null
    val doc = state.document
    var stereoWarning by rememberSaveable { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var openPresetsRequest by remember { mutableIntStateOf(0) }
    var simplePresetsSheet by rememberSaveable { mutableStateOf(false) }
    var playerCollapsed by rememberSaveable { mutableStateOf(false) }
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
        val wide = maxWidth >= 640.dp
        Column(Modifier.fillMaxSize()) {
            val inCanvasMode = doc != null && !isSimple && !doc.listMode
            val showTopUndoRedo = wide || !inCanvasMode
            Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.width(44.dp).height(48.dp)) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.studio_back_desc))
                }
                Text(
                    state.title,
                    Modifier.weight(1f).padding(end = 4.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (showTopUndoRedo && (wide || ((state.canUndo || state.canRedo) && !state.preview))) {
                    IconButton(
                        onClick = viewModel::undo,
                        enabled = idle && state.canUndo && !state.preview,
                        modifier = Modifier.width(42.dp).height(48.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.editor_undo))
                    }
                }
                if (showTopUndoRedo && (wide || (state.canRedo && !state.preview))) {
                    IconButton(
                        onClick = viewModel::redo,
                        enabled = idle && state.canRedo && !state.preview,
                        modifier = Modifier.width(42.dp).height(48.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_redo), stringResource(R.string.editor_redo))
                    }
                }
                if (doc != null) {
                    IconButton(
                        onClick = { viewModel.setSimpleMode(!isSimple) },
                        enabled = idle && !state.unresolved,
                        modifier = Modifier.width(42.dp).height(48.dp),
                    ) {
                        Icon(
                            painterResource(if (isSimple) R.drawable.ic_canvas else R.drawable.ic_simple_mode),
                            stringResource(if (isSimple) R.string.mode_switch_to_canvas else R.string.mode_switch_to_simple),
                        )
                    }
                }
                IconButton(onClick = openExport, enabled = exportEnabled, modifier = Modifier.width(42.dp).height(48.dp)) {
                    Icon(painterResource(R.drawable.ic_export), stringResource(R.string.export_action))
                }
                if (doc != null && !isSimple) {
                    Box {
                        IconButton(
                            onClick = { moreMenu = true },
                            enabled = idle,
                            modifier = Modifier.width(42.dp).height(48.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.editor_menu_more))
                        }
                        DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(painterResource(R.drawable.ic_simple_mode), contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                text = { Text(stringResource(R.string.editor_menu_presets)) },
                                onClick = {
                                    moreMenu = false
                                    openPresetsRequest++
                                },
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        painterResource(if (doc.listMode) R.drawable.ic_canvas else R.drawable.ic_list_mode),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                text = { Text(stringResource(if (doc.listMode) R.string.editor_canvas else R.string.editor_list)) },
                                onClick = {
                                    moreMenu = false
                                    viewModel.setListMode(!doc.listMode)
                                },
                            )
                            if (!doc.listMode) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(painterResource(R.drawable.ic_tidy), contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    text = { Text(stringResource(R.string.editor_tidy)) },
                                    onClick = {
                                        moreMenu = false
                                        viewModel.edit { it.copy(positions = emptyMap()) }
                                    },
                                )
                            }
                        }
                    }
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
            if (doc != null && state.unresolved) {
                UnresolvedNrBanner(
                    modelName = doc.cleanup?.model,
                    enabled = idle,
                    onRetry = viewModel::retryModel,
                    onOpenModels = onOpenModels,
                    onUseDefault = { viewModel.setNoiseReduction(true) },
                    onTurnOff = { viewModel.setNoiseReduction(false) },
                )
            }

            when {
                state.unsupportedDocument -> UnsupportedDocumentView(
                    state = state,
                    playback = playback,
                    onSeek = viewModel::seek,
                    onTogglePlay = viewModel::togglePlay,
                    onAdoptGlow = viewModel::adoptLatestPendar,
                    onResetOriginal = viewModel::resetUnsupportedToOriginal,
                    modifier = Modifier.weight(1f),
                )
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
                    onOpenAllPresets = { simplePresetsSheet = true },
                    modifier = Modifier.weight(1f),
                )
                else -> {
                    EditorWorkspace(
                        doc = doc,
                        vm = viewModel,
                        enabled = idle,
                        wide = wide,
                        horizontal = horizontal,
                        short = short,
                        modifier = Modifier.weight(1f),
                        openPresetsRequest = openPresetsRequest,
                        onPresetsOpened = { openPresetsRequest = 0 },
                        floatingTopEnd = {
                            if (!wide && !doc.listMode && (state.canUndo || state.canRedo) && !state.preview) {
                                Surface(
                                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    tonalElevation = 3.dp,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = viewModel::undo,
                                            enabled = idle && state.canUndo,
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.ic_undo),
                                                stringResource(R.string.editor_undo),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = viewModel::redo,
                                            enabled = idle && state.canRedo,
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.ic_redo),
                                                stringResource(R.string.editor_redo),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        floatingPlayback = {
                            if (playerCollapsed) {
                                FloatingPlayPill(
                                    playback = playback,
                                    enabled = state.ready,
                                    onTogglePlay = viewModel::togglePlay,
                                    onExpand = { playerCollapsed = false },
                                )
                            }
                        },
                    )
                    if (!playerCollapsed) {
                        HorizontalDivider()
                        val pb = playback.value
                        val abLabel = when {
                            pb.original && state.raw -> R.string.editor_original
                            pb.original -> R.string.editor_clean
                            else -> R.string.editor_result
                        }
                        fun cycleAb() {
                            when {
                                !pb.original -> viewModel.setOriginal(true)
                                state.raw && state.nrEnabled -> viewModel.compare(true, true)
                                else -> viewModel.setOriginal(false)
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilledIconButton(
                                onClick = viewModel::togglePlay,
                                enabled = state.ready,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    painterResource(if (pb.playing) R.drawable.ic_pause else R.drawable.ic_play),
                                    stringResource(if (pb.playing) R.string.project_pause else R.string.project_play),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconToggleButton(
                                checked = pb.looping,
                                onCheckedChange = viewModel::setLooping,
                                enabled = state.ready,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_loop),
                                    stringResource(if (pb.looping) R.string.playback_loop_on else R.string.playback_loop_off),
                                    modifier = Modifier.size(18.dp),
                                    tint = if (pb.looping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            WaveformSeekBar(
                                levels = state.waveform,
                                playback = playback,
                                onSeek = viewModel::seek,
                                tailStartFraction = tailStart,
                                dimmed = state.waveformUpdating,
                                modifier = Modifier.weight(1f).height(38.dp),
                            )
                            FilterChip(
                                selected = pb.original,
                                onClick = ::cycleAb,
                                enabled = idle,
                                leadingIcon = {
                                    Icon(painterResource(R.drawable.ic_ab_compare), contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                label = { Text(stringResource(abLabel), maxLines = 1) },
                            )
                            IconButton(
                                onClick = { playerCollapsed = true },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_expand_more),
                                    stringResource(R.string.editor_player_collapse),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (!short) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                NumericText(durationText(pb.positionMs))
                                if (pb.inTail) {
                                    Text(
                                        stringResource(R.string.playback_tail_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                NumericText(durationText(maxOf(pb.durationMs, state.waveformData?.totalDurationMs ?: pb.durationMs)))
                            }
                        }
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

    if (simplePresetsSheet && doc != null) {
        SimplePresetSheet(
            currentPresetId = doc.preset,
            edited = doc.edited,
            onSelect = { id ->
                simplePresetsSheet = false
                viewModel.selectPreset(id)
            },
            onDismiss = { simplePresetsSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SimplePresetSheet(
    currentPresetId: String,
    edited: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.editor_preset_builtin), style = MaterialTheme.typography.titleLarge)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EffectPresets.all.sortedBy { when (it.id) { "pendar" -> 0; "natural" -> 1; else -> 2 } }.forEach { p ->
                    FilterChip(
                        selected = currentPresetId == p.id && !edited,
                        onClick = { onSelect(p.id) },
                        label = { Text(stringResource(if (p.id == "asli") R.string.editor_none else p.nameRes)) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnresolvedNrBanner(
    modelName: String?,
    enabled: Boolean,
    onRetry: () -> Unit,
    onOpenModels: () -> Unit,
    onUseDefault: () -> Unit,
    onTurnOff: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (!modelName.isNullOrBlank()) {
                    stringResource(R.string.editor_nr_unresolved_fmt, modelName)
                } else {
                    stringResource(R.string.editor_nr_missing)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = onRetry, enabled = enabled) {
                    Text(stringResource(R.string.models_action_retry))
                }
                TextButton(onClick = onOpenModels, enabled = enabled) {
                    Text(stringResource(R.string.simple_nr_models))
                }
                TextButton(onClick = onUseDefault, enabled = enabled) {
                    Text(stringResource(R.string.editor_nr_use))
                }
                TextButton(onClick = onTurnOff, enabled = enabled) {
                    Text(stringResource(R.string.editor_nr_off))
                }
            }
        }
    }
}

@Composable
private fun UnsupportedDocumentView(
    state: ProjectState,
    playback: State<PlaybackState>,
    onSeek: (Float) -> Unit,
    onTogglePlay: () -> Unit,
    onAdoptGlow: () -> Unit,
    onResetOriginal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pb = playback.value
    Column(
        modifier = modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OutlinedCard(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.editor_unsupported_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.editor_unsupported_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledIconButton(
                    onClick = onTogglePlay,
                    enabled = state.ready,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        painterResource(if (pb.playing) R.drawable.ic_pause else R.drawable.ic_play),
                        stringResource(if (pb.playing) R.string.project_pause else R.string.project_play),
                    )
                }
                WaveformSeekBar(
                    levels = state.waveform,
                    playback = playback,
                    onSeek = onSeek,
                    modifier = Modifier.weight(1f).height(72.dp),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                NumericText(durationText(pb.positionMs))
                NumericText(durationText(pb.durationMs))
            }
        }
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.legacyPendarDocument) {
                Button(onClick = onAdoptGlow, enabled = state.ready && state.busy == null, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.editor_unsupported_adopt_glow))
                }
            }
            OutlinedButton(onClick = onResetOriginal, enabled = state.ready && state.busy == null, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.editor_unsupported_open_clean))
            }
        }
    }
}

@Composable
private fun FloatingPlayPill(
    playback: State<PlaybackState>,
    enabled: Boolean,
    onTogglePlay: () -> Unit,
    onExpand: () -> Unit,
) {
    val ringTrack = MaterialTheme.colorScheme.outlineVariant
    val ringFill = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 4.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 2.dp, end = 2.dp)) {
            IconButton(onClick = onExpand, modifier = Modifier.size(34.dp)) {
                Icon(
                    painterResource(R.drawable.ic_expand_less),
                    stringResource(R.string.editor_player_expand),
                    modifier = Modifier.size(18.dp),
                )
            }
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(3.dp)) {
                    val stroke = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round)
                    val pb = playback.value
                    val total = maxOf(pb.durationMs, pb.durationMs + pb.tailDurationMs).coerceAtLeast(1L)
                    val sweep = (pb.positionMs.toFloat() / total).coerceIn(0f, 1f) * 360f
                    drawArc(ringTrack, 0f, 360f, false, style = stroke)
                    if (sweep > 0f) drawArc(ringFill, -90f, sweep, false, style = stroke)
                }
                IconButton(onClick = onTogglePlay, enabled = enabled, modifier = Modifier.size(38.dp)) {
                    val playing = playback.value.playing
                    Icon(
                        painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                        stringResource(if (playing) R.string.project_pause else R.string.project_play),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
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
