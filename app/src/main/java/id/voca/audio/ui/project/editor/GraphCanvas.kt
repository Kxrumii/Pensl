package id.voca.audio.ui.project.editor

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.voca.audio.R
import id.voca.audio.core.project.ProjectDocument
import id.voca.audio.ui.theme.ArchitectsDaughter
import id.voca.audio.ui.theme.VocaTokens
import id.voca.audio.ui.theme.drawSketchCircle
import id.voca.audio.ui.theme.drawSketchHatch
import id.voca.audio.ui.theme.drawSketchRect
import id.voca.audio.ui.theme.sketchBorder
import id.voca.audio.ui.theme.sketchCableJitter
import id.voca.engine.EdgeSpec
import id.voca.engine.GraphError
import id.voca.engine.GraphSpec
import id.voca.engine.NodeSpec
import id.voca.engine.NodeType
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.withTimeoutOrNull

private data class Port(val node: Int, val slot: Int?, val position: Offset)
private data class ConnectionPreview(val from: Int, val pointer: Offset)
private data class CanvasNode(val spec: NodeSpec, val center: Offset, val card: Size)
private data class CanvasScene(val nodes: List<CanvasNode>, val ports: List<Port>, val cables: Map<EdgeSpec, Cable>)
private data class CableCurve(val start: Offset, val first: Offset, val second: Offset, val end: Offset) {
    fun at(t: Float): Offset {
        val u = 1f - t
        return start * (u * u * u) + first * (3f * u * u * t) + second * (3f * u * t * t) + end * (t * t * t)
    }
}

private data class Cable(val curves: List<CableCurve>) {
    fun midpoint(): Offset = curves[curves.size / 2].at(0.5f)
}

private val AutoFitViewport = GraphViewport(Offset.Zero, 0f)
private val NoEdgePan = EdgePanVelocity(Offset.Zero, 0f, 0f, 0f, 0f)
private val DashedBorder = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

private val ViewportSaver = listSaver<GraphViewport, Float>(
    save = { listOf(it.center.x, it.center.y, it.scale) },
    restore = { GraphViewport(Offset(it[0], it[1]), it[2]) },
)

@Composable
fun GraphCanvas(
    graph: GraphSpec,
    positions: Map<Int, Offset>,
    selected: Int?,
    horizontal: Boolean,
    label: (NodeType) -> String,
    onSelect: (Int) -> Unit,
    onMove: (Int, Offset) -> Unit,
    onConnect: (Int, Int, Int) -> Unit,
    onDisconnect: (EdgeSpec) -> Unit,
    onInsert: (EdgeSpec) -> Unit,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    overlayTopEnd: @Composable BoxScope.() -> Unit = {},
    overlayBottomEnd: @Composable BoxScope.() -> Unit = {},
) {
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val dark = VocaTokens.extras.dark
    val colors = MaterialTheme.colorScheme
    val names = graphNodeNames(graph, label)
    val textMeasurer = rememberTextMeasurer(cacheSize = 128)
    val automatic = remember(graph, horizontal) { autoGraphPositions(graph, horizontal) }
    val layout = remember(automatic, positions) { automatic + positions }
    var viewSize by remember { mutableStateOf(Size.Zero) }
    var savedView by rememberSaveable(stateSaver = ViewportSaver) { mutableStateOf(AutoFitViewport) }
    val view = savedView.takeUnless { it == AutoFitViewport } ?: fitGraph(graph, layout, horizontal, viewSize)
    var previousLayout by remember { mutableStateOf(layout) }
    var previousSize by remember { mutableStateOf(Size.Zero) }
    var previousDirection by rememberSaveable { mutableStateOf(horizontal) }
    var move by remember { mutableStateOf<Pair<Int, Offset>?>(null) }
    var liftedNodeId by remember { mutableStateOf<Int?>(null) }
    var connection by remember { mutableStateOf<ConnectionPreview?>(null) }
    var dragPointerDp by remember { mutableStateOf<Offset?>(null) }
    var dragGrabOffsetWorld by remember { mutableStateOf(Offset.Zero) }
    var activeAutoPan by remember { mutableStateOf(NoEdgePan) }
    var armed by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var menu by remember { mutableStateOf<Pair<EdgeSpec, Offset>?>(null) }

    // Retain the selected card or the nearest signal node when the layout changes direction.
    LaunchedEffect(horizontal, layout, viewSize) {
        if (viewSize.width > 0f && viewSize.height > 0f) {
            val retainedView = savedView.takeUnless { it == AutoFitViewport }
            if (retainedView != null) {
                if (previousDirection != horizontal) {
                    val anchor = selected ?: previousLayout.minByOrNull { (_, point) ->
                        (point - retainedView.center).getDistanceSquared()
                    }?.key
                    val oldFocus = anchor?.let(previousLayout::get)
                    val newFocus = anchor?.let(layout::get)
                    if (newFocus != null) {
                        val center = if (oldFocus == null || previousSize == Size.Zero) newFocus
                        else retainedView.center + newFocus - oldFocus
                        savedView = retainedView.copy(center = center)
                    }
                }
                if (previousSize != viewSize || previousDirection != horizontal) {
                    val focus = selected?.let(layout::get)
                    if (focus != null) {
                        val screen = savedView.toScreen(focus, viewSize)
                        if (screen.x !in 0f..viewSize.width || screen.y !in 0f..viewSize.height) {
                            savedView = savedView.copy(center = focus)
                        }
                    }
                }
            }
            previousLayout = layout
            previousSize = viewSize
            previousDirection = horizontal
        }
    }
    LaunchedEffect(graph.nodes) {
        if (armed != null && graph.nodes.none { it.id == armed }) armed = null
    }
    LaunchedEffect(selected) {
        val targetId = selected ?: return@LaunchedEffect
        val targetPos = layout[targetId] ?: return@LaunchedEffect
        if (viewSize.width > 0f && viewSize.height > 0f && view.scale < 0.72f) {
            val nextScale = view.scale.coerceAtLeast(0.85f)
            val verticalBias = if (!wide) viewSize.height * 0.22f / nextScale else 0f
            savedView = GraphViewport(targetPos + Offset(0f, verticalBias), nextScale)
        }
    }

    val livePositions = move?.let { layout + it } ?: layout
    val scene = remember(graph, horizontal, livePositions) { createScene(graph, livePositions, horizontal) }
    val currentScene by rememberUpdatedState(scene)
    val currentView by rememberUpdatedState(view)
    val currentViewSize by rememberUpdatedState(viewSize)
    val currentGraph by rememberUpdatedState(graph)
    val selectNode by rememberUpdatedState(onSelect)
    val moveNode by rememberUpdatedState(onMove)
    val connectNodes by rememberUpdatedState(onConnect)
    val currentDragPointer by rememberUpdatedState(dragPointerDp)
    val currentGrabOffset by rememberUpdatedState(dragGrabOffsetWorld)
    val currentLiftedId by rememberUpdatedState(liftedNodeId)
    val currentConnection by rememberUpdatedState(connection)
    val disconnect = menu?.takeIf { it.first in graph.edges }

    // Edge auto-pan saat menyeret node maupun kabel mendekati tepi layar.
    val isDraggingNodeOrWire = liftedNodeId != null || connection != null
    LaunchedEffect(isDraggingNodeOrWire) {
        if (!isDraggingNodeOrWire) {
            activeAutoPan = NoEdgePan
            return@LaunchedEffect
        }
        var lastFrameNs = 0L
        var edgeEnterNs = 0L
        try {
            while (true) {
                val frameNs = withFrameNanos { it }
                val dt = if (lastFrameNs == 0L) 0f else ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrameNs = frameNs
                val ptr = currentDragPointer ?: continue
                val sizeNow = currentViewSize
                val pan = computeEdgeAutoPan(ptr, sizeNow)
                if (!pan.active) {
                    edgeEnterNs = 0L
                    activeAutoPan = NoEdgePan
                    continue
                }
                if (edgeEnterNs == 0L) edgeEnterNs = frameNs
                val elapsedMs = (frameNs - edgeEnterNs) / 1_000_000L
                activeAutoPan = pan
                if (elapsedMs < AUTO_PAN_GRACE_MS || dt <= 0f) continue
                val viewNow = currentView
                val nextView = viewNow.copy(center = viewNow.center + pan.velocityDpPerSec * (dt / viewNow.scale))
                savedView = nextView
                val world = nextView.toWorld(ptr, sizeNow)
                val lifted = currentLiftedId
                val wire = currentConnection
                if (lifted != null) {
                    move = lifted to snapGraphPosition(world + currentGrabOffset)
                } else if (wire != null) {
                    connection = ConnectionPreview(wire.from, world)
                }
            }
        } finally {
            activeAutoPan = NoEdgePan
        }
    }

    fun connect(from: Int, port: Port) {
        val slot = port.slot ?: return
        val invalid = graphConnectionProblem(currentGraph, from, port.node, slot)
        if (invalid == null) {
            armed = null
            error = null
            connectNodes(from, port.node, slot)
        } else {
            error = connectionMessage(invalid)
        }
    }

    val bypassed = stringResource(R.string.graph_bypassed)
    val detached = stringResource(R.string.graph_disconnected)
    val active = connection?.from ?: armed
    val occupiedSlots = remember(graph.edges) { graph.edges.map { it.to to it.slot }.toSet() }
    val feedingNodes = remember(graph.edges) { graph.edges.map { it.from }.toSet() }
    val mixNodes = remember(graph.nodes) {
        graph.nodes.filter { it.type == NodeType.MIX }.map { it.id }.toSet()
    }
    val attached = remember(graph.edges) { graph.edges.flatMap { listOf(it.from, it.to) }.toSet() }
    val validInputs = remember(graph, active) {
        if (active == null) emptySet() else scene.ports.mapNotNull { port ->
            val slot = port.slot
            if (slot != null && graphConnectionProblem(graph, active, port.node, slot) == null) port.node to slot else null
        }.toSet()
    }
    val zoomIn = { savedView = view.transform(viewSize.center, Offset.Zero, 1.25f, viewSize) }
    val zoomOut = { savedView = view.transform(viewSize.center, Offset.Zero, 1f / 1.25f, viewSize) }
    val fit = { savedView = AutoFitViewport }
    val focus = selected?.let { layout[it] }
    val percentage = stringResource(R.string.graph_zoom_percent, (view.scale * 100f).roundToInt())

    Box(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .sketchBorder(colors.outline.copy(alpha = 0.65f), dark, strokeWidth = 1.25.dp, cornerRadius = 8.dp, seed = 91)
            .clipToBounds()
            .onSizeChanged { viewSize = Size(it.width / density, it.height / density) }
            .pointerInput(horizontal, density) {
                var lastTapTimeMs = 0L
                var lastTapPoint = Offset.Zero
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = down.position / density
                    val downTimeMs = SystemClock.uptimeMillis()
                    val initialView = currentView
                    val initialScene = currentScene
                    val startWorld = initialView.toWorld(start, currentViewSize)
                    val originPort = initialScene.hitPort(startWorld, initialView.scale, prioritizeInput = armed != null)
                    val handle = if (originPort == null) {
                        initialScene.nodes.lastOrNull {
                            hitNodeHandleScreen(it.center, it.card, initialView, currentViewSize, start)
                        }
                    } else null
                    val bodyHit = if (originPort == null && handle == null) {
                        initialScene.nodes
                            .mapNotNull { node ->
                                hitNodeBodyScreen(node.center, node.card, initialView, currentViewSize, start)?.let { node to it }
                            }
                            .minByOrNull { it.second }?.first
                    } else null

                    var previous = start
                    var gestureView = initialView
                    var dragging = false
                    var transforming = false
                    var draggedNode: CanvasNode? = null
                    var lastPoint = start

                    try {
                        // Bila jari mendarat di badan node (bukan handle/port), tunggu HOLD_TO_DRAG_MS sebelum
                        // mengaktifkan drag node; geser cepat sebelum batas waktu tetap menggeser canvas (pan).
                        var releasedDuringHold = false
                        var startPanFromHold = false
                        if (bodyHit != null) {
                            while (true) {
                                val remaining = HOLD_TO_DRAG_MS - (SystemClock.uptimeMillis() - downTimeMs)
                                if (remaining <= 0L) {
                                    draggedNode = bodyHit
                                    liftedNodeId = bodyHit.spec.id
                                    dragGrabOffsetWorld = bodyHit.center - currentView.toWorld(lastPoint, currentViewSize)
                                    dragPointerDp = lastPoint
                                    move = bodyHit.spec.id to bodyHit.center
                                    savedView = currentView
                                    dragging = true
                                    error = null
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    break
                                }
                                val event = withTimeoutOrNull(remaining) { awaitPointerEvent() }
                                if (event == null) {
                                    draggedNode = bodyHit
                                    liftedNodeId = bodyHit.spec.id
                                    dragGrabOffsetWorld = bodyHit.center - currentView.toWorld(lastPoint, currentViewSize)
                                    dragPointerDp = lastPoint
                                    move = bodyHit.spec.id to bodyHit.center
                                    savedView = currentView
                                    dragging = true
                                    error = null
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    break
                                }
                                if (event.changes.count { it.pressed } > 1) {
                                    transforming = true
                                    event.changes.forEach { it.consume() }
                                    break
                                }
                                val change = event.changes.firstOrNull { it.id == down.id } ?: run {
                                    releasedDuringHold = true
                                    break
                                }
                                val point = change.position / density
                                lastPoint = point
                                if (!change.pressed) {
                                    releasedDuringHold = true
                                    change.consume()
                                    break
                                }
                                if ((point - start).getDistance() * density >= viewConfiguration.touchSlop) {
                                    startPanFromHold = true
                                    dragging = true
                                    error = null
                                    gestureView = gestureView.transform(previous, point - previous, 1f, currentViewSize)
                                    savedView = gestureView
                                    previous = point
                                    change.consume()
                                    break
                                }
                            }
                        }

                        if (!releasedDuringHold) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val point = change.position / density
                                lastPoint = point
                                if (event.changes.count { it.pressed } > 1) {
                                    transforming = true
                                    move = null
                                    draggedNode = null
                                    liftedNodeId = null
                                    dragPointerDp = null
                                    connection = null
                                    val focusPoint = event.calculateCentroid(useCurrent = false) / density
                                    if (focusPoint.x.isFinite() && focusPoint.y.isFinite()) {
                                        gestureView = gestureView.transform(
                                            focusPoint, event.calculatePan() / density, event.calculateZoom(), currentViewSize,
                                        )
                                        savedView = gestureView
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (!transforming && change.pressed) {
                                    if (!dragging && (point - start).getDistance() * density >= viewConfiguration.touchSlop) {
                                        dragging = true
                                        error = null
                                        if (handle != null) {
                                            draggedNode = handle
                                            liftedNodeId = handle.spec.id
                                            dragGrabOffsetWorld = handle.center - currentView.toWorld(start, currentViewSize)
                                            dragPointerDp = point
                                            savedView = currentView
                                        }
                                    }
                                    if (dragging) {
                                        val activeNode = draggedNode
                                        when {
                                            originPort != null && originPort.slot == null -> {
                                                dragPointerDp = point
                                                connection = ConnectionPreview(originPort.node, currentView.toWorld(point, currentViewSize))
                                            }
                                            activeNode != null && !startPanFromHold -> {
                                                dragPointerDp = point
                                                move = activeNode.spec.id to snapGraphPosition(
                                                    currentView.toWorld(point, currentViewSize) + dragGrabOffsetWorld,
                                                )
                                            }
                                            else -> {
                                                val base = currentView
                                                gestureView = base.transform(previous, point - previous, 1f, currentViewSize)
                                                savedView = gestureView
                                            }
                                        }
                                        previous = point
                                        change.consume()
                                    }
                                }
                                if (!change.pressed) {
                                    if (!transforming) {
                                        val activeNode = draggedNode
                                        val world = currentView.toWorld(point, currentViewSize)
                                        if (dragging) {
                                            move?.takeIf { activeNode != null && it.second != activeNode.center }?.let { (id, center) ->
                                                moveNode(id, center)
                                            }
                                            connection?.let { preview ->
                                                val port = currentScene.hitPort(world, currentView.scale, inputOnly = true)
                                                if (port == null) {
                                                    error = R.string.graph_connection_port
                                                } else {
                                                    connect(preview.from, port)
                                                }
                                            }
                                        } else {
                                            releasedDuringHold = true
                                        }
                                        change.consume()
                                    }
                                    break
                                }
                            }
                        }

                        if (releasedDuringHold && !transforming && !dragging) {
                            val nowMs = SystemClock.uptimeMillis()
                            val isDoubleTap = nowMs - lastTapTimeMs <= DOUBLE_TAP_TIMEOUT_MS &&
                                (lastPoint - lastTapPoint).getDistance() <= DOUBLE_TAP_SLOP_DP
                            val world = currentView.toWorld(lastPoint, currentViewSize)
                            val port = initialScene.hitPort(world, initialView.scale, prioritizeInput = armed != null)
                            val node = initialScene.nodes
                                .mapNotNull { candidate ->
                                    hitNodeBodyScreen(candidate.center, candidate.card, initialView, currentViewSize, lastPoint)
                                        ?.let { candidate to it }
                                }
                                .minByOrNull { it.second }?.first
                            val edge = initialScene.hitCable(world, initialView.scale)
                            val midpoint = initialScene.cables[edge]?.midpoint()
                            val cableButton = midpoint != null && (world - midpoint).getDistance() * initialView.scale <= 10f

                            if (isDoubleTap && port == null && !cableButton) {
                                lastTapTimeMs = 0L
                                if (node != null) {
                                    savedView = GraphViewport(node.center, currentView.scale.coerceAtLeast(1f))
                                } else {
                                    savedView = AutoFitViewport
                                }
                            } else {
                                lastTapTimeMs = nowMs
                                lastTapPoint = lastPoint
                                when {
                                    edge != null && cableButton && armed == null -> {
                                        if (!ProjectDocument.isLockedNrEdge(edge)) menu = edge to lastPoint
                                    }
                                    port != null && port.slot == null -> {
                                        armed = port.node.takeUnless { it == armed }
                                        error = null
                                    }
                                    port != null && armed != null -> connect(requireNotNull(armed), port)
                                    port != null -> {
                                        val cable = currentGraph.edges.firstOrNull { it.to == port.node && it.slot == port.slot }
                                        if (cable == null) {
                                            error = R.string.graph_choose_output
                                        } else if (!ProjectDocument.isLockedNrEdge(cable)) {
                                            menu = cable to lastPoint
                                        }
                                    }
                                    node != null -> selectNode(node.spec.id)
                                    edge != null -> {
                                        if (!ProjectDocument.isLockedNrEdge(edge)) menu = edge to lastPoint
                                    }
                                    else -> {
                                        armed = null
                                        error = null
                                    }
                                }
                            }
                        }
                    } finally {
                        move = null
                        liftedNodeId = null
                        dragPointerDp = null
                        connection = null
                        activeAutoPan = NoEdgePan
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawGraphGrid(view, viewSize, colors.outline.copy(alpha = 0.24f))
            for ((edge, cable) in scene.cables) {
                val emphasized = selected == edge.from || selected == edge.to
                val color = if (emphasized) colors.secondary else colors.onSurfaceVariant
                drawGraphCable(cable, view, viewSize, color, if (emphasized) 2.5f else 1.85f, dark, edge.from * 17 + edge.to * 31 + edge.slot)
                val midpoint = view.toScreen(cable.midpoint(), viewSize) * density
                if (view.scale >= 0.53f && !ProjectDocument.isLockedNrEdge(edge)) {
                    drawCircle(colors.surfaceContainer, 8.5.dp.toPx(), midpoint)
                    drawSketchCircle(midpoint, 8.5.dp.toPx(), color, dark, 1.15.dp.toPx(), edge.from * 13 + edge.to)
                    val radius = 3.dp.toPx()
                    drawLine(color, midpoint - Offset(radius, 0f), midpoint + Offset(radius, 0f), 1.2.dp.toPx(), StrokeCap.Round)
                    drawLine(color, midpoint - Offset(0f, radius), midpoint + Offset(0f, radius), 1.2.dp.toPx(), StrokeCap.Round)
                }
            }
            connection?.let { preview ->
                scene.ports.firstOrNull { it.node == preview.from && it.slot == null }?.let { port ->
                    drawGraphCable(Cable(listOf(cableCurve(port.position, preview.pointer, horizontal))), view, viewSize, colors.secondary, 2.5f, dark, preview.from * 23)
                }
            }
            for (node in scene.nodes) {
                val status = when {
                    node.spec.bypass -> bypassed
                    node.spec.id !in attached -> detached
                    else -> null
                }
                val isSelected = selected == node.spec.id
                val isLifted = liftedNodeId == node.spec.id
                val isDisconnected = node.spec.id !in attached
                val baseFill = when {
                    isSelected || node.spec.type == NodeType.SHIMMER -> colors.primaryContainer
                    node.spec.type == NodeType.SOURCE || node.spec.type == NodeType.OUTPUT -> colors.secondaryContainer
                    node.spec.type == NodeType.NOISE_REDUCTION -> colors.tertiaryContainer
                    else -> colors.surface
                }
                val fill = if (node.spec.bypass) baseFill.copy(alpha = 0.48f) else baseFill
                val ink = when {
                    node.spec.bypass -> colors.onSurfaceVariant.copy(alpha = 0.72f)
                    isSelected || node.spec.type == NodeType.SHIMMER -> colors.onPrimaryContainer
                    node.spec.type == NodeType.SOURCE || node.spec.type == NodeType.OUTPUT -> colors.onSecondaryContainer
                    node.spec.type == NodeType.NOISE_REDUCTION -> colors.onTertiaryContainer
                    else -> colors.onSurface
                }
                drawGraphNode(
                    node = node,
                    view = view,
                    size = viewSize,
                    name = names.getValue(node.spec.id),
                    status = status,
                    measurer = textMeasurer,
                    fill = fill,
                    ink = ink,
                    edge = when {
                        isLifted -> colors.primary
                        isSelected -> colors.secondary
                        else -> colors.outline
                    },
                    shadow = colors.scrim.copy(alpha = 0.16f),
                    dark = dark,
                    selected = isSelected,
                    lifted = isLifted,
                    dashed = node.spec.bypass || isDisconnected,
                )
            }
            for (port in scene.ports) {
                val valid = port.node to port.slot in validInputs
                val connected = if (port.slot == null) port.node in feedingNodes else port.node to port.slot in occupiedSlots
                val source = port.node == active && port.slot == null
                val center = view.toScreen(port.position, viewSize) * density
                val radius = (5.5f * view.scale).coerceAtLeast(3.5f).dp.toPx()
                if (valid || source) drawCircle(colors.secondary.copy(alpha = 0.24f), radius * 1.9f, center)
                val portFill = when {
                    source || valid -> colors.secondary
                    connected -> colors.onBackground
                    else -> colors.surface
                }
                drawCircle(portFill, radius, center)
                drawSketchCircle(center, radius, if (source || valid) colors.secondary else colors.onSurfaceVariant, dark, 1.2.dp.toPx(), port.node * 19 + (port.slot ?: 9))
                if (port.node in mixNodes && port.slot != null && view.scale >= 0.72f) {
                    val number = textMeasurer.measure(
                        (port.slot + 1).toString(),
                        TextStyle(color = colors.onSurfaceVariant, fontSize = (9f * view.scale).sp),
                    )
                    val numberPoint = if (horizontal) {
                        center + Offset(radius + 4.dp.toPx(), -number.size.height / 2f)
                    } else {
                        center + Offset(-number.size.width / 2f, radius + 1.dp.toPx())
                    }
                    drawText(number, topLeft = numberPoint)
                }
            }
            // Isyarat visual tipis saat edge auto-pan aktif.
            val edgeBand = 6.dp.toPx()
            val edgeTint = colors.secondary
            if (activeAutoPan.left > 0f) {
                drawRect(edgeTint.copy(alpha = 0.25f * activeAutoPan.left), Offset.Zero, Size(edgeBand, size.height))
            }
            if (activeAutoPan.right > 0f) {
                drawRect(edgeTint.copy(alpha = 0.25f * activeAutoPan.right), Offset(size.width - edgeBand, 0f), Size(edgeBand, size.height))
            }
            if (activeAutoPan.top > 0f) {
                drawRect(edgeTint.copy(alpha = 0.25f * activeAutoPan.top), Offset.Zero, Size(size.width, edgeBand))
            }
            if (activeAutoPan.bottom > 0f) {
                drawRect(edgeTint.copy(alpha = 0.25f * activeAutoPan.bottom), Offset(0f, size.height - edgeBand), Size(size.width, edgeBand))
            }
        }

        for ((index, node) in scene.nodes.withIndex()) {
            val center = view.toScreen(node.center, viewSize)
            if (center.x !in 0f..viewSize.width || center.y !in 0f..viewSize.height) continue
            val name = names.getValue(node.spec.id)
            val width = (node.card.width * view.scale).coerceAtLeast(MIN_NODE_HIT_DP)
            val height = (node.card.height * view.scale).coerceAtLeast(MIN_NODE_HIT_DP)
            val connectFrom = stringResource(R.string.graph_connect_from, name)
            val actions = buildList {
                if (node.spec.type != NodeType.OUTPUT) add(CustomAccessibilityAction(connectFrom) {
                    armed = node.spec.id
                    error = null
                    true
                })
            }.toMutableList()
            for (port in scene.ports.filter { it.node == node.spec.id && it.slot != null }) {
                val slot = requireNotNull(port.slot)
                val destination = graphInputLabel(node.spec, name, slot)
                val from = armed
                if (from != null && port.node to slot in validInputs) {
                    val connectTo = stringResource(R.string.graph_connect_to, destination)
                    actions += CustomAccessibilityAction(connectTo) { connect(from, port); true }
                }
                val edge = graph.edges.firstOrNull { it.to == node.spec.id && it.slot == slot }
                if (edge != null && !ProjectDocument.isLockedNrEdge(edge)) {
                    val route = stringResource(R.string.graph_route, names[edge.from].orEmpty(), destination)
                    val insert = "${stringResource(R.string.graph_insert)} · $route"
                    val remove = "${stringResource(R.string.graph_disconnect)} · $route"
                    actions += CustomAccessibilityAction(insert) { onInsert(edge); true }
                    actions += CustomAccessibilityAction(remove) { onDisconnect(edge); true }
                }
            }
            val description = when {
                node.spec.bypass -> "$name · $bypassed"
                node.spec.id !in attached -> "$name · $detached"
                else -> name
            }
            Box(
                Modifier
                    .offset { IntOffset(((center.x - width / 2f) * density).roundToInt(), ((center.y - height / 2f) * density).roundToInt()) }
                    .size(width.dp, height.dp)
                    .semantics {
                        traversalIndex = index.toFloat()
                        this.selected = selected == node.spec.id
                        role = Role.Button
                        contentDescription = description
                        customActions = actions
                        onClick {
                            onSelect(node.spec.id)
                            true
                        }
                    },
            )
        }

        // Status sambung / pesan error mengambang di tengah atas supaya tinggi canvas tidak melompat.
        val pending = armed?.let { names[it] }
        if (pending != null || error != null) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp, start = 12.dp, end = 12.dp),
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 3.dp,
                color = colors.surfaceContainerHigh.copy(alpha = 0.94f),
            ) {
                Row(
                    Modifier.padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val message = error?.let { stringResource(it) } ?: stringResource(R.string.graph_select_input, pending.orEmpty())
                    Text(
                        message,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (error == null) colors.onSurfaceVariant else colors.error,
                    )
                    TextButton(onClick = { armed = null; error = null }) {
                        Text(stringResource(R.string.graph_cancel_connection))
                    }
                }
            }
        }

        // HUD Zoom Pill ringkas semi-transparan di kiri bawah.
        Surface(
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 3.dp,
            color = colors.surfaceContainerHigh.copy(alpha = 0.90f),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ZoomButton("−", stringResource(R.string.graph_zoom_out), zoomOut)
                Text(
                    percentage,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = fit)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurface,
                )
                ZoomButton("+", stringResource(R.string.graph_zoom_in), zoomIn)
                val fitDesc = stringResource(R.string.graph_fit)
                IconButton(onClick = fit, modifier = Modifier.size(36.dp)) {
                    Icon(painterResource(R.drawable.ic_fit_screen), contentDescription = fitDesc, modifier = Modifier.size(18.dp))
                }
                if (focus != null) {
                    ZoomButton("⊙", stringResource(R.string.graph_focus)) {
                        savedView = GraphViewport(focus, view.scale.coerceAtLeast(0.85f))
                    }
                }
            }
        }

        overlayTopEnd()

        overlayBottomEnd()

        disconnect?.let { (edge, point) ->
            Box(Modifier.offset { IntOffset((point.x * density).roundToInt(), (point.y * density).roundToInt()) }) {
                GraphRouteMenu(
                    expanded = true,
                    onDismiss = { menu = null },
                    onInsert = { onInsert(edge) },
                    onDisconnect = { onDisconnect(edge) },
                )
            }
        }
    }
}

@Composable
private fun ZoomButton(glyph: String, description: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp).semantics { contentDescription = description },
    ) {
        Text(glyph, style = MaterialTheme.typography.titleMedium)
    }
}

private fun connectionMessage(error: GraphError): Int = when (error) {
    GraphError.CYCLE -> R.string.graph_connection_cycle
    GraphError.SLOT_IN_USE, GraphError.TOO_MANY_INPUTS -> R.string.graph_connection_occupied
    GraphError.UNKNOWN_NODE -> R.string.graph_connection_missing
    GraphError.NR_NOT_ON_SOURCE, GraphError.SOURCE_SHARED_WITH_NR -> R.string.graph_connection_nr
    else -> R.string.graph_connection_port
}

private fun createScene(graph: GraphSpec, positions: Map<Int, Offset>, horizontal: Boolean): CanvasScene {
    val nodes = orderedGraphNodes(graph).map { CanvasNode(it, positions.getValue(it.id), graphCardSize(it.type, horizontal)) }
    val ports = nodes.flatMap { node ->
        buildList {
            val inputs = node.spec.type.maxInputs
            for (slot in 0 until inputs) {
                val fraction = (slot + 0.5f) / inputs - 0.5f
                val offset = if (horizontal) Offset(-node.card.width / 2f, node.card.height * fraction)
                else Offset(node.card.width * fraction, -node.card.height / 2f)
                add(Port(node.spec.id, slot, node.center + offset))
            }
            if (node.spec.type != NodeType.OUTPUT) {
                val offset = if (horizontal) Offset(node.card.width / 2f, 0f) else Offset(0f, node.card.height / 2f)
                add(Port(node.spec.id, null, node.center + offset))
            }
        }
    }
    val byPort = ports.associateBy { it.node to it.slot }
    val cables = graph.edges.mapNotNull { edge ->
        val start = byPort[edge.from to null]?.position
        val end = byPort[edge.to to edge.slot]?.position
        if (start != null && end != null) {
            edge to routeCable(edge, start, end, nodes, horizontal)
        } else null
    }.toMap()
    return CanvasScene(nodes, ports, cables)
}

private fun CanvasNode.contains(point: Offset): Boolean =
    abs(point.x - center.x) <= card.width / 2f && abs(point.y - center.y) <= card.height / 2f

private fun CanvasScene.hitPort(
    point: Offset,
    scale: Float,
    inputOnly: Boolean = false,
    prioritizeInput: Boolean = inputOnly,
): Port? {
    val overCard = nodes.any { it.contains(point) }
    return ports.asSequence()
        .filter { !inputOnly || it.slot != null }
        .filter {
            val radius = if (overCard && !(prioritizeInput && it.slot != null)) 10f else 24f
            (point - it.position).getDistance() * scale <= radius
        }
        .minByOrNull { (point - it.position).getDistanceSquared() }
}

private fun CanvasScene.hitCable(point: Offset, scale: Float): EdgeSpec? =
    cables.entries.map { (edge, cable) ->
        val midpoint = (point - cable.midpoint()).getDistance() * scale
        val closest = cable.curves.minOf { curve ->
            (0..24).minOf { (point - curve.at(it / 24f)).getDistance() }
        } * scale
        edge to minOf(midpoint / 24f, closest / 12f)
    }.filter { it.second <= 1f }.minByOrNull { it.second }?.first

private fun cableCurve(start: Offset, end: Offset, horizontal: Boolean): CableCurve {
    val along = if (horizontal) end.x - start.x else end.y - start.y
    val pull = (abs(along) * 0.52f).coerceAtLeast(23f)
    val bend = if (horizontal) Offset(pull, 0f) else Offset(0f, pull)
    return CableCurve(start, start + bend, end - bend, end)
}

private fun routeCable(
    edge: EdgeSpec,
    start: Offset,
    end: Offset,
    nodes: List<CanvasNode>,
    horizontal: Boolean,
): Cable {
    val direct = cableCurve(start, end, horizontal)
    fun along(point: Offset): Float = if (horizontal) point.x else point.y
    fun cross(point: Offset): Float = if (horizontal) point.y else point.x
    fun halfAlong(node: CanvasNode): Float = (if (horizontal) node.card.width else node.card.height) / 2f
    fun halfCross(node: CanvasNode): Float = (if (horizontal) node.card.height else node.card.width) / 2f
    fun world(along: Float, cross: Float): Offset = if (horizontal) Offset(along, cross) else Offset(cross, along)

    val between = nodes.filter {
        it.spec.id != edge.from && it.spec.id != edge.to &&
            along(it.center) - halfAlong(it) > along(start) &&
            along(it.center) + halfAlong(it) < along(end)
    }
    val blocked = between.any { node ->
        (1..23).any { sample -> node.contains(direct.at(sample / 24f)) }
    }
    if (!blocked) return Cable(listOf(direct))

    val before = between.minOf { along(it.center) - halfAlong(it) } - 7f
    val after = between.maxOf { along(it.center) + halfAlong(it) } + 7f
    val nearSide = between.minOf { cross(it.center) - halfCross(it) } - 10f
    val farSide = between.maxOf { cross(it.center) + halfCross(it) } + 10f
    val midpoint = (cross(start) + cross(end)) / 2f
    val lane = if (abs(nearSide - midpoint) < abs(farSide - midpoint)) nearSide else farSide
    val entry = world(before, lane)
    val exit = world(after, lane)
    return Cable(
        listOf(cableCurve(start, entry, horizontal), cableCurve(entry, exit, horizontal), cableCurve(exit, end, horizontal)),
    )
}

private fun DrawScope.drawGraphCable(cable: Cable, view: GraphViewport, size: Size, ink: Color, width: Float, dark: Boolean, seed: Int) {
    val start = view.toScreen(cable.curves.first().start, size) * density
    val wobble = 2.6.dp.toPx() * view.scale.coerceAtLeast(0.45f)
    val path = Path().apply {
        moveTo(start.x, start.y)
        cable.curves.forEachIndexed { idx, curve ->
            val jx = sketchCableJitter(seed + idx * 7, wobble)
            val jy = sketchCableJitter(seed + idx * 13 + 3, wobble)
            val a = view.toScreen(curve.first, size) * density + Offset(jx, jy)
            val b = view.toScreen(curve.second, size) * density - Offset(jx * 0.65f, jy * 0.65f)
            val end = view.toScreen(curve.end, size) * density
            cubicTo(a.x, a.y, b.x, b.y, end.x, end.y)
        }
    }
    if (dark) {
        drawPath(path, ink.copy(alpha = 0.16f), style = Stroke((width * 2.1f).dp.toPx(), cap = StrokeCap.Round))
    }
    drawPath(path, ink, style = Stroke(width.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawGraphGrid(view: GraphViewport, size: Size, ink: Color) {
    val spacing = GraphGrid * view.scale * density
    if (spacing < 7.dp.toPx()) return
    val zero = view.toScreen(Offset.Zero, size) * density
    var x = ((zero.x % spacing) + spacing) % spacing
    while (x < this.size.width) {
        var y = ((zero.y % spacing) + spacing) % spacing
        while (y < this.size.height) {
            drawCircle(ink, 0.85.dp.toPx(), Offset(x, y))
            y += spacing
        }
        x += spacing
    }
}

private fun DrawScope.drawGraphNode(
    node: CanvasNode,
    view: GraphViewport,
    size: Size,
    name: String,
    status: String?,
    measurer: TextMeasurer,
    fill: Color,
    ink: Color,
    edge: Color,
    shadow: Color,
    dark: Boolean,
    selected: Boolean,
    lifted: Boolean,
    dashed: Boolean,
) {
    val center = view.toScreen(node.center, size) * density
    val liftScale = if (lifted) 1.035f else 1f
    val width = node.card.width * view.scale * density * liftScale
    val height = node.card.height * view.scale * density * liftScale
    val topLeft = center - Offset(width / 2f, height / 2f)
    if (topLeft.x > this.size.width || topLeft.y > this.size.height ||
        topLeft.x + width < 0f || topLeft.y + height < 0f
    ) return
    val radiusPx = 10.dp.toPx() * view.scale * liftScale
    val radius = CornerRadius(radiusPx)
    if (lifted) {
        drawRoundRect(shadow, topLeft + Offset(0f, 4.dp.toPx()), Size(width, height), radius)
    }
    drawRoundRect(fill.copy(alpha = if (dark) 0.88f else 0.90f), topLeft, Size(width, height), radius)
    if (selected || dashed) {
        drawSketchHatch(topLeft, Size(width, height), edge, spacingPx = (9f * view.scale).coerceAtLeast(5f).dp.toPx(), alpha = if (dark) 0.10f else 0.065f)
    }
    val strokeWidth = (when { lifted -> 2.4.dp; selected -> 1.9.dp; else -> 1.35.dp }).toPx()
    drawSketchRect(
        topLeft = topLeft,
        size = Size(width, height),
        color = edge,
        dark = dark,
        strokeWidthPx = strokeWidth,
        cornerRadiusPx = radiusPx,
        seed = node.spec.id * 31 + 7,
        dashed = dashed && !lifted,
    )
    val inset = (13f * view.scale).dp.toPx()
    val badgeWidth = if (view.scale >= 0.40f) inset * 2.45f else 0f
    if (badgeWidth > 0f) {
        drawEffectIcon(node.spec.type, Offset(topLeft.x + inset * 1.9f, center.y), inset * 0.78f, ink)
    }
    val textWidth = (width - inset * 4f - badgeWidth).roundToInt().coerceAtLeast(1)
    val style = TextStyle(
        color = ink,
        fontFamily = ArchitectsDaughter,
        fontSize = (15f * view.scale).coerceAtLeast(9.5f).sp,
        fontWeight = FontWeight.Normal,
    )
    val title = measurer.measure(name, style, maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = textWidth))
    val showStatus = status != null && view.scale >= 0.65f
    val small = if (showStatus) {
        measurer.measure(
            requireNotNull(status), style.copy(fontSize = (10f * view.scale).sp, fontWeight = FontWeight.Medium),
            maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = textWidth),
        )
    } else null
    val showSmall = small != null && title.size.height + small.size.height <= height - 2f
    val total = title.size.height + if (showSmall) checkNotNull(small).size.height else 0
    if (total <= height - 2f) {
        val start = Offset(topLeft.x + inset + badgeWidth, center.y - total / 2f)
        drawText(title, topLeft = start)
        if (showSmall) drawText(checkNotNull(small), topLeft = start + Offset(0f, title.size.height.toFloat()))
    }
    // Ikon gembok kecil pada kartu NR sebagai tanda visual posisi tetap tepat setelah Sumber.
    if (node.spec.type == NodeType.NOISE_REDUCTION && view.scale >= 0.45f) {
        val lockSize = (9f * view.scale).coerceAtLeast(5.5f).dp.toPx()
        val lx = topLeft.x + width - lockSize * 1.45f
        val ly = topLeft.y + lockSize * 0.75f
        drawRoundRect(
            ink, Offset(lx, ly + lockSize * 0.35f), Size(lockSize, lockSize * 0.75f),
            CornerRadius(lockSize * 0.16f), style = Stroke(1.dp.toPx()),
        )
        drawArc(
            ink, 180f, 180f, false,
            Offset(lx + lockSize * 0.18f, ly), Size(lockSize * 0.64f, lockSize * 0.7f),
            style = Stroke(1.dp.toPx()),
        )
    }
    if (view.scale >= HANDLE_MIN_SCALE) {
        val handle = Offset(topLeft.x + width - 21.dp.toPx() * view.scale, center.y)
        for (i in -1..1) {
            val y = handle.y + i * (4.dp.toPx() * view.scale)
            val half = (if (i == 0) 6.dp else 4.dp).toPx() * view.scale
            drawLine(ink, Offset(handle.x - half, y), Offset(handle.x + half, y), 1.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** Bentuk setiap keluarga efek tetap bisa dibedakan di tema monokrom. */
private fun DrawScope.drawEffectIcon(t: NodeType, center: Offset, r: Float, ink: Color) {
    fun at(x: Float, y: Float) = center + Offset(x * r, y * r)
    fun line(x: Float, y: Float, xx: Float, yy: Float) =
        drawLine(ink, at(x, y), at(xx, yy), r * .16f, StrokeCap.Round)
    when (t) {
        NodeType.NOISE_REDUCTION -> {
            // Garis gelombang tenang yang meredam derau + titik kilau kecil.
            line(-.85f, .25f, -.45f, .25f)
            line(-.45f, .25f, -.25f, -.45f)
            line(-.25f, -.45f, .0f, .55f)
            line(.0f, .55f, .22f, -.1f)
            line(.22f, -.1f, .85f, -.1f)
            drawCircle(ink, r * .14f, at(.62f, -.62f))
        }
        NodeType.SHIMMER -> {
            val star = Path().apply {
                moveTo(center.x, center.y - r)
                for (i in 0..3) {
                    val x = if (i < 2) r else -r
                    val y = if (i == 0 || i == 3) -r else r
                    val end = if (i % 2 == 0) center + Offset(x, 0f) else center + Offset(0f, y)
                    quadraticTo(center.x + x * .14f, center.y + y * .14f, end.x, end.y)
                }
                close()
            }
            drawPath(star, ink, style = Stroke(r * .16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            line(.56f, -.72f, .99f, -.72f)
            line(.775f, -.935f, .775f, -.505f)
        }
        NodeType.OUTPUT -> {
            line(-.9f, -.3f, -.9f, .3f)
            for (y in listOf(-1f, 1f)) {
                line(-.9f, .3f * y, -.56f, .3f * y)
                line(-.56f, .3f * y, .02f, .8f * y)
            }
            line(.02f, -.8f, .02f, .8f)
            drawArc(ink, -43f, 86f, false, at(-.61f, -.69f), Size(1.38f * r, 1.38f * r), style = Stroke(r * .15f))
        }
        NodeType.MIX, NodeType.EQ3, NodeType.EQ5, NodeType.FILTER, NodeType.HPF -> {
            for (i in -1..1) {
                val x = i * .66f
                val y = if (i == 0) -.38f else .2f - i * .18f
                line(x, -.8f, x, .8f)
                line(x - .18f, y, x + .18f, y)
            }
        }
        NodeType.LIMITER, NodeType.GAIN, NodeType.COMPRESSOR, NodeType.EXPANDER, NodeType.DEESSER -> {
            line(-.8f, .8f, .22f, -.22f)
            line(.22f, -.22f, .84f, if (t == NodeType.LIMITER) -.22f else -.47f)
            line(-.8f, -.78f, .84f, -.78f)
        }
        else -> {
            for (i in -2..2) {
                val h = when (i) { -1 -> .9f; 0 -> .54f; 1 -> .7f; else -> .22f }
                line(i * .42f, -h, i * .42f, h)
            }
        }
    }
}
