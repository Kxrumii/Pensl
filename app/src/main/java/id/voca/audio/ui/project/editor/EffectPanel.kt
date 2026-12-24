package id.voca.audio.ui.project.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.project.ProjectDocument
import id.voca.audio.ui.project.ProjectViewModel
import id.voca.engine.*
import kotlin.math.*
import java.util.Locale

internal val heavyEffects = setOf(NodeType.PITCH_HQ, NodeType.SHIMMER, NodeType.PENDAR)

internal fun effectLabel(type: NodeType) = when (type) {
    NodeType.HPF, NodeType.EQ3, NodeType.EQ5 -> type.name
    NodeType.PITCH_HQ -> "Pitch HQ"
    NodeType.DEESSER -> "De-esser"
    NodeType.BITCRUSHER -> "Bitcrusher"
    else -> type.name.lowercase().replaceFirstChar { it.uppercase() }
}

private fun format(value: Float) = String.format(Locale.ROOT, "%.4f", value).trimEnd('0').trimEnd('.')

@Composable
private fun Parameter(
    vm: ProjectViewModel,
    node: NodeSpec,
    index: Int,
    knob: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val def = node.type.params[index]
    val name = when (def.name) {
        "shimmer" -> stringResource(R.string.editor_shimmer)
        "tail" -> stringResource(R.string.editor_tail)
        "mix" -> stringResource(R.string.editor_mix)
        else -> def.name.replace(Regex("([a-z])([A-Z])"), "$1 $2").replaceFirstChar { it.uppercase() }
    }
    val actual = node.params[index]
    var value by remember(node.id, index, actual) { mutableFloatStateOf(actual) }
    var input by rememberSaveable(node.id, index) { mutableStateOf<String?>(null) }
    val discrete = def.name in setOf("direction", "interval", "algorithm", "pingPong", "mode", "bits", "voices", "holdOnly")
    val range = def.min..def.max
    fun adjust(v: Float) = (if (discrete) round(v) else v).coerceIn(range)
    fun live(v: Float) {
        value = adjust(v)
        vm.live(node.id, index, value)
    }
    fun finish() = vm.finishGesture(node.id, index, value)
    val ink = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant
    val display = format(value)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (knob) {
            Canvas(Modifier.size(if (compact) 48.dp else 68.dp).padding(6.dp).semantics {
                contentDescription = name
                stateDescription = display
                progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                setProgress { live(it); finish(); true }
            }.pointerInput(node.id, index, actual) {
                detectVerticalDragGestures(
                    onDragEnd = ::finish, onDragCancel = ::finish,
                ) { change, delta ->
                    change.consume()
                    live(value - delta / 160.dp.toPx() * (def.max - def.min))
                }
            }) {
                val sweep = 270f * (value - def.min) / (def.max - def.min)
                val line = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                drawArc(track, 135f, 270f, false, style = line)
                drawArc(ink, 135f, sweep, false, style = line)
                val angle = (135f + sweep) * PI / 180.0
                val unit = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                drawLine(ink, center + unit * size.width * .14f, center + unit * size.width * .36f,
                    3.dp.toPx(), StrokeCap.Round)
            }
        }
        Row(Modifier.fillMaxWidth().clickable { input = display }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            if (!knob) Text(name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Column(if (knob) Modifier.fillMaxWidth() else Modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                if (knob) Text(name, style = MaterialTheme.typography.labelMedium)
                Text(display, color = ink, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (!knob) Slider(value, ::live, Modifier.semantics { contentDescription = name },
            valueRange = range, onValueChangeFinished = ::finish,
            steps = if (discrete) (def.max - def.min).toInt() - 1 else 0)
    }
    input?.let { text ->
        val parsed = text.replace(',', '.').toFloatOrNull()?.takeIf { it in range }
        AlertDialog(onDismissRequest = { input = null }, title = { Text(name) }, text = {
            OutlinedTextField(text, { input = it }, singleLine = true, isError = parsed == null,
                supportingText = { Text(stringResource(R.string.editor_parameter, format(def.min), format(def.max))) })
        }, confirmButton = {
            TextButton(enabled = parsed != null, onClick = { live(parsed!!); finish(); input = null }) {
                Text(stringResource(R.string.editor_apply))
            }
        }, dismissButton = {
            TextButton(onClick = { input = null }) { Text(stringResource(R.string.editor_cancel)) }
        })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EffectPanel(
    doc: ProjectDocument, node: NodeSpec, vm: ProjectViewModel, close: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false,
) {
    var detail by rememberSaveable(node.id) { mutableStateOf(false) }
    var delete by rememberSaveable(node.id) { mutableStateOf(false) }
    val name = if (node.type == NodeType.PENDAR) stringResource(R.string.effect_preset_glow) else effectLabel(node.type)
    Surface(modifier, tonalElevation = 3.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = close) { Text(stringResource(R.string.editor_close)) }
            }
            if (node.type in heavyEffects && doc.graph.nodes.count { !it.bypass && it.type in heavyEffects } >= 2) {
                Text(stringResource(R.string.editor_heavy), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error)
            }
            val quick = if (node.type == NodeType.PENDAR) listOf(6, 2, 5) else node.params.indices.take(3)
            if (!detail) Row(Modifier.fillMaxWidth()) {
                quick.forEach { i -> key(i) { Parameter(vm, node, i, true, Modifier.weight(1f), compact) } }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(detail, { detail = !detail }, label = { Text(stringResource(R.string.editor_detail)) })
                FilterChip(node.bypass, { vm.edit { it.change(node.id) { n -> n.copy(bypass = !n.bypass) } } },
                    label = { Text(stringResource(R.string.editor_bypass)) })
            }
            if (node.type == NodeType.PENDAR) {
                Text(stringResource(R.string.editor_glow_tip), style = MaterialTheme.typography.bodySmall)
                PendarMacro(node, vm)
            }
            if (detail) node.params.indices.forEach { i -> key(i) { Parameter(vm, node, i, false) } }
            FlowRow {
                TextButton(onClick = { vm.edit { it.change(node.id) { n -> n.copy(params = n.type.defaults()) } } }) {
                    Text(stringResource(R.string.editor_reset))
                }
                val out = doc.graph.edges.singleOrNull { it.from == node.id }
                TextButton(onClick = { vm.edit { it.insert(out, node.type, duplicate = node) } }) {
                    Text(stringResource(R.string.editor_duplicate))
                }
                for (up in listOf(true, false)) {
                    TextButton(onClick = { vm.edit { it.shift(node.id, up) } },
                        enabled = runCatching { doc.shift(node.id, up) }.isSuccess) {
                        Text(stringResource(if (up) R.string.editor_up else R.string.editor_down))
                    }
                }
                TextButton(onClick = { delete = true }) {
                    Text(stringResource(R.string.editor_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (delete) AlertDialog(onDismissRequest = { delete = false }, title = {
        Text(stringResource(R.string.editor_delete_prompt, name))
    }, text = {
        doc.graph.edges.filter { it.from == node.id || it.to == node.id }.let { edges ->
            Text(edges.joinToString("\n") { edge ->
                fun label(id: Int) = effectLabel(doc.graph.nodes.single { it.id == id }.type)
                "${label(edge.from)} → ${label(edge.to)}"
            })
        }
    }, confirmButton = {
        TextButton(onClick = { vm.edit { it.remove(node.id) }; close() }) { Text(stringResource(R.string.editor_delete)) }
    }, dismissButton = {
        TextButton(onClick = { delete = false }) { Text(stringResource(R.string.editor_cancel)) }
    })
}
