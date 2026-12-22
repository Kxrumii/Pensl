package id.voca.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EnginePlannerTest {
    private fun n(id: Int, t: NodeType, params: FloatArray = t.defaults(), bypass: Boolean = false) = NodeSpec(id, t, bypass, params)

    private fun nr(id: Int = 1, model: Float = 2f, limit: Float = 24f, mix: Float = 0.8f, bypass: Boolean = false) =
        n(id, NodeType.NOISE_REDUCTION, floatArrayOf(model, limit, mix), bypass)

    /** SOURCE -> NR -> GAIN -> OUTPUT. */
    private fun withNr(bypass: Boolean = false) = GraphSpec(
        listOf(n(0, NodeType.SOURCE), nr(bypass = bypass), n(2, NodeType.GAIN, floatArrayOf(3f)), n(3, NodeType.OUTPUT)),
        listOf(EdgeSpec(0, 1), EdgeSpec(1, 2), EdgeSpec(2, 3)),
    )

    @Test
    fun planner_removes_nr_and_rewires() {
        val plan = EnginePlanner.plan(withNr())
        assertTrue(plan.graph.nodes.none { it.type == NodeType.NOISE_REDUCTION })
        assertEquals(listOf(0, 2, 3), plan.graph.nodes.map { it.id })
        assertEquals(setOf(EdgeSpec(0, 2), EdgeSpec(2, 3)), plan.graph.edges.toSet())
        assertEquals(emptyList<GraphError>(), GraphValidator.validate(plan.graph))
        assertEquals(NoiseReductionRequest(modelIndex = 2, attenuationLimitDb = 24f, wetMix = 0.8f), plan.noiseReduction)
        // Hasil bisa dikirim ke mesin.
        GraphCodec.encode(plan.graph)
    }

    @Test
    fun planner_keeps_slots_when_rewiring_into_mix() {
        // SOURCE -> NR -> MIX slot 1; slot 0 dari Gain paralel dari NR yang sama tidak mungkin (SOURCE hanya ke NR),
        // jadi slot 1 harus tetap slot 1 setelah NR dibuang.
        val g = GraphSpec(
            listOf(n(0, NodeType.SOURCE), nr(1), n(2, NodeType.GAIN), n(3, NodeType.MIX), n(4, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1), EdgeSpec(1, 3, 1), EdgeSpec(1, 2), EdgeSpec(2, 3, 0), EdgeSpec(3, 4)),
        )
        val plan = EnginePlanner.plan(g)
        assertEquals(emptyList<GraphError>(), GraphValidator.validate(plan.graph))
        assertTrue(EdgeSpec(0, 3, 1) in plan.graph.edges)
        assertTrue(EdgeSpec(0, 2, 0) in plan.graph.edges)
        assertTrue(plan.graph.edges.none { it.from == 1 || it.to == 1 })
    }

    @Test
    fun planner_without_nr_returns_same_graph() {
        val g = GraphSpec(
            listOf(n(0, NodeType.SOURCE), n(1, NodeType.GAIN), n(2, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1), EdgeSpec(1, 2)),
        )
        val plan = EnginePlanner.plan(g)
        assertNull(plan.noiseReduction)
        assertSame(g, plan.graph)
    }

    @Test
    fun planner_bypassed_nr_is_dropped_without_request() {
        val plan = EnginePlanner.plan(withNr(bypass = true))
        assertNull(plan.noiseReduction)
        assertTrue(plan.graph.nodes.none { it.type == NodeType.NOISE_REDUCTION })
        assertEquals(setOf(EdgeSpec(0, 2), EdgeSpec(2, 3)), plan.graph.edges.toSet())
    }

    @Test
    fun planner_rejects_invalid_graphs() {
        val e = assertThrows(IllegalArgumentException::class.java) { EnginePlanner.plan(GraphSpec(emptyList(), emptyList())) }
        assertTrue(e.message!!, e.message!!.contains("NEED_ONE_SOURCE"))
        val dup = GraphSpec(
            listOf(n(0, NodeType.SOURCE), nr(1), nr(2), n(3, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1), EdgeSpec(0, 2), EdgeSpec(1, 3, 0)),
        )
        assertThrows(IllegalArgumentException::class.java) { EnginePlanner.plan(dup) }
    }

    @Test
    fun planner_clamps_request_to_valid_ranges() {
        val g = GraphSpec(
            listOf(n(0, NodeType.SOURCE), nr(1, model = 3.6f, limit = 30f, mix = 1f), n(2, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1), EdgeSpec(1, 2)),
        )
        val req = EnginePlanner.plan(g).noiseReduction!!
        assertEquals(4, req.modelIndex)  // 3,6 dibulatkan ke 4 (indeks model terakhir)
        assertEquals(30f, req.attenuationLimitDb, 0f)
        assertEquals(1f, req.wetMix, 0f)
    }

    @Test
    fun codec_rejects_noise_reduction() {
        val e = assertThrows(IllegalArgumentException::class.java) { GraphCodec.encode(withNr()) }
        assertTrue(e.message!!, e.message!!.contains("NOISE_REDUCTION"))
    }
}
