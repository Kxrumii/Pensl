package id.voca.audio.ui.project.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.project.ProjectDocument
import id.voca.audio.ui.project.ProjectViewModel
import id.voca.engine.*
import kotlin.math.roundToInt

@Composable
internal fun EditorWorkspace(
    doc: ProjectDocument, vm: ProjectViewModel, enabled: Boolean,
    wide: Boolean, horizontal: Boolean, short: Boolean, modifier: Modifier,
    openPresetsRequest: Int = 0,
    onPresetsOpened: () -> Unit = {},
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
        if (active) {
            if (edge.to == ProjectDocument.NR_NODE_ID) {
                vm.setNoiseReduction(false)
            } else {
                val nativeEdge = mapEdge(edge)
                if (nativeEdge != null) {
                    vm.edit { it.copy(graph = graph.copy(edges = graph.edges - nativeEdge), edited = true) }
                }
            }
        }
    }
    Column(modifier) {
        if (state.preview || state.unresolved || !doc.complete) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.preview) {
                Text(stringResource(R.string.editor_preview), style = MaterialTheme.typography.titleSmall)
                Button(onClick = vm::applyPreview, enabled = enabled) { Text(stringResource(R.string.editor_apply)) }
                TextButton(onClick = vm::cancelPreview, enabled = enabled) { Text(stringResource(R.string.editor_cancel)) }
            } else if (state.unresolved) {
                if (doc.cleanup != null) TextButton(onClick = vm::retryModel, enabled = enabled) {
                    Text(stringResource(R.string.models_action_retry) + " · " + doc.cleanup.model)
                }
                TextButton(onClick = { vm.setNoiseReduction(true) }, enabled = enabled) { Text(stringResource(R.string.editor_nr_use)) }
                TextButton(onClick = { vm.setNoiseReduction(false) }, enabled = enabled) { Text(stringResource(R.string.editor_nr_off)) }
            } else if (!doc.complete) {
                TextButton(onClick = vm::recover) { Text(stringResource(R.string.editor_restore)) }
            }
        }
        if (state.cleanupChanged) Text(
            if (doc.cleanup == null) stringResource(R.string.editor_nr_off)
            else stringResource(if (state.stereo) R.string.editor_nr_mono else R.string.editor_nr_try, doc.cleanup.model),
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp)
        )
        if (!doc.complete || state.unresolved) Text(
            stringResource(if (state.unresolved) R.string.editor_nr_missing else R.string.editor_draft),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        val showFloatingControls = active && (wide || node == null)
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
            if (showFloatingControls) {
                Row(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    floatingPlayback()
                    addButton()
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
                        overlayBottomEnd = floatingCluster,
                    )
                }
                if (node != null && !wide && active) {
                    val panelModifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(if (short) 1f else .84f)
                    if (node.id == ProjectDocument.NR_NODE_ID && doc.cleanup != null) {
                        NrNodePanel(doc, vm, close, panelModifier)
                    } else {
                        EffectPanel(doc, node, vm, close, panelModifier, compact = short)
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
        var parallel by rememberSaveable { mutableStateOf(false) }
        var loose by rememberSaveable { mutableStateOf(false) }
        val edge = insert?.takeIf { it in graph.edges }
        AlertDialog(onDismissRequest = { adding = false }, title = { Text(stringResource(R.string.editor_add)) },
            text = {
                LazyColumn {
                    if (edge != null) item {
                        FilterChip(parallel, { parallel = !parallel; loose = false }, label = { Text(stringResource(R.string.editor_branch)) })
                        Spacer(Modifier.height(2.dp))
                        FilterChip(loose, { loose = !loose; parallel = false }, label = { Text(stringResource(R.string.editor_loose)) })
                    }
                    item {
                        TextButton(
                            enabled = doc.cleanup == null,
                            onClick = {
                                vm.setNoiseReduction(true)
                                adding = false
                                close()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(painterResource(R.drawable.ic_pin), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.nr_node_title))
                        }
                    }
                    items(NodeType.entries.filter { it.maxInputs > 0 && it != NodeType.OUTPUT && !it.kotlinOnly }
                        .sortedBy { effectLabel(it) }) { type ->
                        val heavy = type in heavyEffects && graph.nodes.any { !it.bypass && it.type in heavyEffects }
                        TextButton(enabled = type !in heavyEffects || graph.nodes.count { it.type in heavyEffects } < GraphValidator.MAX_HEAVY_NODES,
                            onClick = {
                            vm.edit { it.insert(if (loose) null else edge, type, parallel) }
                            adding = false
                            close()
                        }, modifier = Modifier.fillMaxWidth()) { Text(label(type)) }
                        if (heavy) Text(stringResource(R.string.editor_heavy), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }, confirmButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.editor_cancel)) } })
    }
}

@Composable
private fun NrNodePanel(
    doc: ProjectDocument,
    vm: ProjectViewModel,
    close: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nr = doc.cleanup ?: return
    var attenuation by remember(nr.attenuation) { mutableFloatStateOf(nr.attenuation) }
    var wet by remember(nr.wet) { mutableFloatStateOf(nr.wet) }
    val modelIndex = DenoiserModel.entries.indexOfFirst { it.name == nr.model }.coerceAtLeast(0)

    Surface(modifier, tonalElevation = 3.dp) {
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
                        label = { Text(model.name) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.nr_node_strength), style = MaterialTheme.typography.labelLarge)
                Text("${attenuation.roundToInt()} dB", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = attenuation,
                onValueChange = { attenuation = it },
                valueRange = 0f..60f,
                onValueChangeFinished = { vm.updateCleanup(attenuation = attenuation) },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.nr_node_wet), style = MaterialTheme.typography.labelLarge)
                Text("${(wet * 100f).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = wet,
                onValueChange = { wet = it },
                valueRange = 0f..1f,
                onValueChangeFinished = { vm.updateCleanup(wet = wet) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = nr.bypass,
                    onClick = { vm.updateCleanup(bypass = !nr.bypass) },
                    label = { Text(stringResource(R.string.editor_bypass)) },
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    vm.setNoiseReduction(false)
                    close()
                }) {
                    Text(stringResource(R.string.editor_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetDialog(doc: ProjectDocument, vm: ProjectViewModel, canChooseBuiltin: Boolean, close: () -> Unit) {
    val presets by vm.presets.collectAsStateWithLifecycle(emptyList())
    var name by rememberSaveable { mutableStateOf("") }
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    var organize by rememberSaveable { mutableStateOf<String?>(null) }
    var copy by rememberSaveable { mutableStateOf(false) }
    var target by rememberSaveable { mutableStateOf("") }
    var replace by rememberSaveable { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.editor_menu_presets)) }, text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Text(stringResource(R.string.editor_preset_builtin), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EffectPresets.all.sortedBy { when (it.id) { "pendar" -> 0; "natural" -> 1; else -> 2 } }.forEach { p ->
                        FilterChip(
                            selected = doc.preset == p.id && !doc.edited,
                            onClick = {
                                vm.selectPreset(p.id)
                                close()
                            },
                            enabled = canChooseBuiltin,
                            label = { Text(stringResource(if (p.id == "asli") R.string.editor_none else p.nameRes)) },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                HorizontalDivider()
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.editor_preset_saved_section), style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(name, { if (it.length <= 60) name = it }, singleLine = true,
                    label = { Text(stringResource(R.string.editor_name)) })
            }
            items(presets, key = { it.name }) { preset ->
                HorizontalDivider()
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
            }
        }
    }, confirmButton = {
        TextButton(enabled = name.isNotBlank(), onClick = {
            if (presets.any { it.name == name.trim() }) replace = true
            else { vm.storePreset(name); close() }
        }) { Text(stringResource(R.string.editor_save)) }
    }, dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.editor_close)) } })
    organize?.let { source ->
        val valid = target.isNotBlank() && presets.none { it.name == target.trim() }
        AlertDialog(onDismissRequest = { organize = null }, title = { Text(source) }, text = {
            OutlinedTextField(target, { if (it.length <= 60) target = it }, singleLine = true,
                label = { Text(stringResource(R.string.editor_name)) })
        }, confirmButton = {
            TextButton(enabled = valid, onClick = {
                vm.organizePreset(source, target, copy)
                organize = null
            }) { Text(stringResource(if (copy) R.string.editor_duplicate else R.string.library_rename)) }
        }, dismissButton = {
            TextButton(onClick = { organize = null }) { Text(stringResource(R.string.editor_cancel)) }
        })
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
