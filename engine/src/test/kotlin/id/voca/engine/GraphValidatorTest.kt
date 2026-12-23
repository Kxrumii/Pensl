package id.voca.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphValidatorTest {
    private fun n(id: Int, t: NodeType, params: FloatArray = t.defaults()) = NodeSpec(id, t, false, params)

    private fun chain() = GraphSpec(
        listOf(n(0, NodeType.SOURCE), n(1, NodeType.GAIN), n(2, NodeType.OUTPUT)),
        listOf(EdgeSpec(0, 1), EdgeSpec(1, 2)),
    )

    @Test
    fun valid_chain_has_no_errors() {
        assertEquals(emptyList<GraphError>(), GraphValidator.validate(chain()))
    }

    @Test
    fun validator_reports_each_error_kind() {
        fun errors(g: GraphSpec) = GraphValidator.validate(g)

        // DUPLICATE_ID
        assertTrue(GraphError.DUPLICATE_ID in errors(chain().copy(nodes = chain().nodes + n(1, NodeType.PAN))))
        // UNKNOWN_NODE: kabel menuju id yang tidak ada
        assertTrue(GraphError.UNKNOWN_NODE in errors(chain().copy(edges = chain().edges + EdgeSpec(1, 77))))
        // NEED_ONE_SOURCE: nol dan dua
        assertTrue(
            GraphError.NEED_ONE_SOURCE in errors(
                GraphSpec(listOf(n(1, NodeType.GAIN), n(2, NodeType.OUTPUT)), listOf(EdgeSpec(1, 2))),
            ),
        )
        assertTrue(
            GraphError.NEED_ONE_SOURCE in errors(chain().copy(nodes = chain().nodes + n(5, NodeType.SOURCE))),
        )
        // NEED_ONE_OUTPUT: nol dan dua
        assertTrue(
            GraphError.NEED_ONE_OUTPUT in errors(
                GraphSpec(listOf(n(0, NodeType.SOURCE), n(1, NodeType.GAIN)), listOf(EdgeSpec(0, 1))),
            ),
        )
        assertTrue(
            GraphError.NEED_ONE_OUTPUT in errors(chain().copy(nodes = chain().nodes + n(6, NodeType.OUTPUT))),
        )
        // CYCLE: Mix -> Gain -> Mix
        val cyc = GraphSpec(
            listOf(n(0, NodeType.SOURCE), n(1, NodeType.MIX), n(2, NodeType.GAIN), n(3, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1, 0), EdgeSpec(1, 2), EdgeSpec(2, 1, 1), EdgeSpec(2, 3)),
        )
        assertEquals(listOf(GraphError.CYCLE), errors(cyc))
        // TOO_MANY_INPUTS: Gain menerima dua kabel
        val tooMany = GraphSpec(
            listOf(n(0, NodeType.SOURCE), n(1, NodeType.GAIN), n(2, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1, 0), EdgeSpec(0, 1, 1), EdgeSpec(1, 2)),
        )
        assertTrue(GraphError.TOO_MANY_INPUTS in errors(tooMany))
        // SLOT_IN_USE: dua kabel ke slot yang sama pada Mix
        val inUse = GraphSpec(
            listOf(n(0, NodeType.SOURCE), n(1, NodeType.MIX), n(2, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1, 0), EdgeSpec(0, 1, 0), EdgeSpec(1, 2)),
        )
        assertTrue(GraphError.SLOT_IN_USE in errors(inUse))
        // BAD_SLOT: slot di luar rentang, negatif, dan kabel dari Output
        val badSlot = GraphSpec(
            listOf(n(0, NodeType.SOURCE), n(1, NodeType.MIX), n(2, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1, 4), EdgeSpec(1, 2)),
        )
        assertTrue(GraphError.BAD_SLOT in errors(badSlot))
        assertTrue(GraphError.BAD_SLOT in errors(badSlot.copy(edges = listOf(EdgeSpec(0, 1, -1), EdgeSpec(1, 2)))))
        assertTrue(GraphError.BAD_SLOT in errors(chain().copy(edges = chain().edges + EdgeSpec(2, 1, 0))))
        // BAD_PARAM_COUNT
        assertTrue(
            GraphError.BAD_PARAM_COUNT in errors(
                chain().copy(nodes = listOf(n(0, NodeType.SOURCE), n(1, NodeType.GAIN, floatArrayOf(0f, 1f)), n(2, NodeType.OUTPUT))),
            ),
        )
    }

    @Test
    fun validator_accepts_fanout_and_parallel_mix() {
        // Source -> {Gain, Delay} -> Mix -> Output, Source tersambung ke dua node (fan-out).
        val g = GraphSpec(
            listOf(
                n(0, NodeType.SOURCE),
                n(1, NodeType.GAIN),
                n(2, NodeType.DELAY),
                n(3, NodeType.MIX),
                n(4, NodeType.OUTPUT),
            ),
            listOf(EdgeSpec(0, 1), EdgeSpec(0, 2), EdgeSpec(1, 3, 0), EdgeSpec(2, 3, 1), EdgeSpec(3, 4)),
        )
        assertEquals(emptyList<GraphError>(), GraphValidator.validate(g))
    }

    /** SOURCE -> types[0] -> types[1] -> ... -> OUTPUT. */
    private fun series(vararg types: NodeType): GraphSpec {
        val nodes = listOf(n(0, NodeType.SOURCE)) + types.mapIndexed { i, t -> n(i + 1, t) } +
            n(types.size + 1, NodeType.OUTPUT)
        return GraphSpec(nodes, (0..types.size).map { EdgeSpec(it, it + 1) })
    }

    @Test
    fun validator_limits_heavy_nodes() {
        assertEquals(emptyList<GraphError>(), GraphValidator.validate(series(NodeType.PITCH_HQ, NodeType.SHIMMER)))
        assertEquals(
            listOf(GraphError.TOO_MANY_HEAVY_NODES),
            GraphValidator.validate(series(NodeType.PITCH_HQ, NodeType.SHIMMER, NodeType.PITCH_HQ)),
        )
        // Pendar (chorus, reverb, dan shimmer sekaligus) ikut dihitung.
        assertEquals(emptyList<GraphError>(), GraphValidator.validate(series(NodeType.PENDAR, NodeType.PENDAR)))
        assertEquals(
            listOf(GraphError.TOO_MANY_HEAVY_NODES),
            GraphValidator.validate(series(NodeType.PENDAR, NodeType.SHIMMER, NodeType.PITCH_HQ)),
        )
        // Pitch granular tidak ikut dihitung.
        assertEquals(
            emptyList<GraphError>(),
            GraphValidator.validate(series(NodeType.PITCH, NodeType.PITCH, NodeType.PITCH, NodeType.SHIMMER, NodeType.SHIMMER)),
        )
    }

    @Test
    fun validator_accepts_branched_creative_graph() {
        val g = GraphSpec(
            listOf(
                n(0, NodeType.SOURCE), n(1, NodeType.SATURATION), n(2, NodeType.FILTER), n(3, NodeType.CHORUS),
                n(4, NodeType.SHIMMER), n(5, NodeType.DOUBLER), n(6, NodeType.MIX), n(7, NodeType.TREMOLO),
                n(8, NodeType.PITCH_HQ), n(9, NodeType.REVERB), n(10, NodeType.DELAY), n(11, NodeType.OUTPUT),
            ),
            listOf(
                EdgeSpec(0, 1), EdgeSpec(1, 2), EdgeSpec(2, 3), EdgeSpec(3, 6, 0), EdgeSpec(0, 4), EdgeSpec(4, 6, 1),
                EdgeSpec(0, 5), EdgeSpec(5, 6, 2), EdgeSpec(6, 7), EdgeSpec(7, 8), EdgeSpec(8, 9), EdgeSpec(9, 10),
                EdgeSpec(10, 11),
            ),
        )
        assertEquals(emptyList<GraphError>(), GraphValidator.validate(g))
        val enc = GraphCodec.encode(g)
        assertEquals(3 + 4 * g.nodes.size + 3 * g.edges.size, enc.ints.size)
        assertEquals(g.nodes.sumOf { it.type.params.size }, enc.floats.size)
    }

    @Test
    fun validator_survives_hostile_input() {
        // Tidak boleh melempar: kabel ke id tidak ada, kabel dari id tidak ada, dan graf kosong.
        GraphValidator.validate(GraphSpec(emptyList(), emptyList()))
        GraphValidator.validate(GraphSpec(emptyList(), listOf(EdgeSpec(1, 2))))
        val ghost = chain().copy(edges = listOf(EdgeSpec(9, 1), EdgeSpec(1, 2)))
        assertTrue(GraphError.UNKNOWN_NODE in GraphValidator.validate(ghost))
    }

    private fun nr(id: Int = 1) = n(id, NodeType.NOISE_REDUCTION)

    @Test
    fun validator_accepts_noise_reduction_as_sole_source_consumer() {
        // SOURCE -> NR -> GAIN -> OUTPUT valid; NR juga boleh mengalir ke cabang paralel.
        val g = GraphSpec(
            listOf(n(0, NodeType.SOURCE), nr(1), n(2, NodeType.GAIN), n(3, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1), EdgeSpec(1, 2), EdgeSpec(2, 3)),
        )
        assertEquals(emptyList<GraphError>(), GraphValidator.validate(g))
    }

    @Test
    fun validator_rejects_noise_reduction_not_on_source() {
        // Review Focus 8: NR mengambil masukan dari Gain, bukan dari SOURCE.
        val g = GraphSpec(
            listOf(n(0, NodeType.SOURCE), n(1, NodeType.GAIN), nr(2), n(3, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1), EdgeSpec(1, 2), EdgeSpec(2, 3)),
        )
        assertTrue(GraphError.NR_NOT_ON_SOURCE in GraphValidator.validate(g))
        // NR tanpa masukan sama sekali juga tidak bisa dihubungkan ke SOURCE.
        val floating = GraphSpec(
            listOf(n(0, NodeType.SOURCE), nr(1), n(2, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 2)),
        )
        assertTrue(GraphError.NR_NOT_ON_SOURCE in GraphValidator.validate(floating))
    }

    @Test
    fun validator_rejects_duplicate_noise_reduction() {
        val g = GraphSpec(
            listOf(n(0, NodeType.SOURCE), nr(1), nr(2), n(3, NodeType.MIX), n(4, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1), EdgeSpec(0, 2), EdgeSpec(1, 3, 0), EdgeSpec(2, 3, 1), EdgeSpec(3, 4)),
        )
        assertTrue(GraphError.NR_DUPLICATE in GraphValidator.validate(g))
    }

    @Test
    fun validator_rejects_source_shared_with_noise_reduction() {
        // SOURCE masuk ke NR dan ke Gain: cabang kering paralel dari sumber mentah tidak didukung.
        val g = GraphSpec(
            listOf(n(0, NodeType.SOURCE), nr(1), n(2, NodeType.GAIN), n(3, NodeType.MIX), n(4, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1), EdgeSpec(0, 2), EdgeSpec(1, 3, 0), EdgeSpec(2, 3, 1), EdgeSpec(3, 4)),
        )
        val errors = GraphValidator.validate(g)
        assertTrue(GraphError.SOURCE_SHARED_WITH_NR in errors)
        assertEquals(listOf(GraphError.SOURCE_SHARED_WITH_NR), errors)
        // Tanpa NR, fan-out dari SOURCE tetap sah.
        assertEquals(
            emptyList<GraphError>(),
            GraphValidator.validate(g.copy(nodes = g.nodes.map { if (it.id == 1) n(1, NodeType.GAIN) else it })),
        )
    }
}
