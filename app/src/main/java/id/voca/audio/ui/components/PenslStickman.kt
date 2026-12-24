package id.voca.audio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import id.voca.audio.ui.theme.VocaTokens
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Pose kontekstual maskot stickman tanpa wajah Pensl. */
enum class StickmanPose {
    /** Duduk di garis margin kanan bawah sambil menggambar gelombang suara. */
    SITTING_DRAWING,

    /** Berdiri santai menikmati musik dengan gelombang suara di sisi headphone. */
    GROOVING,

    /** Bersandar santai pada garis margin kanan sambil memegang pensil atau kapur. */
    LEANING,
}

private data class MascotPalette(
    val dark: Boolean,
    val ink: Color,
    val headFill: Color,
    val torsoFill: Color,
    val cupFill: Color,
    val cupShade: Color,
    val dot: Color,
    val accentWave: Color,
    val propBody: Color,
    val propWood: Color,
)

private fun mascotPalette(dark: Boolean): MascotPalette = if (dark) {
    MascotPalette(
        dark = true,
        ink = Color(0xFFEFECE4),
        headFill = Color(0xFF1D1F21),
        torsoFill = Color(0xFF232629),
        cupFill = Color(0xFF8EC5E8).copy(alpha = 0.48f),
        cupShade = Color(0xFF8EC5E8).copy(alpha = 0.25f),
        dot = Color(0xFFF78C83),
        accentWave = Color(0xFFE8C574),
        propBody = Color(0xFFEFECE4),
        propWood = Color(0xFFD5D1C8),
    )
} else {
    MascotPalette(
        dark = false,
        ink = Color(0xFF26231F),
        headFill = Color(0xFFF7F3EA),
        torsoFill = Color(0xFFF3EEE3),
        cupFill = Color(0xFF2B547E).copy(alpha = 0.62f),
        cupShade = Color(0xFF1E3B59).copy(alpha = 0.28f),
        dot = Color(0xFFAE2D22),
        accentWave = Color(0xFF2B547E),
        propBody = Color(0xFF5A544C),
        propWood = Color(0xFFE2CFAF),
    )
}

/**
 * Maskot Pensl terpadu tanpa wajah: proporsi, pose, dan karakter 100% sama pada mode terang
 * (Kertas & Pensil) dan gelap (Papan Tulis & Kapur). Hanya medium goresan dan alat tulis kecil
 * (pensil vs kapur) yang berubah mengikuti tema aktif.
 */
@Composable
fun PenslStickman(
    pose: StickmanPose,
    modifier: Modifier = Modifier,
) {
    val dark = VocaTokens.extras.dark
    Canvas(modifier = modifier.clearAndSetSemantics {}) {
        val scale = minOf(size.width, size.height) / 200f
        val ox = (size.width - 200f * scale) / 2f
        val oy = (size.height - 200f * scale) / 2f
        val p = mascotPalette(dark)
        withTransform({
            translate(ox, oy)
            scale(scale, scale, Offset.Zero)
        }) {
            when (pose) {
                StickmanPose.SITTING_DRAWING -> drawSittingDrawing(p)
                StickmanPose.GROOVING -> drawGrooving(p)
                StickmanPose.LEANING -> drawLeaning(p)
            }
        }
    }
}

private fun mascotHash(seed: Int): Float {
    var x = seed * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return ((x and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat()) * 2f - 1f
}

/** Goresan utama pensil ganda (terang) atau kapur berdebu (gelap). */
private fun DrawScope.drawMediumPath(
    path: Path,
    color: Color,
    p: MascotPalette,
    width: Float,
    seed: Int = 1,
    alpha: Float = 1f,
) {
    val c = color.copy(alpha = color.alpha * alpha)
    if (p.dark) {
        drawPath(
            path,
            c.copy(alpha = c.alpha * 0.16f),
            style = Stroke(width * 2.25f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path,
            c.copy(alpha = c.alpha * 0.92f),
            style = Stroke(width * 1.12f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // Serbuk debu kapur tipis di sepanjang garis.
        val pm = PathMeasure()
        pm.setPath(path, false)
        val len = pm.length
        if (len > 8f) {
            val dots = (len / 22f).toInt().coerceIn(2, 12)
            for (i in 0 until dots) {
                val dist = ((i + 0.5f) / dots) * len
                val pos = pm.getPosition(dist)
                val jx = mascotHash(seed * 31 + i * 17) * width * 0.95f
                val jy = mascotHash(seed * 53 + i * 29) * width * 0.95f
                drawCircle(c.copy(alpha = c.alpha * 0.24f), width * 0.26f, pos + Offset(jx, jy))
            }
        }
    } else {
        drawPath(
            path,
            c.copy(alpha = c.alpha * 0.92f),
            style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val dx = mascotHash(seed + 7) * 1.1f
        val dy = mascotHash(seed + 13) * 1.1f
        withTransform({ translate(dx, dy) }) {
            drawPath(
                path,
                c.copy(alpha = c.alpha * 0.28f),
                style = Stroke(width * 0.62f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private fun DrawScope.drawMediumLine(
    start: Offset,
    end: Offset,
    color: Color,
    p: MascotPalette,
    width: Float,
    seed: Int = 1,
    alpha: Float = 1f,
) {
    val mid = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f)
    val dx = end.x - start.x
    val dy = end.y - start.y
    val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len
    val wobble = mascotHash(seed * 19) * 1.3f
    val path = Path().apply {
        moveTo(start.x, start.y)
        quadraticTo(mid.x + nx * wobble, mid.y + ny * wobble, end.x, end.y)
    }
    drawMediumPath(path, color, p, width, seed, alpha)
}

/** Arsiran miring pensil tipis di dalam bentuk tertutup (mode terang saja). */
private fun DrawScope.drawClippedHatch(
    path: Path,
    bounds: Rect,
    color: Color,
    spacing: Float = 4.6f,
    strokeWidth: Float = 1.0f,
    alpha: Float = 0.22f,
) {
    clipPath(path) {
        var x = bounds.left - bounds.height
        while (x < bounds.right + bounds.height) {
            drawLine(
                color.copy(alpha = alpha),
                Offset(x, bounds.bottom),
                Offset(x + bounds.height * 0.72f, bounds.top),
                strokeWidth,
                StrokeCap.Round,
            )
            x += spacing
        }
    }
}

/** Menggambar sepatu mungil bulat di ujung kaki. */
private fun DrawScope.drawShoe(
    heel: Offset,
    toeAngleDeg: Float,
    p: MascotPalette,
    seed: Int,
    facingLeft: Boolean = false,
) {
    withTransform({
        translate(heel.x, heel.y)
        if (facingLeft) scale(-1f, 1f, Offset.Zero)
        rotate(toeAngleDeg, Offset.Zero)
    }) {
        val shoe = Path().apply {
            moveTo(-3f, -2.5f)
            cubicTo(4f, -4.5f, 12f, -1.5f, 12f, 2f)
            cubicTo(11f, 4.5f, 0f, 4.5f, -3.5f, 2f)
            close()
        }
        drawPath(shoe, p.torsoFill)
        drawMediumPath(shoe, p.ink, p, 2.2f, seed)
    }
}

/** Menggambar tangan mitten mungil bulat. */
private fun DrawScope.drawHand(center: Offset, r: Float, p: MascotPalette, seed: Int) {
    val hand = Path().apply {
        addOval(Rect(center.x - r, center.y - r * 0.85f, center.x + r, center.y + r * 0.85f))
    }
    drawPath(hand, p.torsoFill)
    drawMediumPath(hand, p.ink, p, 2.1f, seed)
}

/** Menggambar badan organik ramping seperti tetesan air/kacang. */
private fun DrawScope.drawTorso(
    neck: Offset,
    hip: Offset,
    halfWidth: Float,
    p: MascotPalette,
    seed: Int,
) {
    val angle = atan2(hip.y - neck.y, hip.x - neck.x) * (180f / PI.toFloat()) - 90f
    val len = kotlin.math.hypot(hip.x - neck.x, hip.y - neck.y)
    withTransform({
        translate(neck.x, neck.y)
        rotate(angle, Offset.Zero)
    }) {
        val body = Path().apply {
            moveTo(-halfWidth * 0.55f, 0f)
            cubicTo(-halfWidth * 1.05f, len * 0.35f, -halfWidth * 1.2f, len * 0.82f, -halfWidth * 0.8f, len)
            cubicTo(-halfWidth * 0.2f, len * 1.08f, halfWidth * 0.55f, len * 1.06f, halfWidth * 0.9f, len * 0.94f)
            cubicTo(halfWidth * 1.18f, len * 0.65f, halfWidth * 0.95f, len * 0.22f, halfWidth * 0.55f, 0f)
            close()
        }
        drawPath(body, p.torsoFill)
        if (!p.dark) {
            drawClippedHatch(
                body,
                Rect(-halfWidth * 1.3f, 0f, -halfWidth * 0.1f, len * 1.08f),
                p.ink,
                spacing = 4.5f,
                strokeWidth = 0.9f,
                alpha = 0.13f,
            )
        } else {
            drawLine(
                p.ink.copy(alpha = 0.14f),
                Offset(halfWidth * 0.6f, len * 0.2f),
                Offset(halfWidth * 0.7f, len * 0.85f),
                2.2f,
                StrokeCap.Round,
            )
        }
        drawMediumPath(body, p.ink, p, 2.5f, seed)
    }
}

/**
 * Menggambar kepala bulat tanpa wajah + headphone 3/4 chunky yang sama persis
 * di seluruh pose dan tema.
 */
private fun DrawScope.drawHeadWithHeadphones(
    center: Offset,
    radius: Float,
    tiltDeg: Float,
    p: MascotPalette,
    seed: Int,
) {
    withTransform({
        translate(center.x, center.y)
        rotate(tiltDeg, Offset.Zero)
    }) {
        // Earcup belakang (sisi kanan) mengintip dari balik kepala.
        val backCup = Path().apply {
            addOval(Rect(radius * 0.76f, -radius * 0.44f, radius * 1.24f, radius * 0.46f))
        }
        drawPath(backCup, p.cupFill)
        if (!p.dark) {
            drawClippedHatch(
                backCup,
                Rect(radius * 0.76f, -radius * 0.44f, radius * 1.24f, radius * 0.46f),
                p.cupShade,
                spacing = 4.0f,
                alpha = 0.35f,
            )
        }
        drawMediumPath(backCup, p.ink, p, 2.6f, seed + 1)

        // Kepala bulat tanpa wajah (tanpa mata, hidung, atau mulut).
        val head = Path().apply {
            moveTo(-radius * 0.04f, -radius)
            cubicTo(radius * 0.6f, -radius * 1.02f, radius * 1.02f, -radius * 0.52f, radius * 0.99f, radius * 0.06f)
            cubicTo(radius * 0.98f, radius * 0.62f, radius * 0.54f, radius * 1.02f, -radius * 0.02f, radius * 1.01f)
            cubicTo(-radius * 0.6f, radius * 1.0f, -radius * 1.02f, radius * 0.56f, -radius * 0.99f, -radius * 0.02f)
            cubicTo(-radius * 0.98f, -radius * 0.58f, -radius * 0.58f, -radius * 0.98f, -radius * 0.04f, -radius)
            close()
        }
        drawPath(head, p.headFill)
        if (!p.dark) {
            // Garis bantu konstruksi pensil sangat halus (tanpa wajah).
            val crossV = Path().apply {
                moveTo(radius * 0.06f, -radius * 0.96f)
                quadraticTo(radius * 0.22f, 0f, radius * 0.08f, radius * 0.96f)
            }
            val crossH = Path().apply {
                moveTo(-radius * 0.95f, radius * 0.08f)
                quadraticTo(radius * 0.1f, -radius * 0.04f, radius * 0.96f, radius * 0.04f)
            }
            drawPath(crossV, p.ink.copy(alpha = 0.12f), style = Stroke(1.0f, cap = StrokeCap.Round))
            drawPath(crossH, p.ink.copy(alpha = 0.12f), style = Stroke(1.0f, cap = StrokeCap.Round))
            drawClippedHatch(
                head,
                Rect(-radius, radius * 0.15f, -radius * 0.2f, radius),
                p.ink,
                spacing = 4.8f,
                strokeWidth = 0.85f,
                alpha = 0.10f,
            )
        } else {
            // Highlight kapur sangat tipis di tepi atas kepala.
            val rim = Path().apply {
                moveTo(-radius * 0.3f, -radius * 0.84f)
                quadraticTo(radius * 0.38f, -radius * 0.82f, radius * 0.72f, -radius * 0.36f)
            }
            drawPath(rim, p.ink.copy(alpha = 0.16f), style = Stroke(2.2f, cap = StrokeCap.Round))
        }
        drawMediumPath(head, p.ink, p, 2.7f, seed + 2)

        // Headband headphone chunky miring 3/4.
        val band = Path().apply {
            moveTo(-radius * 1.05f, -radius * 0.16f)
            cubicTo(-radius * 1.15f, -radius * 1.48f, radius * 0.96f, -radius * 1.56f, radius * 1.06f, -radius * 0.32f)
        }
        // Outline tebal + isi biru pensil/kapur.
        drawPath(band, p.ink, style = Stroke(radius * 0.34f, cap = StrokeCap.Round))
        drawPath(band, if (p.dark) Color(0xFF1D1F21) else p.headFill, style = Stroke(radius * 0.22f, cap = StrokeCap.Round))
        drawPath(band, p.cupFill, style = Stroke(radius * 0.22f, cap = StrokeCap.Round))
        drawMediumPath(band, p.ink, p, 1.3f, seed + 3, alpha = 0.45f)

        // Earcup depan (kiri) chunky 3/4.
        val frontCup = Path().apply {
            addOval(Rect(-radius * 1.30f, -radius * 0.48f, -radius * 0.62f, radius * 0.66f))
        }
        drawPath(frontCup, p.cupFill)
        if (!p.dark) {
            drawClippedHatch(
                frontCup,
                Rect(-radius * 1.30f, -radius * 0.48f, -radius * 0.62f, radius * 0.66f),
                p.cupShade,
                spacing = 3.8f,
                alpha = 0.32f,
            )
        } else {
            val smudge = Path().apply {
                moveTo(-radius * 1.08f, -radius * 0.26f)
                quadraticTo(-radius * 0.94f, radius * 0.08f, -radius * 1.02f, radius * 0.42f)
            }
            drawPath(smudge, p.ink.copy(alpha = 0.20f), style = Stroke(2.4f, cap = StrokeCap.Round))
        }
        drawMediumPath(frontCup, p.ink, p, 2.7f, seed + 4)

        // Cincin dalam earcup depan.
        val innerRing = Path().apply {
            addOval(Rect(-radius * 1.15f, -radius * 0.28f, -radius * 0.78f, radius * 0.46f))
        }
        drawMediumPath(innerRing, p.ink, p, 1.6f, seed + 5, alpha = 0.65f)

        // Titik indikator rekam kecil (merah pensil / koral kapur).
        val dotCenter = Offset(-radius * 0.97f, radius * 0.20f)
        drawCircle(p.dot, radius * 0.11f, dotCenter)
        drawCircle(p.ink.copy(alpha = 0.5f), radius * 0.11f, dotCenter, style = Stroke(1.0f))
    }
}

/** Menggambar pensil kayu kecil (mode terang) atau batang kapur pendek (mode gelap). */
private fun DrawScope.drawProp(
    tip: Offset,
    tail: Offset,
    p: MascotPalette,
    seed: Int,
) {
    val angle = atan2(tail.y - tip.y, tail.x - tip.x) * (180f / PI.toFloat())
    val len = kotlin.math.hypot(tail.x - tip.x, tail.y - tip.y)
    withTransform({
        translate(tip.x, tip.y)
        rotate(angle, Offset.Zero)
    }) {
        if (p.dark) {
            // Batang kapur pendek agak tumpul.
            val chalk = Path().apply {
                moveTo(0f, -2.5f)
                lineTo(len, -3.5f)
                lineTo(len, 3.5f)
                lineTo(0f, 2.5f)
                close()
            }
            drawPath(chalk, p.propBody.copy(alpha = 0.85f))
            drawMediumPath(chalk, p.ink, p, 1.8f, seed)
            drawLine(p.propWood.copy(alpha = 0.4f), Offset(len * 0.15f, -1.5f), Offset(len * 0.85f, -2f), 1.4f, StrokeCap.Round)
        } else {
            // Pensil kayu kecil runcing.
            val woodEnd = len * 0.26f
            val ferruleStart = len * 0.84f
            val body = Path().apply {
                moveTo(woodEnd, -3.2f)
                lineTo(len, -3.2f)
                lineTo(len, 3.2f)
                lineTo(woodEnd, 3.2f)
                close()
            }
            val tipPath = Path().apply {
                moveTo(0f, 0f)
                lineTo(woodEnd, -3.2f)
                lineTo(woodEnd, 3.2f)
                close()
            }
            drawPath(tipPath, p.propWood)
            drawPath(body, p.headFill)
            drawPath(
                Path().apply {
                    addRect(Rect(ferruleStart, -3.2f, len * 0.94f, 3.2f))
                },
                p.propBody.copy(alpha = 0.45f),
            )
            // Ujung grafit hitam.
            drawPath(
                Path().apply {
                    moveTo(0f, 0f)
                    lineTo(woodEnd * 0.36f, -1.2f)
                    lineTo(woodEnd * 0.36f, 1.2f)
                    close()
                },
                p.ink,
            )
            drawMediumPath(tipPath, p.ink, p, 1.7f, seed)
            drawMediumPath(body, p.ink, p, 1.7f, seed + 1)
        }
    }
}

private fun DrawScope.drawSittingDrawing(p: MascotPalette) {
    // Garis margin horizontal tempat maskot duduk.
    drawMediumLine(Offset(10f, 156f), Offset(124f, 156f), p.ink, p, 1.9f, seed = 10, alpha = 0.55f)
    if (!p.dark) {
        for (i in 0..8) {
            val x = 36f + i * 9f
            drawLine(p.ink.copy(alpha = 0.14f), Offset(x, 159f), Offset(x - 6f, 165f), 1.0f, StrokeCap.Round)
        }
    }

    // Lengan kiri menopang ke belakang.
    val leftArm = Path().apply {
        moveTo(64f, 118f)
        quadraticTo(48f, 134f, 34f, 154f)
    }
    drawMediumPath(leftArm, p.ink, p, 2.7f, seed = 11)
    drawHand(Offset(32f, 154f), 4.2f, p, seed = 12)

    // Kaki belakang & depan menekuk santai.
    val backLeg = Path().apply {
        moveTo(72f, 148f)
        lineTo(86f, 134f)
        lineTo(96f, 153f)
    }
    drawMediumPath(backLeg, p.ink, p, 2.7f, seed = 13)
    drawShoe(Offset(96f, 153f), 8f, p, seed = 14)

    // Badan ramping duduk.
    drawTorso(neck = Offset(72f, 111f), hip = Offset(68f, 154f), halfWidth = 11.5f, p = p, seed = 15)

    // Kaki depan.
    val frontLeg = Path().apply {
        moveTo(74f, 149f)
        lineTo(100f, 132f)
        lineTo(114f, 154f)
    }
    drawMediumPath(frontLeg, p.ink, p, 2.7f, seed = 16)
    drawShoe(Offset(114f, 154f), -12f, p, seed = 17)

    // Kepala & headphone 3/4.
    drawHeadWithHeadphones(center = Offset(78f, 80f), radius = 29f, tiltDeg = -10f, p = p, seed = 20)

    // Lengan kanan memegang pensil/kapur menggambar gelombang suara.
    val rightArm = Path().apply {
        moveTo(78f, 119f)
        quadraticTo(96f, 132f, 115f, 128f)
    }
    drawMediumPath(rightArm, p.ink, p, 2.7f, seed = 25)
    drawProp(tip = Offset(125f, 154f), tail = Offset(112f, 114f), p = p, seed = 26)
    drawHand(Offset(116f, 129f), 4.0f, p, seed = 27)

    // Gelombang suara ekspresif yang baru digambar dari ujung pensil/kapur.
    val wave = Path().apply {
        moveTo(125f, 154f)
        cubicTo(132f, 142f, 138f, 168f, 145f, 152f)
        cubicTo(151f, 138f, 157f, 167f, 165f, 154f)
        cubicTo(172f, 144f, 179f, 159f, 189f, 156f)
    }
    drawMediumPath(wave, p.accentWave, p, 2.0f, seed = 28, alpha = 0.85f)
}

private fun DrawScope.drawGrooving(p: MascotPalette) {
    // Bayangan/garis pijakan halus di bawah kaki.
    drawMediumLine(Offset(58f, 177f), Offset(132f, 177f), p.ink, p, 1.5f, seed = 30, alpha = 0.28f)

    // Lengan kiri berayun santai.
    val leftArm = Path().apply {
        moveTo(86f, 115f)
        quadraticTo(68f, 128f, 62f, 144f)
    }
    drawMediumPath(leftArm, p.ink, p, 2.7f, seed = 31)
    drawHand(Offset(60f, 146f), 4.2f, p, seed = 32)

    // Kaki kiri menapak, kaki kanan melangkah riang.
    val leftLeg = Path().apply {
        moveTo(92f, 147f)
        lineTo(84f, 163f)
        lineTo(80f, 175f)
    }
    val rightLeg = Path().apply {
        moveTo(104f, 146f)
        lineTo(122f, 156f)
        lineTo(134f, 146f)
    }
    drawMediumPath(leftLeg, p.ink, p, 2.7f, seed = 33)
    drawShoe(Offset(80f, 175f), -6f, p, seed = 34, facingLeft = true)
    drawMediumPath(rightLeg, p.ink, p, 2.7f, seed = 35)
    drawShoe(Offset(134f, 146f), -35f, p, seed = 36)

    // Badan ramping sedikit membungkuk menikmati musik.
    drawTorso(neck = Offset(94f, 108f), hip = Offset(98f, 148f), halfWidth = 12f, p = p, seed = 37)

    // Lengan kanan terangkat menikmati irama.
    val rightArm = Path().apply {
        moveTo(103f, 114f)
        quadraticTo(120f, 124f, 134f, 104f)
    }
    drawMediumPath(rightArm, p.ink, p, 2.7f, seed = 38)
    drawHand(Offset(136f, 101f), 4.4f, p, seed = 39)

    // Kepala & headphone 3/4.
    drawHeadWithHeadphones(center = Offset(90f, 75f), radius = 30f, tiltDeg = -11f, p = p, seed = 40)

    // Gelombang suara memancar dari sisi kanan headphone.
    val w1 = Path().apply {
        moveTo(133f, 59f)
        quadraticTo(140f, 70f, 135f, 82f)
    }
    val w2 = Path().apply {
        moveTo(142f, 51f)
        quadraticTo(153f, 69f, 144f, 88f)
    }
    val w3 = Path().apply {
        moveTo(152f, 70f)
        cubicTo(158f, 56f, 163f, 82f, 169f, 68f)
        cubicTo(173f, 60f, 178f, 73f, 184f, 69f)
    }
    drawMediumPath(w1, p.accentWave, p, 2.1f, seed = 45, alpha = 0.85f)
    drawMediumPath(w2, p.accentWave, p, 1.9f, seed = 46, alpha = 0.72f)
    drawMediumPath(w3, p.ink, p, 1.5f, seed = 47, alpha = 0.45f)
}

private fun DrawScope.drawLeaning(p: MascotPalette) {
    // Garis margin kanan tempat maskot bersandar + garis lantai kecil.
    drawMediumLine(Offset(184f, 18f), Offset(184f, 184f), p.ink, p, 2.0f, seed = 50, alpha = 0.58f)
    drawMediumLine(Offset(118f, 177f), Offset(190f, 177f), p.ink, p, 1.5f, seed = 51, alpha = 0.30f)

    // Lengan kanan bersandar santai di garis margin.
    val rightArm = Path().apply {
        moveTo(168f, 110f)
        quadraticTo(179f, 124f, 178f, 140f)
    }
    drawMediumPath(rightArm, p.ink, p, 2.6f, seed = 52)
    drawHand(Offset(178f, 141f), 4.0f, p, seed = 53)

    // Kaki belakang lurus, kaki depan menyilang santai.
    val backLeg = Path().apply {
        moveTo(172f, 143f)
        lineTo(176f, 160f)
        lineTo(172f, 175f)
    }
    drawMediumPath(backLeg, p.ink, p, 2.7f, seed = 54)
    drawShoe(Offset(172f, 175f), -4f, p, seed = 55, facingLeft = true)

    // Badan ramping bersandar miring ke garis margin.
    drawTorso(neck = Offset(162f, 104f), hip = Offset(170f, 144f), halfWidth = 11.5f, p = p, seed = 56)

    // Kaki depan menyilang.
    val frontLeg = Path().apply {
        moveTo(162f, 143f)
        lineTo(150f, 159f)
        lineTo(160f, 175f)
    }
    drawMediumPath(frontLeg, p.ink, p, 2.7f, seed = 57)
    drawShoe(Offset(160f, 175f), -8f, p, seed = 58, facingLeft = true)

    // Lengan kiri memegang pensil atau kapur dengan santai.
    val leftArm = Path().apply {
        moveTo(156f, 111f)
        quadraticTo(138f, 121f, 145f, 133f)
    }
    drawMediumPath(leftArm, p.ink, p, 2.7f, seed = 59)
    drawProp(tip = Offset(122f, 143f), tail = Offset(152f, 129f), p = p, seed = 60)
    drawHand(Offset(145f, 132f), 4.1f, p, seed = 61)

    // Kepala & headphone 3/4 (earcup belakang menempel alami pada garis margin x=184).
    drawHeadWithHeadphones(center = Offset(146f, 75f), radius = 27f, tiltDeg = -8f, p = p, seed = 65)
}
