package id.voca.audio.ui.project.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.project.ProjectDocument
import id.voca.audio.ui.components.CompactInputDialog
import id.voca.audio.ui.project.ProjectViewModel
import id.voca.engine.*
import kotlin.math.*
import java.util.Locale

internal val heavyEffects = setOf(NodeType.PITCH_HQ, NodeType.SHIMMER)

internal fun effectLabel(type: NodeType) = when (type) {
    NodeType.HPF, NodeType.EQ3, NodeType.EQ5 -> type.name
    NodeType.PITCH_HQ -> "Pitch HQ"
    NodeType.DEESSER -> "De-esser"
    NodeType.BITCRUSHER -> "Bitcrusher"
    NodeType.NOISE_REDUCTION -> "Noise Reduction"
    else -> type.name.lowercase().replaceFirstChar { it.uppercase() }
}

private fun formatRaw(value: Float) = String.format(Locale.ROOT, "%.4f", value).trimEnd('0').trimEnd('.')

@OptIn(ExperimentalLayoutApi::class)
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
    val haptic = LocalHapticFeedback.current
    val name = paramLabelRes(def.name)?.let { stringResource(it) }
        ?: def.name.replace(Regex("([a-z])([A-Z])"), "$1 $2").replaceFirstChar { it.uppercase() }
    val secondUnit = stringResource(R.string.editor_unit_sec)
    val panCenter = stringResource(R.string.editor_pan_center)
    val panLeft = stringResource(R.string.editor_pan_left)
    val panRight = stringResource(R.string.editor_pan_right)
    val actual = node.params[index]
    var value by remember(node.id, index, actual) { mutableFloatStateOf(actual) }
    var input by rememberSaveable(node.id, index) { mutableStateOf<String?>(null) }
    val discrete = def.name in setOf("direction", "interval", "algorithm", "pingPong", "mode", "bits", "voices", "holdOnly", "type", "shape")
    val optionRes = paramOptionLabelsRes(def.name)
    val range = def.min..def.max
    fun adjust(v: Float) = (if (discrete) round(v) else v).coerceIn(range)
    fun live(v: Float) {
        value = adjust(v)
        vm.live(node.id, index, value)
    }
    fun finish() = vm.finishGesture(node.id, index, value)
    val ink = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant
    val display = if (optionRes != null) {
        val idx = value.roundToInt().coerceIn(0, optionRes.lastIndex)
        stringResource(optionRes[idx])
    } else {
        formatParamValue(def.name, value, secondUnit, panCenter, panLeft, panRight)
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (knob) {
            Canvas(
                Modifier
                    .size(if (compact) 48.dp else 64.dp)
                    .padding(6.dp)
                    .semantics {
                        contentDescription = name
                        stateDescription = display
                        progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                        setProgress { live(it); finish(); true }
                    }
                    .pointerInput(node.id, index, def.default) {
                        detectTapGestures(onDoubleTap = {
                            live(def.default)
                            finish()
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        })
                    }
                    .pointerInput(node.id, index, actual) {
                        detectVerticalDragGestures(
                            onDragEnd = ::finish, onDragCancel = ::finish,
                        ) { change, delta ->
                            change.consume()
                            live(value - delta / 160.dp.toPx() * (def.max - def.min))
                        }
                    },
            ) {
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
        Row(
            Modifier.fillMaxWidth().clickable(enabled = optionRes == null) { input = formatRaw(value) }.heightIn(min = if (knob) 38.dp else 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (!knob) Text(name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Column(if (knob) Modifier.fillMaxWidth() else Modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                if (knob) Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                Text(display, color = ink, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (!knob) {
            if (optionRes != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    optionRes.forEachIndexed { idx, resId ->
                        FilterChip(
                            selected = value.roundToInt() == idx,
                            onClick = {
                                live(idx.toFloat())
                                finish()
                            },
                            label = { Text(stringResource(resId)) },
                        )
                    }
                }
            } else {
                Slider(
                    value, ::live, Modifier.semantics { contentDescription = name },
                    valueRange = range, onValueChangeFinished = ::finish,
                    steps = if (discrete) (def.max - def.min).toInt() - 1 else 0,
                )
            }
        }
    }
    input?.let { text ->
        val parsed = text.replace(',', '.').toFloatOrNull()?.takeIf { it in range }
        CompactInputDialog(
            title = name,
            value = text,
            onValueChange = { input = it },
            label = name,
            confirmLabel = stringResource(R.string.editor_apply),
            dismissLabel = stringResource(R.string.editor_cancel),
            confirmEnabled = parsed != null,
            isError = parsed == null,
            supportingText = stringResource(R.string.editor_parameter, formatRaw(def.min), formatRaw(def.max)),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            onConfirm = { live(parsed!!); finish(); input = null },
            onDismiss = { input = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EffectPanel(
    doc: ProjectDocument,
    node: NodeSpec,
    vm: ProjectViewModel,
    close: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    expanded: Boolean = false,
    showExpandToggle: Boolean = false,
    onToggleExpand: () -> Unit = {},
) {
    var detail by rememberSaveable(node.id) { mutableStateOf(false) }
    var delete by rememberSaveable(node.id) { mutableStateOf(false) }
    val name = effectLabel(node.type)
    val canMoveUp = remember(doc, node.id) { canShiftNode(doc, node.id, true) }
    val canMoveDown = remember(doc, node.id) { canShiftNode(doc, node.id, false) }
    Surface(modifier, tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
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
            if (node.type in heavyEffects && doc.graph.nodes.count { !it.bypass && it.type in heavyEffects } >= 2) {
                Text(stringResource(R.string.editor_heavy), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error)
            }
            val quick = quickKnobs(node.type)
            val quickModes = quickModeParams(node.type)
            if (!detail) {
                Row(Modifier.fillMaxWidth()) {
                    quick.forEach { i -> key(i) { Parameter(vm, node, i, true, Modifier.weight(1f), compact) } }
                }
                if (quickModes.isNotEmpty()) {
                    QuickModeRow(vm, node, quickModes)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(detail, {
                    detail = !detail
                    if (detail && showExpandToggle && !expanded) onToggleExpand()
                }, label = { Text(stringResource(R.string.editor_detail)) })
                FilterChip(node.bypass, { vm.edit { it.change(node.id) { n -> n.copy(bypass = !n.bypass) } } },
                    label = { Text(stringResource(R.string.editor_bypass)) })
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
                TextButton(onClick = { vm.edit { it.shift(node.id, true) } }, enabled = canMoveUp) {
                    Text(stringResource(R.string.editor_up))
                }
                TextButton(onClick = { vm.edit { it.shift(node.id, false) } }, enabled = canMoveDown) {
                    Text(stringResource(R.string.editor_down))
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

private fun quickKnobs(type: NodeType): List<Int> = when (type) {
    NodeType.SHIMMER -> listOf(3, 1, 5) // amount, decayS, mix
    NodeType.PITCH, NodeType.PITCH_HQ -> listOf(0, 1, 2) // semitones, cents, mix
    NodeType.FILTER -> listOf(1, 2, 3) // cutoffHz, q, lfoRateHz
    NodeType.SATURATION -> listOf(0, 1, 3) // driveDb, toneHz, mix
    else -> type.params.indices.take(3)
}

private fun quickModeParams(type: NodeType): List<Int> = when (type) {
    NodeType.SHIMMER -> listOfNotNull(type.params.indexOfFirst { it.name == "direction" }.takeIf { it >= 0 })
    NodeType.FILTER -> listOfNotNull(type.params.indexOfFirst { it.name == "mode" }.takeIf { it >= 0 })
    NodeType.SATURATION -> listOfNotNull(type.params.indexOfFirst { it.name == "type" }.takeIf { it >= 0 })
    NodeType.DELAY -> listOfNotNull(type.params.indexOfFirst { it.name == "pingPong" }.takeIf { it >= 0 })
    else -> emptyList()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickModeRow(
    vm: ProjectViewModel,
    node: NodeSpec,
    indices: List<Int>,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        indices.forEach { index ->
            val def = node.type.params[index]
            val optionRes = paramOptionLabelsRes(def.name) ?: return@forEach
            val label = paramLabelRes(def.name)?.let { stringResource(it) } ?: def.name
            val current = node.params[index].roundToInt()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    optionRes.forEachIndexed { optIdx, resId ->
                        FilterChip(
                            selected = current == optIdx,
                            onClick = {
                                vm.live(node.id, index, optIdx.toFloat())
                                vm.finishGesture(node.id, index, optIdx.toFloat())
                            },
                            label = { Text(stringResource(resId)) },
                        )
                    }
                }
            }
        }
    }
}
