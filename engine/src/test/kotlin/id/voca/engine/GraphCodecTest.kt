package id.voca.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GraphCodecTest {
    @Test
    fun codec_layout_is_exact() {
        val spec = GraphSpec(
            listOf(
                NodeSpec(0, NodeType.SOURCE),
                NodeSpec(1, NodeType.GAIN),
                NodeSpec(2, NodeType.OUTPUT),
            ),
            listOf(EdgeSpec(0, 1, 0), EdgeSpec(1, 2, 0)),
        )
        val enc = GraphCodec.encode(spec)
        assertArrayEquals(intArrayOf(1, 3, 2, 0, 0, 0, 0, 1, 10, 0, 1, 2, 1, 0, 0, 0, 1, 0, 1, 2, 0), enc.ints)
        assertArrayEquals(floatArrayOf(0f), enc.floats, 0f)
    }

    @Test
    fun codec_default_params_match_native_table() {
        val spec = GraphSpec(
            listOf(
                NodeSpec(0, NodeType.SOURCE),
                NodeSpec(1, NodeType.PAN),
                NodeSpec(2, NodeType.MIX),
                NodeSpec(3, NodeType.DELAY),
                NodeSpec(4, NodeType.OUTPUT),
            ),
            emptyList(),
        )
        val enc = GraphCodec.encode(spec)
        // 3 + 4 * 5 simpul + 0 kabel
        assertEquals(23, enc.ints.size)
        assertArrayEquals(floatArrayOf(0f, 1f, 1f, 1f, 1f, 300f, 0.35f, 0.3f, 0f, 20f, 20000f, 0f), enc.floats, 0f)
    }

    @Test
    fun codec_writes_bypass_flag_and_custom_params() {
        val spec = GraphSpec(
            listOf(NodeSpec(7, NodeType.GAIN, bypass = true, params = floatArrayOf(-6f))),
            emptyList(),
        )
        val enc = GraphCodec.encode(spec)
        assertArrayEquals(intArrayOf(1, 1, 0, 7, 10, 1, 1), enc.ints)
        assertArrayEquals(floatArrayOf(-6f), enc.floats, 0f)
    }

    @Test
    fun encode_rejects_wrong_param_count() {
        val spec = GraphSpec(listOf(NodeSpec(1, NodeType.GAIN, params = floatArrayOf(0f, 1f))), emptyList())
        assertThrows(IllegalArgumentException::class.java) { GraphCodec.encode(spec) }
    }
}
