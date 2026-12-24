package id.voca.audio.ui.project.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import id.voca.engine.GraphError
import id.voca.engine.GraphSpec
import id.voca.engine.NodeSpec
import id.voca.engine.NodeType
import kotlin.math.round

internal const val GraphCardWidth = 208f
internal const val GraphCardHeight = 64f
private const val MixCardHeight = 192f
internal const val GraphGrid = 16f

internal fun graphCardSize(type: NodeType, horizontal: Boolean): Size =
    Size(GraphCardWidth, if (type == NodeType.MIX && horizontal) MixCardHeight else GraphCardHeight)

internal fun snapGraphPosition(position: Offset): Offset =
    Offset(round(position.x / GraphGrid) * GraphGrid, round(position.y / GraphGrid) * GraphGrid)

/** Layer order follows the signal. Unconnected nodes stay visible beside the active graph. */
internal fun autoGraphPositions(graph: GraphSpec, horizontal: Boolean): Map<Int, Offset> {
    val (ordered, ranks) = graphRanks(graph)
    val groups = ordered.groupBy { ranks.getValue(it.id) }
    val positions = mutableMapOf<Int, Offset>()
    for ((rank, nodes) in groups) {
        var cross = 0f
        val lanes = nodes.map { node ->
            val size = graphCardSize(node.type, horizontal)
            val span = if (horizontal) size.height else size.width
            val center = cross + span / 2f
            cross += span + 48f
            node.id to center
        }
        val center = (cross - 48f) / 2f
        val flow = rank * if (horizontal) 288f else 120f
        for ((id, lane) in lanes) {
            positions[id] = if (horizontal) Offset(flow, lane - center) else Offset(lane - center, flow)
        }
    }
    return positions
}

internal fun orderedGraphNodes(graph: GraphSpec): List<NodeSpec> = graphRanks(graph).first

private fun graphRanks(graph: GraphSpec): Pair<List<NodeSpec>, Map<Int, Int>> {
    val nodes = graph.nodes.associateBy { it.id }
    val edges = graph.edges.filter { it.from in nodes && it.to in nodes }
    val outgoing = edges.groupBy { it.from }
    val incoming = edges.groupingBy { it.to }.eachCount().toMutableMap()
    val pending = ArrayDeque(nodes.values.filter { it.id !in incoming }.sortedBy { it.type != NodeType.SOURCE })
    val ranks = nodes.keys.associateWith { 0 }.toMutableMap()
    val sorted = mutableListOf<NodeSpec>()
    while (pending.isNotEmpty()) {
        val node = pending.removeFirst()
        sorted += node
        for (edge in outgoing[node.id].orEmpty()) {
            ranks[edge.to] = maxOf(ranks.getValue(edge.to), ranks.getValue(node.id) + 1)
            val remaining = incoming.getValue(edge.to) - 1
            incoming[edge.to] = remaining
            if (remaining == 0) pending.addLast(nodes.getValue(edge.to))
        }
    }
    // Retain every node if malformed or incomplete data was restored.
    val ordered = (sorted + nodes.values.filterNot { it in sorted }).sortedBy { ranks.getValue(it.id) }
    return ordered to ranks
}

internal fun graphConnectionProblem(graph: GraphSpec, from: Int, to: Int, slot: Int): GraphError? {
    val origin = graph.nodes.find { it.id == from } ?: return GraphError.UNKNOWN_NODE
    val target = graph.nodes.find { it.id == to } ?: return GraphError.UNKNOWN_NODE
    if (origin.type == NodeType.OUTPUT || slot !in 0 until target.type.maxInputs) return GraphError.BAD_SLOT
    if (graph.edges.any { it.to == to && it.slot == slot }) return GraphError.SLOT_IN_USE
    if (graph.edges.count { it.to == to } >= target.type.maxInputs) return GraphError.TOO_MANY_INPUTS
    if (target.type == NodeType.NOISE_REDUCTION && origin.type != NodeType.SOURCE) return GraphError.NR_NOT_ON_SOURCE
    if (origin.type == NodeType.SOURCE) {
        val nr = graph.nodes.find { it.type == NodeType.NOISE_REDUCTION }
        if (nr != null && (to != nr.id || graph.edges.any { it.from == from && it.to != nr.id })) {
            return GraphError.SOURCE_SHARED_WITH_NR
        }
    }
    val outgoing = graph.edges.groupBy { it.from }
    val pending = ArrayDeque(listOf(to))
    val visited = mutableSetOf<Int>()
    while (pending.isNotEmpty()) {
        val id = pending.removeFirst()
        if (id == from) return GraphError.CYCLE
        if (visited.add(id)) outgoing[id].orEmpty().forEach { pending.addLast(it.to) }
    }
    return null
}

internal data class GraphViewport(val center: Offset, val scale: Float) {
    fun toWorld(screen: Offset, size: Size): Offset = center + (screen - size.center) / scale

    fun toScreen(world: Offset, size: Size): Offset = size.center + (world - center) * scale

    fun transform(focus: Offset, pan: Offset, factor: Float, size: Size): GraphViewport {
        val nextScale = (scale * factor).coerceIn(MinScale, MaxScale)
        val center = toWorld(focus, size) - (focus + pan - size.center) / nextScale
        return GraphViewport(center, nextScale)
    }

    companion object {
        const val MinScale = 0.01f
        const val MaxScale = 2f
    }
}

internal fun fitGraph(graph: GraphSpec, positions: Map<Int, Offset>, horizontal: Boolean, size: Size): GraphViewport {
    if (positions.isEmpty() || size.width <= 0f || size.height <= 0f) return GraphViewport(Offset.Zero, 1f)
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for (node in graph.nodes) {
        val center = positions.getValue(node.id)
        val card = graphCardSize(node.type, horizontal)
        minX = minOf(minX, center.x - card.width / 2)
        maxX = maxOf(maxX, center.x + card.width / 2)
        minY = minOf(minY, center.y - card.height / 2)
        maxY = maxOf(maxY, center.y + card.height / 2)
    }
    val topPad = 12f
    val bottomPad = 68f
    val zoom = minOf((size.width - 32f) / (maxX - minX), (size.height - topPad - bottomPad) / (maxY - minY))
    val clamped = zoom.coerceIn(GraphViewport.MinScale, 1f)
    val yBias = (bottomPad - topPad) / (2f * clamped)
    return GraphViewport(Offset((minX + maxX) / 2, (minY + maxY) / 2 + yBias), clamped)
}
