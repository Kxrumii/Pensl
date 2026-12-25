package id.voca.audio.ui.project.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.project.ProjectDocument
import id.voca.audio.ui.components.CompactInputDialog
import id.voca.audio.ui.components.rememberContainerDpSize
import id.voca.audio.ui.project.ProjectViewModel
import id.voca.audio.ui.theme.LocalMotionEnabled
import id.voca.audio.ui.theme.VocaMotion
import id.voca.engine.*
import kotlin.math.roundToInt

@Composable
internal fun EditorWorkspace(
    doc: ProjectDocument, vm: ProjectViewModel, enabled: Boolean,
    wide: Boolean, horizontal: Boolean, short: Boolean, modifier: Modifier,
    openPresetsRequest: Int = 0,
    onPresetsOpened: () -> Unit = {},
    floatingTopEnd: @Composable BoxScope.() -> Unit = {},
    floatingPlayback: @Composable () -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val graph = doc.graph
    val displayedGraph = remember(doc) { doc.displayGraph() }
    val sourceId = remember(graph) { graph.nodes.single { it.type == NodeType.SOURCE }.id }
    fun mapFrom(id: Int) = if (id == ProjectDocument.NR_NODE_ID) sourceId else id
    fun mapEdge(edge: EdgeSpec): EdgeSpec? =
        if (edge.to == ProjectDocument.NR_NODE_ID) null else edge.copy(from = mapFrom(edge.from))

    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var cable by rememberSaveable { mutableStateOf<IntArray?>(null) }
    val insert = cable?.let { EdgeSpec(it[0], it[1], it[2]) }
    var myPresets by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openPresetsRequest) {
        if (openPresetsRequest > 0) {
            myPresets = true
            onPresetsOpened()
        }
    }
    val node = displayedGraph.nodes.find { it.id == selected && it.type.maxInputs != 0 && it.type != NodeType.OUTPUT }
    val holder = rememberSaveableStateHolder()
    val source = stringResource(R.string.editor_source)
    val nrTitle = stringResource(R.string.nr_node_title)
    val output = stringResource(R.string.editor_output)
    val label: (NodeType) -> String = { type ->
        when (type) {
            NodeType.SOURCE -> source
            NodeType.NOISE_REDUCTION -> nrTitle
            NodeType.OUTPUT -> output
            else -> effectLabel(type)
        }
    }
    val active = enabled && !state.preview && !state.unresolved
    val close = { selected = null }
    BackHandler(state.preview) { vm.cancelPreview() }
    BackHandler(node != null, onBack = close)
    fun add(edge: EdgeSpec?) {
        if (!active) return
        if (edge != null && ProjectDocument.isLockedNrEdge(edge)) return
        val native = edge?.let(::mapEdge)
        cable = native?.let { intArrayOf(it.from, it.to, it.slot) }
        adding = true
    }
    val select: (Int) -> Unit = { id ->
        if (active) {
            val end = displayedGraph.nodes.single { it.id == id }.type
            if (end == NodeType.OUTPUT || end == NodeType.SOURCE) close()
            else selected = id
        }
    }
    val connect: (Int, Int, Int) -> Unit = { from, to, slot ->
        if (active && to != ProjectDocument.NR_NODE_ID) {
            val nativeFrom = mapFrom(from)
            vm.edit { it.copy(graph = graph.copy(edges = graph.edges + EdgeSpec(nativeFrom, to, slot)), edited = true) }
        }
    }
    val disconnect: (EdgeSpec) -> Unit = { edge ->
        if (active && !ProjectDocument.isLockedNrEdge(edge)) {
            val nativeEdge = mapEdge(edge)
            if (nativeEdge != null) {
                vm.edit { it.copy(graph = graph.copy(edges = graph.edges - nativeEdge), edited = true) }
            }
        }
    }
    Column(modifier) {
        if (state.preview || !doc.complete) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.preview) {
                Text(stringResource(R.string.editor_preview), style = MaterialTheme.typography.titleSmall)
                Button(onClick = vm::applyPreview, enabled = enabled) { Text(stringResource(R.string.editor_apply)) }
                TextButton(onClick = vm::cancelPreview, enabled = enabled) { Text(stringResource(R.string.editor_cancel)) }
            } else if (!doc.complete) {
                TextButton(onClick = vm::recover) { Text(stringResource(R.string.editor_restore)) }
            }
        }
        if (state.cleanupChanged) Text(
            if (doc.cleanup == null) stringResource(R.string.editor_nr_off)
            else stringResource(if (state.stereo) R.string.editor_nr_mono else R.string.editor_nr_try, doc.cleanup.model),
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp)
        )
        if (!doc.complete) Text(
            stringResource(R.string.editor_draft),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        val showAddButton = active && (wide || node == null)
        val showFloatingPlayback = state.ready && (wide || node == null)
        val addButton: @Composable () -> Unit = {
            FloatingActionButton(
                onClick = {
                    add(graph.edges.firstOrNull { e ->
                        graph.nodes.any { it.id == e.to && it.type == NodeType.OUTPUT }
                    })
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.editor_add))
            }
        }
        val floatingCluster: @Composable BoxScope.() -> Unit = {
            if (showFloatingPlayback || showAddButton) {
                Row(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showFloatingPlayback) floatingPlayback()
                    if (showAddButton) addButton()
                }
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                holder.SaveableStateProvider(doc.listMode) {
                    if (doc.listMode) {
                        Box(Modifier.fillMaxSize()) {
                            GraphList(displayedGraph, selected, label, select, connect, disconnect, ::add, Modifier.fillMaxSize())
                            floatingCluster()
                        }
                    } else GraphCanvas(
                        graph = displayedGraph,
                        positions = doc.positions,
                        selected = selected,
                        horizontal = horizontal,
                        label = label,
                        onSelect = select,
                        onMove = { id, point ->
                            if (active) vm.edit {
                                it.copy(positions = autoGraphPositions(displayedGraph, horizontal) + doc.positions + (id to point))
                            }
                        },
                        onConnect = connect,
                        onDisconnect = disconnect,
                        onInsert = ::add,
                        modifier = Modifier.fillMaxSize(),
                        wide = wide,
                        overlayTopEnd = floatingTopEnd,
                        overlayBottomEnd = floatingCluster,
                    )
                }
    var panelExpanded by rememberSaveable(selected) { mutableStateOf(false) }
                val motionEnabled = LocalMotionEnabled.current
                androidx.compose.animation.AnimatedVisibility(
                    visible = node != null && !wide && active,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    enter = if (motionEnabled) {
                        fadeIn(VocaMotion.enter(200)) + slideInVertically(VocaMotion.enter(200)) { it / 3 }
                    } else {
                        EnterTransition.None
                    },
                    exit = if (motionEnabled) {
                        fadeOut(VocaMotion.exit(VocaMotion.Fast)) + slideOutVertically(VocaMotion.exit(VocaMotion.Fast)) { it / 3 }
                    } else {
                        ExitTransition.None
                    },
                ) {
                    val activeNode = node ?: return@AnimatedVisibility
                    val panelFraction = when {
                        short -> 1f
                        panelExpanded -> 0.86f
                        else -> 0.45f
                    }
                    val panelModifier = Modifier.fillMaxWidth().fillMaxHeight(panelFraction)
                    if (activeNode.id == ProjectDocument.NR_NODE_ID && doc.cleanup != null) {
                        NrNodePanel(doc, vm, close, panelModifier, panelExpanded, showExpandToggle = !short) {
                            panelExpanded = !panelExpanded
                        }
                    } else {
                        EffectPanel(
                            doc = doc,
                            node = activeNode,
                            vm = vm,
                            close = close,
                            modifier = panelModifier,
                            compact = short,
                            expanded = panelExpanded,
                            showExpandToggle = !short,
                            onToggleExpand = { panelExpanded = !panelExpanded },
                        )
                    }
                }
            }
            if (node != null && wide && active) {
                val sideModifier = Modifier.width(286.dp).fillMaxHeight()
                if (node.id == ProjectDocument.NR_NODE_ID && doc.cleanup != null) {
                    NrNodePanel(doc, vm, close, sideModifier)
                } else {
                    EffectPanel(doc, node, vm, close, sideModifier, compact = short)
                }
            }
        }
        if (!short && active && doc.complete && graph.nodes.size == 2 && !doc.listMode && doc.cleanup == null) {
            Text(stringResource(R.string.editor_first_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
    }
    if (myPresets) PresetDialog(doc, vm, enabled && !state.unresolved && doc.complete) { myPresets = false; close() }
    if (adding) {
        val edge = insert?.takeIf { it in graph.edges }
        AddNodeSheet(
            graph = graph,
            hasNr = doc.cleanup != null,
            edge = edge,
            labelOf = label,
            onAddEffect = { type, parallel, loose ->
                vm.edit { it.insert(if (loose) null else edge, type, parallel) }
                adding = false
                close()
            },
            onAddNr = {
                vm.setNoiseReduction(true)
                adding = false
                close()
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun NrNodePanel(
    doc: ProjectDocument,
    vm: ProjectViewModel,
    close: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    showExpandToggle: Boolean = false,
    onToggleExpand: () -> Unit = {},
) {
    val nr = doc.cleanup ?: return
    var attenuation by remember(nr.attenuation) { mutableFloatStateOf(nr.attenuation) }
    var wet by remember(nr.wet) { mutableFloatStateOf(nr.wet) }
    val modelIndex = DenoiserModel.entries.indexOfFirst { it.name == nr.model }.coerceAtLeast(0)

    Surface(modifier, tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    painterResource(R.drawable.ic_pin),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(stringResource(R.string.nr_node_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (showExpandToggle) {
                    IconButton(onClick = onToggleExpand, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painterResource(if (expanded) R.drawable.ic_expand_more else R.drawable.ic_expand_less),
                            contentDescription = stringResource(if (expanded) R.string.editor_panel_collapse else R.string.editor_panel_expand),
                        )
                    }
                }
                TextButton(onClick = close) { Text(stringResource(R.string.editor_close)) }
            }
            Text(
                stringResource(R.string.nr_node_pinned_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(R.string.nr_node_model), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DenoiserModel.entries.forEachIndexed { idx, model ->
                    FilterChip(
                        selected = idx == modelIndex,
                        onClick = { vm.updateCleanup(modelIndex = idx) },
                        label = { Text(model.displayName) },
                    )
                }
            }
            val strengthLabel = stringResource(R.string.nr_node_strength)
            val strengthText = "${attenuation.roundToInt()} dB"
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(strengthLabel, style = MaterialTheme.typography.labelLarge)
                Text(strengthText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = attenuation,
                onValueChange = { attenuation = it },
                valueRange = 0f..60f,
                onValueChangeFinished = { vm.updateCleanup(attenuation = attenuation) },
                modifier = Modifier.semantics {
                    contentDescription = strengthLabel
                    stateDescription = strengthText
                },
            )
            val wetLabel = stringResource(R.string.nr_node_wet)
            val wetText = "${(wet * 100f).roundToInt()}%"
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(wetLabel, style = MaterialTheme.typography.labelLarge)
                Text(wetText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = wet,
                onValueChange = { wet = it },
                valueRange = 0f..1f,
                onValueChangeFinished = { vm.updateCleanup(wet = wet) },
                modifier = Modifier.semantics {
                    contentDescription = wetLabel
                    stateDescription = wetText
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = nr.bypass,
                    onClick = { vm.updateCleanup(bypass = !nr.bypass) },
                    label = { Text(stringResource(R.string.editor_bypass)) },
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = {
                        vm.setNoiseReduction(false)
                        close()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.editor_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PresetDialog(doc: ProjectDocument, vm: ProjectViewModel, canChooseBuiltin: Boolean, close: () -> Unit) {
    val presets by vm.presets.collectAsStateWithLifecycle(emptyList())
    var name by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    var organize by rememberSaveable { mutableStateOf<String?>(null) }
    var copy by rememberSaveable { mutableStateOf(false) }
    var target by rememberSaveable { mutableStateOf("") }
    var replace by rememberSaveable { mutableStateOf(false) }

    val containerSize = rememberContainerDpSize()
    val compactLandscape = containerSize.width >= 560.dp && containerSize.height < 500.dp
    val orderedBuiltins = remember {
        EffectPresets.all.sortedBy { when (it.id) { "pendar" -> 0; "natural" -> 1; else -> 2 } }
    }
    val builtinLabels = orderedBuiltins.associate { it.id to stringResource(if (it.id == "asli") R.string.editor_none else it.nameRes) }
    val needle = query.trim().lowercase()
    val shownBuiltins = orderedBuiltins.filter {
        needle.isEmpty() || builtinLabels.getValue(it.id).lowercase().contains(needle)
    }
    val shownSaved = presets.filter {
        needle.isEmpty() || it.name.lowercase().contains(needle)
    }

    val saveRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 60) name = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.editor_name)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.weight(1f),
            )
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    if (presets.any { it.name == name.trim() }) replace = true
                    else { vm.storePreset(name); close() }
                },
            ) { Text(stringResource(R.string.editor_save)) }
        }
    }

    val searchBox: @Composable () -> Unit = {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.editor_preset_search)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.library_search_clear))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    val presetList: @Composable (Modifier) -> Unit = { listModifier ->
        LazyColumn(modifier = listModifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (shownBuiltins.isNotEmpty()) {
                item(key = "hdr_builtin") {
                    Text(stringResource(R.string.editor_preset_builtin), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        shownBuiltins.forEach { p ->
                            FilterChip(
                                selected = doc.preset == p.id && !doc.edited,
                                onClick = {
                                    vm.selectPreset(p.id)
                                    close()
                                },
                                enabled = canChooseBuiltin,
                                label = { Text(builtinLabels.getValue(p.id)) },
                            )
                        }
                    }
                }
            }
            if (shownSaved.isNotEmpty()) {
                item(key = "hdr_saved") {
                    HorizontalDivider()
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.editor_preset_saved_section), style = MaterialTheme.typography.labelLarge)
                }
                items(shownSaved, key = { it.name }) { preset ->
                    Column(Modifier.fillMaxWidth()) {
                        TextButton(onClick = { vm.userPreset(preset.document); close() }, modifier = Modifier.fillMaxWidth()) {
                            Text(preset.name)
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            for (duplicate in listOf(false, true)) TextButton(onClick = {
                                organize = preset.name
                                copy = duplicate
                                target = if (duplicate) "" else preset.name
                            }) { Text(stringResource(if (duplicate) R.string.editor_duplicate else R.string.library_rename)) }
                            TextButton(onClick = { remove = preset.name }) { Text(stringResource(R.string.editor_delete)) }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = close,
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
                        .weight(0.45f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.editor_menu_presets), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = close) { Text(stringResource(R.string.editor_close)) }
                    }
                    saveRow()
                    if (presets.size >= 4) searchBox()
                }
                VerticalDivider()
                presetList(Modifier.weight(0.55f).fillMaxHeight())
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.editor_menu_presets), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = close) { Text(stringResource(R.string.editor_close)) }
                }
                saveRow()
                if (presets.size >= 4) searchBox()
                HorizontalDivider()
                presetList(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 380.dp))
            }
        }
    }

    organize?.let { source ->
        val valid = target.isNotBlank() && presets.none { it.name == target.trim() }
        CompactInputDialog(
            title = source,
            value = target,
            onValueChange = { if (it.length <= 60) target = it },
            label = stringResource(R.string.editor_name),
            confirmLabel = stringResource(if (copy) R.string.editor_duplicate else R.string.library_rename),
            dismissLabel = stringResource(R.string.editor_cancel),
            confirmEnabled = valid,
            onConfirm = {
                vm.organizePreset(source, target, copy)
                organize = null
            },
            onDismiss = { organize = null },
        )
    }
    if (replace || remove != null) {
        fun dismiss() { replace = false; remove = null }
        AlertDialog(onDismissRequest = ::dismiss, title = {
            Text(stringResource(if (replace) R.string.editor_replace_prompt else R.string.editor_delete_prompt, remove ?: name.trim()))
        }, confirmButton = {
            TextButton(onClick = {
                if (replace) { vm.storePreset(name); close() } else vm.deletePreset(remove!!)
                dismiss()
            }) { Text(stringResource(if (replace) R.string.editor_replace else R.string.editor_delete)) }
        }, dismissButton = { TextButton(onClick = ::dismiss) { Text(stringResource(R.string.editor_cancel)) } })
    }
}
