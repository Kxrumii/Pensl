package id.voca.audio.ui.project.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.ui.project.ProjectViewModel
import id.voca.engine.NodeSpec
import id.voca.engine.NodeType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Kurva Gerak pertama, terpusat pada setelan bawaan Pendar. */
internal object PendarMotionV1 {
    val drift = NodeType.PENDAR.params.indexOfFirst { it.name == "drift" }
    val width = NodeType.PENDAR.params.indexOfFirst { it.name == "width" }

    fun estimate(node: NodeSpec): Float = ((node.params[drift] - 0.45f) / 0.8f + 0.5f).coerceIn(0f, 1f)

    fun amount(node: NodeSpec): Float? {
        val estimate = estimate(node)
        return estimate.takeIf {
            abs(driftAt(estimate) - node.params[drift]) < 0.0001f &&
                abs(widthAt(estimate) - node.params[width]) < 0.0001f
        }
    }

    fun driftAt(amount: Float): Float = 0.45f + 0.8f * (amount.coerceIn(0f, 1f) - 0.5f)

    fun widthAt(amount: Float): Float = 0.7f + 0.6f * (amount.coerceIn(0f, 1f) - 0.5f)

    fun apply(node: NodeSpec, amount: Float): NodeSpec = node.copy(params = node.params.copyOf().apply {
        this[drift] = driftAt(amount)
        this[width] = widthAt(amount)
    })
}

@Composable
internal fun PendarMacro(node: NodeSpec, vm: ProjectViewModel) {
    val macro = PendarMotionV1
    val nominal = macro.amount(node)
    val initial = nominal ?: macro.estimate(node)
    var draft by remember(node.id, node.params[macro.drift], node.params[macro.width]) { mutableStateOf<Float?>(null) }
    val position = draft ?: initial
    val shown = draft ?: nominal
    val name = stringResource(R.string.pendar_motion)
    val value = if (shown == null) stringResource(R.string.pendar_motion_custom)
    else stringResource(R.string.graph_zoom_percent, (shown * 100f).roundToInt())
    val wider = stringResource(R.string.pendar_motion_increase)
    val narrower = stringResource(R.string.pendar_motion_decrease)
    val colors = MaterialTheme.colorScheme

    fun live(amount: Float) {
        val clamped = amount.coerceIn(0f, 1f)
        draft = clamped
        vm.live(node.id, macro.drift, macro.driftAt(clamped))
        vm.live(node.id, macro.width, macro.widthAt(clamped))
    }

    fun finish() {
        val amount = draft ?: return
        vm.edit { doc ->
            val before = doc.graph.nodes.firstOrNull { it.id == node.id && it.type == NodeType.PENDAR }
            val after = before?.let { macro.apply(it, amount) }
            if (after == null || before == after) doc else doc.change(node.id) { after }
        }
        draft = null
    }

    fun adjust(amount: Float): Boolean {
        live(amount)
        finish()
        return true
    }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceVariant,
        contentColor = colors.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Canvas(
                Modifier
                    .size(62.dp)
                    .semantics {
                        contentDescription = name
                        stateDescription = value
                        progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..1f)
                        setProgress { adjust(it) }
                        customActions = listOf(
                            CustomAccessibilityAction(wider) { adjust(position + 0.1f) },
                            CustomAccessibilityAction(narrower) { adjust(position - 0.1f) },
                        )
                    }
                    .pointerInput(node.id, node.params[macro.drift], node.params[macro.width]) {
                        detectVerticalDragGestures(onDragEnd = ::finish, onDragCancel = ::finish) { change, delta ->
                            change.consume()
                            live((draft ?: initial) - delta / 150.dp.toPx())
                        }
                    }
                    .padding(6.dp),
            ) {
                val line = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                drawArc(colors.outline, 135f, 270f, false, style = line)
                if (shown != null) {
                    val sweep = 270f * shown
                    drawArc(colors.primary, 135f, sweep, false, style = line)
                    val angle = (135f + sweep) * PI / 180.0
                    val unit = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                    drawLine(colors.primary, center + unit * size.width * 0.13f, center + unit * size.width * 0.33f,
                        3.dp.toPx(), StrokeCap.Round)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text(value, style = MaterialTheme.typography.labelLarge, color = colors.primary)
                Text(stringResource(R.string.pendar_motion_description), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
