package id.voca.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class CreativePresetsTest {
    @Test
    fun pendar_is_source_pendar_limiter_output() {
        val g = CreativePresets.pendar()
        assertEquals(emptyList<GraphError>(), GraphValidator.validate(g))
        val byId = g.nodes.associateBy { it.id }
        val order = generateSequence(g.nodes.single { it.type == NodeType.SOURCE }) { from ->
            g.edges.singleOrNull { it.from == from.id }?.let { byId.getValue(it.to) }
        }.map { it.type }.toList()
        assertEquals(listOf(NodeType.SOURCE, NodeType.PENDAR, NodeType.LIMITER, NodeType.OUTPUT), order)
    }
}
