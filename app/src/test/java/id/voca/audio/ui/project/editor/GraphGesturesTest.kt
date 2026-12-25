package id.voca.audio.ui.project.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphGesturesTest {
    @Test
    fun edge_auto_pan_is_zero_in_center_and_ramps_quadratically_near_edges() {
        val size = Size(400f, 600f)
        val center = computeEdgeAutoPan(Offset(200f, 300f), size)
        assertFalse(center.active)
        assertEquals(Offset.Zero, center.velocityDpPerSec)

        val midLeft = computeEdgeAutoPan(Offset(26f, 300f), size)
        assertTrue(midLeft.active)
        assertTrue(midLeft.velocityDpPerSec.x < 0f)
        assertEquals(0.5f, midLeft.left, 1e-4f)
        assertEquals(-172.5f, midLeft.velocityDpPerSec.x, 1e-3f)

        val hardRight = computeEdgeAutoPan(Offset(400f, 300f), size)
        assertEquals(1f, hardRight.right, 1e-4f)
        assertEquals(AUTO_PAN_MAX_DP_PER_SEC, hardRight.velocityDpPerSec.x, 1e-3f)

        val topCorner = computeEdgeAutoPan(Offset(0f, 0f), size)
        assertEquals(-AUTO_PAN_MAX_DP_PER_SEC, topCorner.velocityDpPerSec.x, 1e-3f)
        assertEquals(-AUTO_PAN_MAX_DP_PER_SEC, topCorner.velocityDpPerSec.y, 1e-3f)
    }

    @Test
    fun handle_hit_uses_screen_dp_and_disables_below_min_scale() {
        val size = Size(400f, 600f)
        val card = Size(GraphCardWidth, GraphCardHeight)
        val viewOk = GraphViewport(Offset.Zero, 0.6f)
        val anchorOk = viewOk.toScreen(Offset(card.width / 2f - 21f, 0f), size)
        assertTrue(hitNodeHandleScreen(Offset.Zero, card, viewOk, size, anchorOk + Offset(20f, 0f)))
        assertFalse(hitNodeHandleScreen(Offset.Zero, card, viewOk, size, anchorOk + Offset(26f, 0f)))

        val viewSmall = GraphViewport(Offset.Zero, 0.5f)
        val anchorSmall = viewSmall.toScreen(Offset(card.width / 2f - 21f, 0f), size)
        assertFalse(hitNodeHandleScreen(Offset.Zero, card, viewSmall, size, anchorSmall))
    }

    @Test
    fun body_hit_enforces_48dp_minimum_touch_target_when_zoomed_out() {
        val size = Size(400f, 600f)
        val card = Size(GraphCardWidth, GraphCardHeight)
        // Pada scale 0.2f, kartu 208x64 hanya ~41.6x12.8 dp di layar; hitbox wajib minimal 48x48 dp.
        val viewTiny = GraphViewport(Offset.Zero, 0.2f)
        val screenCenter = viewTiny.toScreen(Offset.Zero, size)
        assertNotNull(hitNodeBodyScreen(Offset.Zero, card, viewTiny, size, screenCenter + Offset(23f, 23f)))
        assertNull(hitNodeBodyScreen(Offset.Zero, card, viewTiny, size, screenCenter + Offset(25f, 0f)))
    }

    @Test
    fun port_hit_radius_never_steals_node_center_when_zoomed_out() {
        val card = Size(GraphCardWidth, GraphCardHeight)
        assertEquals(10f, portHitRadiusDp(card, scale = 1.0f, overCard = true, prioritizeInput = false, isInput = false), 1e-4f)
        assertEquals(10f, portHitRadiusDp(card, scale = 0.6f, overCard = true, prioritizeInput = false, isInput = false), 1e-4f)
        for (scale in listOf(0.35f, 0.30f, 0.25f, 0.20f)) {
            val radius = portHitRadiusDp(card, scale = scale, overCard = true, prioritizeInput = false, isInput = false)
            val halfHeightScreen = GraphCardHeight * 0.5f * scale
            assertTrue("scale=$scale radius=$radius halfH=$halfHeightScreen", radius < halfHeightScreen * 0.6f)
        }
        assertEquals(24f, portHitRadiusDp(card, scale = 0.25f, overCard = false, prioritizeInput = false, isInput = false), 1e-4f)
        assertEquals(24f, portHitRadiusDp(card, scale = 0.25f, overCard = true, prioritizeInput = true, isInput = true), 1e-4f)
    }
}
