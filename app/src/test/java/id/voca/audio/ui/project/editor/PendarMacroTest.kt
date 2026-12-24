package id.voca.audio.ui.project.editor

import id.voca.engine.NodeSpec
import id.voca.engine.NodeType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendarMacroTest {
    @Test
    fun defaultPendarIsAtTheMiddleOfTheMapping() {
        val node = NodeSpec(3, NodeType.PENDAR)
        assertEquals(0.5f, PendarMotionV1.amount(node)!!, 0.0001f)
        assertArrayEquals(node.params, PendarMotionV1.apply(node, 0.5f).params, 0.0001f)
    }

    @Test
    fun macroRaisesDriftAndStereoWidthWithoutChangingOtherParameters() {
        val node = NodeSpec(3, NodeType.PENDAR, bypass = true)
        val low = PendarMotionV1.apply(node, 0f)
        val high = PendarMotionV1.apply(node, 1f)
        assertEquals(0.05f, low.params[PendarMotionV1.drift], 0.0001f)
        assertEquals(0.4f, low.params[PendarMotionV1.width], 0.0001f)
        assertEquals(0.85f, high.params[PendarMotionV1.drift], 0.0001f)
        assertEquals(1f, high.params[PendarMotionV1.width], 0.0001f)
        assertEquals(node.bypass, high.bypass)
        node.params.indices.filter { it != PendarMotionV1.drift && it != PendarMotionV1.width }.forEach { index ->
            assertEquals(node.params[index], high.params[index], 0f)
        }
        assertEquals(0.45f, node.params[PendarMotionV1.drift], 0.0001f)
    }

    @Test
    fun manualWidthEditIsCustomAndUntouchedUntilMacroMoves() {
        val params = NodeType.PENDAR.defaults().apply { this[PendarMotionV1.width] = 0.15f }
        val custom = NodeSpec(3, NodeType.PENDAR, params = params)
        assertNull(PendarMotionV1.amount(custom))
        assertEquals(0.15f, custom.params[PendarMotionV1.width], 0f)
        assertEquals(0.25f, PendarMotionV1.amount(PendarMotionV1.apply(custom, 0.25f))!!, 0.0001f)
    }
}
