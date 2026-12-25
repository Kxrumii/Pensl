package id.voca.audio.ui.project

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.export.ExportJob
import id.voca.audio.core.audio.export.ExportState
import id.voca.audio.core.audio.playback.PlaybackState
import id.voca.audio.core.data.local.UserPresetEntity
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.settings.DefaultNoiseReductionModel
import id.voca.audio.core.text.asString
import id.voca.audio.ui.common.KeepScreenOn
import id.voca.audio.ui.common.durationText
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.rememberContainerDpSize
import id.voca.audio.ui.export.ExportViewModel
import id.voca.audio.ui.project.editor.EditorWorkspace
import id.voca.audio.ui.theme.LocalMotionEnabled
import id.voca.audio.ui.theme.VocaMotion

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
    readyModels: Set<DenoiserModel> = emptySet(),
    defaultNrModel: DenoiserModel = DefaultNoiseReductionModel,
    onSelectDefaultNrModel: (DenoiserModel) -> Unit = {},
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
    var nrModelSheet by rememberSaveable { mutableStateOf(false) }
    var playerCollapsed by rememberSaveable { mutableStateOf(false) }
    val activeNrModel = remember(doc?.activeCleanup?.model, defaultNrModel) {
        doc?.activeCleanup?.model?.let { name -> DenoiserModel.entries.firstOrNull { it.name == name } }
            ?: defaultNrModel
    }
    val motionEnabled = LocalMotionEnabled.current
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
                else -> AnimatedContent(
                    targetState = isSimple,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        if (motionEnabled) {
                            fadeIn(VocaMotion.enter(VocaMotion.Fast)) togetherWith fadeOut(VocaMotion.exit(90))
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "workspaceModeSwitch",
                ) { simple ->
                    if (simple) {
                        SimpleProjectWorkspace(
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
                            onOpenModels = { nrModelSheet = true },
                            onSelectPreset = viewModel::selectPreset,
                            onApplyPreview = viewModel::applyPreview,
                            onCancelPreview = viewModel::cancelPreview,
                            onOpenCanvas = { viewModel.setSimpleMode(false) },
                            onOpenExport = openExport,
                            activeNrModel = activeNrModel,
                            onOpenAllPresets = { simplePresetsSheet = true },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Column(Modifier.fillMaxSize()) {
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
                            AnimatedVisibility(
                                visible = !playerCollapsed,
                                enter = if (motionEnabled) {
                                    fadeIn(VocaMotion.enter(VocaMotion.Fast)) + expandVertically(VocaMotion.enter(VocaMotion.Fast))
                                } else {
                                    EnterTransition.None
                                },
                                exit = if (motionEnabled) {
                                    fadeOut(VocaMotion.exit(VocaMotion.Fast)) + shrinkVertically(VocaMotion.exit(VocaMotion.Fast))
                                } else {
                                    ExitTransition.None
                                },
                            ) {
                                Column(Modifier.fillMaxWidth()) {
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
        val userPresets by viewModel.presets.collectAsStateWithLifecycle(emptyList())
        SimplePresetSheet(
            currentPresetId = doc.preset,
            edited = doc.edited,
            userPresets = userPresets,
            onSelect = { id ->
                simplePresetsSheet = false
                viewModel.selectPreset(id)
            },
            onSelectUserPreset = { document ->
                simplePresetsSheet = false
                viewModel.userPreset(document)
            },
            onDismiss = { simplePresetsSheet = false },
        )
    }
    if (nrModelSheet) {
        NrModelPickerSheet(
            activeModel = activeNrModel,
            readyModels = readyModels,
            onSelectModel = { model ->
                nrModelSheet = false
                if (model in readyModels) {
                    onSelectDefaultNrModel(model)
                    if (doc?.cleanup != null) {
                        viewModel.updateCleanup(modelIndex = model.ordinal)
                    }
                } else {
                    onOpenModels()
                }
            },
            onManageModels = {
                nrModelSheet = false
                onOpenModels()
            },
            onDismiss = { nrModelSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NrModelPickerSheet(
    activeModel: DenoiserModel,
    readyModels: Set<DenoiserModel>,
    onSelectModel: (DenoiserModel) -> Unit,
    onManageModels: () -> Unit,
    onDismiss: () -> Unit,
) {
    val compactLandscape = rememberContainerDpSize().height < 500.dp
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = if (compactLandscape) null else { { BottomSheetDefaults.DragHandle() } },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = if (compactLandscape) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.simple_nr_pick_title),
                style = if (compactLandscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            DenoiserModel.entries.forEach { model ->
                val ready = model in readyModels
                val selected = ready && model == activeModel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (ready) 1f else 0.65f)
                        .clickable { onSelectModel(model) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(model.displayName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = stringResource(model.subtitleRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    when {
                        selected -> Icon(
                            painterResource(R.drawable.ic_check_circle),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        !ready -> Text(
                            text = stringResource(R.string.settings_nr_not_downloaded),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
            Spacer(Modifier.height(6.dp))
            VocaOutlinedButton(onClick = onManageModels, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.simple_nr_manage_models))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SimplePresetSheet(
    currentPresetId: String,
    edited: Boolean,
    userPresets: List<UserPresetEntity>,
    onSelect: (String) -> Unit,
    onSelectUserPreset: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) } // 0=all, 1=builtin, 2=saved
    val containerSize = rememberContainerDpSize()
    val compactLandscape = containerSize.width >= 560.dp && containerSize.height < 500.dp
    val orderedBuiltins = remember {
        EffectPresets.all.sortedBy { when (it.id) { "pendar" -> 0; "natural" -> 1; else -> 2 } }
    }
    val builtinLabels = orderedBuiltins.associate { it.id to stringResource(if (it.id == "asli") R.string.editor_none else it.nameRes) }
    val needle = query.trim().lowercase()
    val shownBuiltins = if (filter == 2) emptyList() else orderedBuiltins.filter {
        needle.isEmpty() || builtinLabels.getValue(it.id).lowercase().contains(needle)
    }
    val shownSaved = if (filter == 1) emptyList() else userPresets.filter {
        needle.isEmpty() || it.name.lowercase().contains(needle)
    }
    val showSearch = compactLandscape || orderedBuiltins.size + userPresets.size >= 6 || userPresets.isNotEmpty()

    val searchBox: @Composable () -> Unit = {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            placeholder = { Text(stringResource(R.string.editor_preset_search)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.library_search_clear))
                    }
                }
            },
        )
    }

    val filterRow: @Composable () -> Unit = {
        if (userPresets.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = filter == 0, onClick = { filter = 0 }, label = { Text(stringResource(R.string.fx_cat_all)) })
                FilterChip(selected = filter == 1, onClick = { filter = 1 }, label = { Text(stringResource(R.string.editor_preset_builtin)) })
                FilterChip(selected = filter == 2, onClick = { filter = 2 }, label = { Text(stringResource(R.string.editor_preset_saved_section)) })
            }
        }
    }

    val presetList: @Composable (Modifier) -> Unit = { listModifier ->
        LazyColumn(
            modifier = listModifier,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (shownBuiltins.isNotEmpty()) {
                item(key = "hdr_builtin") {
                    Text(
                        stringResource(R.string.editor_preset_builtin),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                    )
                }
                items(shownBuiltins, key = { "b_${it.id}" }) { preset ->
                    val selected = currentPresetId == preset.id && !edited
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(preset.id) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            builtinLabels.getValue(preset.id),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(
                                painterResource(R.drawable.ic_check_circle),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
            if (shownSaved.isNotEmpty()) {
                item(key = "hdr_saved") {
                    Text(
                        stringResource(R.string.editor_preset_saved_section),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                    )
                }
                items(shownSaved, key = { "u_${it.name}" }) { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectUserPreset(preset.document) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            preset.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
            if (shownBuiltins.isEmpty() && shownSaved.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.editor_preset_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            item { Spacer(Modifier.size(12.dp)) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = if (compactLandscape) null else { { BottomSheetDefaults.DragHandle() } },
    ) {
        if (compactLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .heightIn(max = (containerSize.height - 24.dp).coerceAtLeast(160.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(stringResource(R.string.editor_menu_presets), style = MaterialTheme.typography.titleMedium)
                    searchBox()
                    filterRow()
                }
                VerticalDivider()
                presetList(Modifier.weight(0.58f).fillMaxHeight())
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.editor_menu_presets), style = MaterialTheme.typography.titleLarge)
                if (showSearch) searchBox()
                filterRow()
                HorizontalDivider()
                presetList(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 360.dp))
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
