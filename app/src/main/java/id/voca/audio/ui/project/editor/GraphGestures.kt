package id.voca.audio.ui.project.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.abs

internal const val HOLD_TO_DRAG_MS = 220L
internal const val HANDLE_MIN_SCALE = 0.55f
internal const val HANDLE_HIT_RADIUS_DP = 24f
internal const val MIN_NODE_HIT_DP = 48f
internal const val AUTO_PAN_EDGE_DP = 52f
internal const val AUTO_PAN_GRACE_MS = 120L
internal const val AUTO_PAN_MIN_DP_PER_SEC = 90f
internal const val AUTO_PAN_MAX_DP_PER_SEC = 420f
internal const val DOUBLE_TAP_TIMEOUT_MS = 280L
internal const val DOUBLE_TAP_SLOP_DP = 32f

internal data class EdgePanVelocity(
    val velocityDpPerSec: Offset,
    val left: Float,
    val right: Float,
    val top: Float,
    val bottom: Float,
) {
    val active: Boolean get() = velocityDpPerSec != Offset.Zero
}

private fun edgeRamp(distanceToEdge: Float): Pair<Float, Float> {
    if (distanceToEdge >= AUTO_PAN_EDGE_DP) return 0f to 0f
    val t = ((AUTO_PAN_EDGE_DP - distanceToEdge) / AUTO_PAN_EDGE_DP).coerceIn(0f, 1f)
    val speed = AUTO_PAN_MIN_DP_PER_SEC + (AUTO_PAN_MAX_DP_PER_SEC - AUTO_PAN_MIN_DP_PER_SEC) * t * t
    return t to speed
}

/** Menghitung kecepatan auto-pan kamera (screen dp/detik) saat pointer berada di zona tepi. */
internal fun computeEdgeAutoPan(pointerDp: Offset, viewSizeDp: Size): EdgePanVelocity {
    if (viewSizeDp.width <= 0f || viewSizeDp.height <= 0f) {
        return EdgePanVelocity(Offset.Zero, 0f, 0f, 0f, 0f)
    }
    val (left, leftSpeed) = edgeRamp(pointerDp.x)
    val (right, rightSpeed) = edgeRamp(viewSizeDp.width - pointerDp.x)
    val (top, topSpeed) = edgeRamp(pointerDp.y)
    val (bottom, bottomSpeed) = edgeRamp(viewSizeDp.height - pointerDp.y)
    val vx = rightSpeed - leftSpeed
    val vy = bottomSpeed - topSpeed
    return EdgePanVelocity(Offset(vx, vy), left, right, top, bottom)
}

/** Hitbox handle kanan dihitung dalam screen dp dan dinonaktifkan di bawah [HANDLE_MIN_SCALE]. */
internal fun hitNodeHandleScreen(
    centerWorld: Offset,
    cardSize: Size,
    view: GraphViewport,
    viewSizeDp: Size,
    pointerDp: Offset,
): Boolean {
    if (view.scale < HANDLE_MIN_SCALE) return false
    val anchorWorld = centerWorld + Offset(cardSize.width / 2f - 21f, 0f)
    val anchorScreen = view.toScreen(anchorWorld, viewSizeDp)
    return (anchorScreen - pointerDp).getDistance() <= HANDLE_HIT_RADIUS_DP
}

/**
 * Hitbox badan node di screen dp dengan ukuran minimum 48×48 dp saat zoom-out.
 * Mengembalikan jarak kuadrat ke pusat kartu bila kena, atau `null` bila meleset.
 */
internal fun hitNodeBodyScreen(
    centerWorld: Offset,
    cardSize: Size,
    view: GraphViewport,
    viewSizeDp: Size,
    pointerDp: Offset,
): Float? {
    val screenCenter = view.toScreen(centerWorld, viewSizeDp)
    val halfW = maxOf(cardSize.width * view.scale, MIN_NODE_HIT_DP) / 2f
    val halfH = maxOf(cardSize.height * view.scale, MIN_NODE_HIT_DP) / 2f
    val dx = pointerDp.x - screenCenter.x
    val dy = pointerDp.y - screenCenter.y
    return if (abs(dx) <= halfW && abs(dy) <= halfH) dx * dx + dy * dy else null
}

/** Radius sentuh port dalam dp layar; saat jari di atas kartu node dan zoom kecil, jaga pusat kartu tetap bisa diketuk. */
internal fun portHitRadiusDp(
    cardSize: Size,
    scale: Float,
    overCard: Boolean,
    prioritizeInput: Boolean,
    isInput: Boolean,
): Float {
    if (!overCard || (prioritizeInput && isInput)) return 24f
    val halfMinEdgeScreen = minOf(cardSize.width, cardSize.height) * 0.5f * scale
    return minOf(10f, halfMinEdgeScreen * 0.55f)
}
