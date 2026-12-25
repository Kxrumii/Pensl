package id.voca.audio.ui.project.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import id.voca.engine.EdgeSpec
import id.voca.engine.GraphError
import id.voca.engine.GraphSpec
import id.voca.engine.NodeSpec
import id.voca.engine.NodeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphLayoutTest {
    private val graph = GraphSpec(
        listOf(
            NodeSpec(1, NodeType.SOURCE), NodeSpec(2, NodeType.SHIMMER),
            NodeSpec(3, NodeType.GAIN), NodeSpec(4, NodeType.MIX),
            NodeSpec(5, NodeType.OUTPUT),
        ),
        listOf(EdgeSpec(1, 2), EdgeSpec(1, 3), EdgeSpec(2, 4), EdgeSpec(3, 4, 1), EdgeSpec(4, 5)),
    )

    @Test
    fun parallelLanesAreDistinctAndMeetAtMix() {
        val positions = autoGraphPositions(graph, horizontal = false)
        assertEquals(positions.getValue(2).y, positions.getValue(3).y)
        assertTrue(positions.getValue(2).x < positions.getValue(3).x)
        assertTrue(positions.getValue(4).y > positions.getValue(2).y)
        assertEquals(0f, positions.getValue(4).x)
    }

    @Test
    fun horizontalLayoutFollowsSignalOrder() {
        val positions = autoGraphPositions(graph, horizontal = true)
        for (edge in graph.edges) assertTrue(positions.getValue(edge.from).x < positions.getValue(edge.to).x)
    }

    @Test
    fun draftLayoutKeepsDisconnectedNodesVisible() {
        val draft = graph.copy(nodes = graph.nodes + NodeSpec(6, NodeType.GAIN))
        val positions = autoGraphPositions(draft, horizontal = false)
        assertEquals(draft.nodes.size, positions.values.distinct().size)
    }

    @Test
    fun identifiedMixSlotCanBeReconnected() {
        val draft = graph.copy(edges = graph.edges - EdgeSpec(3, 4, 1))
        assertEquals(GraphError.SLOT_IN_USE, graphConnectionProblem(draft, 3, 4, 0))
        assertNull(graphConnectionProblem(draft, 3, 4, 1))
    }

    @Test
    fun cycleIsRefusedEvenWithAnOpenMixSlot() {
        val draft = graph.copy(edges = graph.edges - EdgeSpec(1, 2) + EdgeSpec(4, 2))
        assertEquals(GraphError.CYCLE, graphConnectionProblem(draft, 2, 4, 2))
    }

    @Test
    fun unrelatedUnconnectedNoiseReductionAllowsRepairingOtherEdges() {
        val draft = graph.copy(
            nodes = graph.nodes + NodeSpec(6, NodeType.NOISE_REDUCTION),
            edges = graph.edges - EdgeSpec(3, 4, 1),
        )
        assertEquals(GraphError.NR_NOT_ON_SOURCE, graphConnectionProblem(draft, 3, 6, 0))
        assertNull(graphConnectionProblem(draft, 3, 4, 1))
    }

    @Test
    fun fitShowsBothEndsOfALongSupportedGraph() {
        val nodes = listOf(NodeSpec(0, NodeType.SOURCE)) +
            (1..62).map { NodeSpec(it, NodeType.GAIN) } + NodeSpec(63, NodeType.OUTPUT)
        val chain = GraphSpec(nodes, (0..62).map { EdgeSpec(it, it + 1) })
        val positions = autoGraphPositions(chain, horizontal = true)
        val size = Size(320f, 160f)
        val viewport = fitGraph(chain, positions, horizontal = true, size)
        val left = viewport.toScreen(positions.getValue(0) - Offset(GraphCardWidth / 2f, 0f), size)
        val right = viewport.toScreen(positions.getValue(63) + Offset(GraphCardWidth / 2f, 0f), size)
        assertTrue(left.x >= 0f)
        assertTrue(right.x <= size.width)
    }

    @Test
    fun pinchKeepsTheLogicalPointUnderFingers() {
        val viewport = GraphViewport(Offset(160f, 80f), 1.3f)
        val size = Size(400f, 300f)
        val fingers = Offset(187f, 106f)
        val pan = Offset(7f, -12f)
        val result = viewport.transform(fingers, pan, 1.4f, size)
        val previous = viewport.toWorld(fingers, size)
        val current = result.toWorld(fingers + pan, size)
        assertEquals(previous.x, current.x, 0.001f)
        assertEquals(previous.y, current.y, 0.001f)
    }
}
