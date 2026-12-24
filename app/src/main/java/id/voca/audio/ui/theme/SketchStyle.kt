package id.voca.audio.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mesin gaya visual organik **Opsi B (Ekspresif)** untuk Pensl:
 * - Mode terang (**Kertas & Pensil**): tekstur serat kertas hangat, goresan ganda pensil grafit 2B,
 *   sedikit overshoot di sudut, dan arsiran diagonal halus pada status terpilih.
 * - Mode gelap (**Papan Tulis & Kapur**): tekstur batu tulis abu arang berdebu, aura kapur lembut
 *   di sekeliling goresan, serta butiran serbuk kapur mikro.
 *
 * Semua acakan memakai hash deterministik berbasis seed supaya garis tidak bergetar tiap frame.
 */
private fun hash01(seed: Int): Float {
    var x = seed * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return ((x and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat())
}

private fun hashSigned(seed: Int): Float = hash01(seed) * 2f - 1f

/**
 * Tile tekstur kertas (terang) atau papan tulis abu arang (gelap) berukuran kecil (192x192 px)
 * yang dibuat sekali per mode dan diulang via [ImageShader].
 */
private fun createSurfaceTile(dark: Boolean): ImageBitmap {
    val size = 192
    val bitmap = ImageBitmap(size, size)
    val androidBmp = bitmap.asAndroidBitmap()
    val base = if (dark) Color(0xFF1D1F21) else Color(0xFFF7F3EA)
    val pixels = IntArray(size * size)
    val baseR = (base.red * 255f).toInt()
    val baseG = (base.green * 255f).toInt()
    val baseB = (base.blue * 255f).toInt()

    for (y in 0 until size) {
        for (x in 0 until size) {
            val idx = y * size + x
            val fine = hashSigned(idx * 17 + if (dark) 91 else 13)
            val med = hashSigned((x / 4) * 73 + (y / 4) * 191 + if (dark) 7 else 29)
            val soft = hashSigned((x / 12) * 151 + (y / 12) * 313 + if (dark) 43 else 61)
            if (dark) {
                // Tekstur papan tulis abu arang matte tanpa pola berulang, dengan debu kapur halus.
                val speck = if (hash01(idx * 31 + 5) > 0.990f) 14f else 0f
                val delta = (fine * 2.6f + med * 1.9f + soft * 1.5f + speck).toInt()
                val r = (baseR + delta).coerceIn(22, 54)
                val g = (baseG + delta + 1).coerceIn(24, 56)
                val b = (baseB + delta + 2).coerceIn(26, 58)
                pixels[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            } else {
                // Serat kertas sketsa hangat lembut tanpa garis periodik.
                val fiber = if (hash01(idx * 19 + 41) > 0.986f) -5f else 0f
                val delta = (fine * 2.4f + med * 1.6f + soft * 1.1f + fiber).toInt()
                val r = (baseR + delta).coerceIn(230, 252)
                val g = (baseG + delta).coerceIn(224, 248)
                val b = (baseB + delta - 1).coerceIn(213, 239)
                pixels[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }
    androidBmp.setPixels(pixels, 0, size, 0, 0, size, size)
    return bitmap
}

/** Latar permukaan kertas (terang) atau papan tulis abu arang berdebu (gelap). */
@Composable
fun Modifier.sketchSurfaceBackground(): Modifier {
    val dark = VocaTokens.extras.dark
    val brush = remember(dark) {
        val tile = createSurfaceTile(dark)
        ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    }
    return this.drawBehind {
        drawRect(brush = brush)
        if (!dark) {
            // Titik buku sketsa sangat tipis agar kertas terasa hidup tapi tetap tenang.
            val step = 28.dp.toPx()
            val dotColor = Color(0xFF9F9686).copy(alpha = 0.14f)
            var y = step / 2f
            while (y < size.height) {
                var x = step / 2f
                while (x < size.width) {
                    drawCircle(dotColor, 0.8.dp.toPx(), Offset(x, y))
                    x += step
                }
                y += step
            }
        } else {
            // Sedikit debu kapur mengambang di tepi papan tulis.
            val dust = Color(0xFFEAE6DC).copy(alpha = 0.045f)
            drawRect(dust, Offset(0f, 0f), Size(size.width, size.height))
        }
    }
}

/** Membangun satu segmen garis tangan bergelombang halus (deterministik). */
internal fun buildSketchSegmentPath(
    start: Offset,
    end: Offset,
    seed: Int,
    wobblePx: Float,
    segments: Int = 4,
): Path {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len
    return Path().apply {
        moveTo(start.x, start.y)
        for (i in 1..segments) {
            val t0 = (i - 1).toFloat() / segments
            val t1 = i.toFloat() / segments
            val tm = (t0 + t1) * 0.5f
            val endJitter = if (i == segments) 0f else hashSigned(seed * 31 + i * 17) * wobblePx
            val ctrlJitter = hashSigned(seed * 53 + i * 29 + 7) * wobblePx * 1.15f
            val cx = start.x + dx * tm + nx * ctrlJitter
            val cy = start.y + dy * tm + ny * ctrlJitter
            val ex = start.x + dx * t1 + nx * endJitter
            val ey = start.y + dy * t1 + ny * endJitter
            quadraticTo(cx, cy, ex, ey)
        }
    }
}

/** Menggambar satu garis pensil ganda (terang) atau garis kapur berbutir (gelap). */
fun DrawScope.drawSketchLine(
    start: Offset,
    end: Offset,
    color: Color,
    dark: Boolean,
    strokeWidthPx: Float,
    seed: Int = 1,
    pathEffect: PathEffect? = null,
) {
    val wobble = (if (dark) 0.95f else 0.78f).dp.toPx()
    val primary = buildSketchSegmentPath(start, end, seed, wobble, segments = 4)
    if (dark) {
        // Aura debu kapur tipis di sekeliling goresan utama.
        drawPath(
            primary,
            color.copy(alpha = color.alpha * 0.16f),
            style = Stroke(strokeWidthPx * 2.15f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = pathEffect),
        )
        drawPath(
            primary,
            color.copy(alpha = color.alpha * 0.90f),
            style = Stroke(strokeWidthPx * 1.12f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = pathEffect),
        )
        // Bintik debu kapur sepanjang garis (deterministik).
        val dx = end.x - start.x
        val dy = end.y - start.y
        val count = ((sqrt(dx * dx + dy * dy)) / 18.dp.toPx()).toInt().coerceIn(2, 16)
        for (i in 0 until count) {
            val t = hash01(seed * 41 + i * 13)
            val jitter = hashSigned(seed * 67 + i * 19) * strokeWidthPx * 1.4f
            val dot = Offset(start.x + dx * t + jitter, start.y + dy * t - jitter * 0.5f)
            drawCircle(color.copy(alpha = color.alpha * 0.24f), strokeWidthPx * 0.42f, dot)
        }
    } else {
        // Pass pensil utama + pass tipis sedikit bergeser (gaya grafit ekspresif).
        drawPath(
            primary,
            color.copy(alpha = color.alpha * 0.92f),
            style = Stroke(strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = pathEffect),
        )
        val ghostOffset = Offset(hashSigned(seed + 11) * 0.7f.dp.toPx(), hashSigned(seed + 23) * 0.7f.dp.toPx())
        val ghost = buildSketchSegmentPath(start + ghostOffset, end - ghostOffset * 0.5f, seed + 97, wobble * 1.25f, segments = 3)
        drawPath(
            ghost,
            color.copy(alpha = color.alpha * 0.30f),
            style = Stroke(strokeWidthPx * 0.65f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = pathEffect),
        )
    }
}

/** Menggambar arsiran miring pensil/kapur ringan di dalam bidang. */
fun DrawScope.drawSketchHatch(
    topLeft: Offset,
    size: Size,
    color: Color,
    spacingPx: Float = 8.dp.toPx(),
    alpha: Float = 0.08f,
) {
    if (size.width <= 0f || size.height <= 0f) return
    val hatchColor = color.copy(alpha = alpha)
    val strokeW = 0.9.dp.toPx()
    clipRect(topLeft.x, topLeft.y, topLeft.x + size.width, topLeft.y + size.height) {
        var x = topLeft.x - size.height
        val endX = topLeft.x + size.width + size.height
        while (x < endX) {
            drawLine(
                hatchColor,
                Offset(x, topLeft.y + size.height),
                Offset(x + size.height * 0.85f, topLeft.y),
                strokeW,
                StrokeCap.Round,
            )
            x += spacingPx
        }
    }
}

/** Menggambar bingkai kotak bergaya sketsa pensil (overshoot halus) atau kapur berdebu. */
fun DrawScope.drawSketchRect(
    topLeft: Offset,
    size: Size,
    color: Color,
    dark: Boolean,
    strokeWidthPx: Float,
    cornerRadiusPx: Float = 6.dp.toPx(),
    seed: Int = 1,
    dashed: Boolean = false,
) {
    val l = topLeft.x
    val t = topLeft.y
    val r = l + size.width
    val b = t + size.height
    val c = cornerRadiusPx.coerceAtMost(minOf(size.width, size.height) * 0.25f)
    val overshoot = if (dark || dashed) 0f else (1.5f * (strokeWidthPx / 1.4.dp.toPx().coerceAtLeast(1f))).dp.toPx().coerceAtMost(2.2.dp.toPx())
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx()), 0f) else null

    drawSketchLine(Offset(l + c - overshoot, t), Offset(r - c + overshoot, t), color, dark, strokeWidthPx, seed + 1, effect)
    drawSketchLine(Offset(r, t + c - overshoot), Offset(r, b - c + overshoot), color, dark, strokeWidthPx, seed + 2, effect)
    drawSketchLine(Offset(r - c + overshoot, b), Offset(l + c - overshoot, b), color, dark, strokeWidthPx, seed + 3, effect)
    drawSketchLine(Offset(l, b - c + overshoot), Offset(l, t + c - overshoot), color, dark, strokeWidthPx, seed + 4, effect)

    // Sudut melengkung lembut menyambung 4 sisi.
    if (c > 0.5f) {
        val style = Stroke(strokeWidthPx * if (dark) 1.08f else 0.96f, cap = StrokeCap.Round, pathEffect = effect)
        val cornerPath = Path().apply {
            moveTo(l, t + c); quadraticTo(l, t, l + c, t)
            moveTo(r - c, t); quadraticTo(r, t, r, t + c)
            moveTo(r, b - c); quadraticTo(r, b, r - c, b)
            moveTo(l + c, b); quadraticTo(l, b, l, b - c)
        }
        if (dark) {
            drawPath(cornerPath, color.copy(alpha = color.alpha * 0.16f), style = Stroke(strokeWidthPx * 2.1f, cap = StrokeCap.Round))
        }
        drawPath(cornerPath, color.copy(alpha = color.alpha * 0.90f), style = style)
    }
}

/** Menggambar lingkaran sketsa halus (untuk port node dan ornamen). */
fun DrawScope.drawSketchCircle(
    center: Offset,
    radius: Float,
    color: Color,
    dark: Boolean,
    strokeWidthPx: Float,
    seed: Int = 1,
) {
    val steps = 40
    val wobble = (radius * 0.035f).coerceAtMost(1.3.dp.toPx())
    val phase1 = hash01(seed * 17) * (2.0 * PI)
    val phase2 = hash01(seed * 31) * (2.0 * PI)
    val path = Path()
    for (i in 0..steps) {
        val angle = (i.toFloat() / steps) * (2.0 * PI)
        val wave = sin(angle * 3.0 + phase1) * 0.55 + cos(angle * 2.0 + phase2) * 0.45
        val r = radius + (wave * wobble).toFloat()
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    if (dark) {
        drawPath(path, color.copy(alpha = color.alpha * 0.18f), style = Stroke(strokeWidthPx * 2.0f, join = StrokeJoin.Round))
    }
    drawPath(path, color.copy(alpha = color.alpha * 0.92f), style = Stroke(strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Border bergaya pensil (terang) atau kapur (gelap) dengan opsi arsiran tipis. */
fun Modifier.sketchBorder(
    color: Color,
    dark: Boolean,
    strokeWidth: Dp = 1.35.dp,
    cornerRadius: Dp = 8.dp,
    seed: Int = 1,
    hatched: Boolean = false,
    hatchColor: Color = color,
    dashed: Boolean = false,
): Modifier = this.drawBehind {
    if (hatched) {
        drawSketchHatch(Offset.Zero, size, hatchColor, spacingPx = 9.dp.toPx(), alpha = if (dark) 0.09f else 0.065f)
    }
    val inset = strokeWidth.toPx() * 0.7f
    val rectSize = Size(max(0f, size.width - inset * 2f), max(0f, size.height - inset * 2f))
    drawSketchRect(
        topLeft = Offset(inset, inset),
        size = rectSize,
        color = color,
        dark = dark,
        strokeWidthPx = strokeWidth.toPx(),
        cornerRadiusPx = cornerRadius.toPx(),
        seed = seed,
        dashed = dashed,
    )
}

/** Garis pembatas horizontal bergaya goresan pensil atau kapur. */
@Composable
fun SketchDivider(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.outlineVariant,
    thickness: Dp = 1.25.dp,
    seed: Int = 1,
) {
    val dark = VocaTokens.extras.dark
    Canvas(modifier = modifier.fillMaxWidth().height(maxOf(thickness, 3.dp))) {
        val y = size.height / 2f
        drawSketchLine(Offset(2.dp.toPx(), y), Offset(size.width - 2.dp.toPx(), y), color, dark, thickness.toPx(), seed)
    }
}

/** Membantu menghitung deviasi titik kontrol kurva kabel agar tampak digambar tangan tanpa lepas dari port. */
internal fun sketchCableJitter(seed: Int, amplitudePx: Float): Float =
    hashSigned(seed * 71 + 19) * amplitudePx

internal fun sketchDistance(a: Offset, b: Offset): Float =
    abs(a.x - b.x) + abs(a.y - b.y)
