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

    @Test
    fun validator_survives_hostile_input() {
        // Tidak boleh melempar: kabel ke id tidak ada, kabel dari id tidak ada, dan graf kosong.
        GraphValidator.validate(GraphSpec(emptyList(), emptyList()))
        GraphValidator.validate(GraphSpec(emptyList(), listOf(EdgeSpec(1, 2))))
        val ghost = chain().copy(edges = listOf(EdgeSpec(9, 1), EdgeSpec(1, 2)))
        assertTrue(GraphError.UNKNOWN_NODE in GraphValidator.validate(ghost))
    }
}
