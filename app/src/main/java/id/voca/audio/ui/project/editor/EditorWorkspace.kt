package id.voca.audio.ui.project.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.project.ProjectDocument
import id.voca.audio.ui.project.ProjectViewModel
import id.voca.engine.*

@Composable
internal fun EditorWorkspace(
    doc: ProjectDocument, vm: ProjectViewModel, enabled: Boolean,
    wide: Boolean, horizontal: Boolean, short: Boolean, modifier: Modifier,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val graph = doc.graph
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var cable by rememberSaveable { mutableStateOf<IntArray?>(null) }
    val insert = cable?.let { EdgeSpec(it[0], it[1], it[2]) }
    var myPresets by rememberSaveable { mutableStateOf(false) }
    val node = graph.nodes.find { it.id == selected && it.type.maxInputs != 0 && it.type != NodeType.OUTPUT }
    val holder = rememberSaveableStateHolder()
    val source = stringResource(R.string.editor_source)
    val output = stringResource(R.string.editor_output)
    val pendar = stringResource(R.string.effect_preset_glow)
    val label: (NodeType) -> String = { type ->
        when (type) {
            NodeType.SOURCE -> if (state.nrEnabled) "$source · NR" else source
            NodeType.OUTPUT -> output
            NodeType.PENDAR -> pendar
            else -> effectLabel(type)
        }
    }
    val active = enabled && !state.preview && !state.unresolved
    val close = { selected = null }
    BackHandler(state.preview) { vm.cancelPreview() }
    BackHandler(node != null, onBack = close)
    fun add(edge: EdgeSpec?) {
        if (!active) return
        cable = edge?.let { intArrayOf(it.from, it.to, it.slot) }
        adding = true
    }
    val select: (Int) -> Unit = { id ->
        if (active) {
            val end = graph.nodes.single { it.id == id }.type
            if (end == NodeType.OUTPUT || end == NodeType.SOURCE) add(graph.edges.firstOrNull { it.from == id || it.to == id })
            else selected = id
        }
    }
    val connect: (Int, Int, Int) -> Unit = { from, to, slot ->
        if (active) vm.edit { it.copy(graph = graph.copy(edges = graph.edges + EdgeSpec(from, to, slot)), edited = true) }
    }
    val disconnect: (EdgeSpec) -> Unit = { edge ->
        if (active) vm.edit { it.copy(graph = graph.copy(edges = graph.edges - edge), edited = true) }
    }
    val presetBar: @Composable () -> Unit = {
            FilterChip(myPresets, { myPresets = true }, label = { Text(stringResource(R.string.editor_saved)) },
                enabled = active && doc.complete)
            EffectPresets.all.sortedBy { when (it.id) { "pendar" -> 0; "natural" -> 1; else -> 2 } }.forEach { p ->
                FilterChip(doc.preset == p.id && !doc.edited, {
                    close()
                    vm.selectPreset(p.id)
                }, label = { Text(stringResource(if (p.id == "asli") R.string.editor_none else p.nameRes)) },
                    enabled = enabled && !state.unresolved && doc.complete)
            }
    }
    Column(modifier) {
        if (!short || node == null || !active) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state.preview) {
                Text(stringResource(R.string.editor_preview))
                Button(onClick = vm::applyPreview, enabled = enabled) { Text(stringResource(R.string.editor_apply)) }
                TextButton(onClick = vm::cancelPreview, enabled = enabled) { Text(stringResource(R.string.editor_cancel)) }
            } else if (state.unresolved) {
                if (doc.cleanup != null) TextButton(onClick = vm::retryModel, enabled = enabled) {
                    Text(stringResource(R.string.models_action_retry) + " · " + doc.cleanup.model)
                }
                TextButton(onClick = { vm.setNoiseReduction(true) }, enabled = enabled) { Text(stringResource(R.string.editor_nr_use)) }
                TextButton(onClick = { vm.setNoiseReduction(false) }, enabled = enabled) { Text(stringResource(R.string.editor_nr_off)) }
            } else {
                for (list in listOf(false, true)) FilterChip(doc.listMode == list, { vm.setListMode(list) },
                    label = { Text(stringResource(if (list) R.string.editor_list else R.string.editor_canvas)) }, enabled = active)
                FilledTonalButton(onClick = { add(graph.edges.firstOrNull { e ->
                    graph.nodes.any { it.id == e.to && it.type == NodeType.OUTPUT }
                }) }, enabled = active, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text("+ " + stringResource(R.string.editor_add))
                }
                if (short && doc.complete) presetBar()
                TextButton(onClick = { vm.edit { it.copy(positions = emptyMap()) } }, enabled = active) {
                    Text(stringResource(R.string.editor_tidy))
                }
                if (!doc.complete) TextButton(onClick = vm::recover) { Text(stringResource(R.string.editor_restore)) }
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
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                holder.SaveableStateProvider(doc.listMode) {
                    if (doc.listMode) {
                        GraphList(graph, selected, label, select, connect, disconnect, ::add, Modifier.fillMaxSize())
                    } else GraphCanvas(graph, doc.positions, selected, horizontal, label, select, { id, point ->
                        if (active) vm.edit {
                            it.copy(positions = autoGraphPositions(graph, horizontal) + doc.positions + (id to point))
                        }
                    }, connect, disconnect, ::add, Modifier.fillMaxSize())
                }
                if (node != null && !wide && active) {
                    EffectPanel(doc, node, vm, close,
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(if (short) 1f else .84f), compact = short)
                }
            }
            if (node != null && wide && active) {
                EffectPanel(doc, node, vm, close, Modifier.width(286.dp).fillMaxHeight(), compact = short)
            }
        }
        if (!short && active && doc.complete && graph.nodes.size == 2 && !doc.listMode && doc.cleanup == null) {
            Text(stringResource(R.string.editor_first_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
        }
        if (!short) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            presetBar()
        }
    }
    if (myPresets) PresetDialog(vm) { myPresets = false; close() }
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
private fun PresetDialog(vm: ProjectViewModel, close: () -> Unit) {
    val presets by vm.presets.collectAsStateWithLifecycle(emptyList())
    var name by rememberSaveable { mutableStateOf("") }
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    var organize by rememberSaveable { mutableStateOf<String?>(null) }
    var copy by rememberSaveable { mutableStateOf(false) }
    var target by rememberSaveable { mutableStateOf("") }
    var replace by rememberSaveable { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.editor_saved)) }, text = {
        LazyColumn {
            item {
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
