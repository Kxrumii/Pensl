package id.voca.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CreativePresetsTest {
    @Test
    fun pendar_is_valid_multinode_dag_with_single_heavy_node() {
        val g = CreativePresets.pendar()
        assertEquals(emptyList<GraphError>(), GraphValidator.validate(g))
        assertEquals(11, g.nodes.size)
        assertEquals(13, g.edges.size)
        assertEquals(1, g.nodes.count { it.type == NodeType.SHIMMER })
        assertEquals(1, g.nodes.count { it.type == NodeType.CHORUS })
        assertEquals(1, g.nodes.count { it.type == NodeType.PITCH })
        assertEquals(1, g.nodes.count { it.type == NodeType.SATURATION })
        assertEquals(1, g.nodes.count { it.type == NodeType.EQ3 })
        assertEquals(3, g.nodes.count { it.type == NodeType.MIX })
        assertEquals(1, g.nodes.count { it.type == NodeType.LIMITER })
        // Pastikan hanya 1 node berat sehingga pengguna masih bisa menambah node berat lain.
        assertEquals(1, g.nodes.count { it.type == NodeType.PITCH_HQ || it.type == NodeType.SHIMMER })
        assertTrue(g.edges.any { it.from == 0 && it.to == 8 })
    }
}
