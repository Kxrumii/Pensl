package id.voca.audio.ui.project.editor

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import id.voca.audio.ui.theme.VocaTokens
import id.voca.engine.NodeType

/** Ikon efek vektor kecil bergaya sketsa pensil/kapur yang sama dipakai di Canvas, AddNodeSheet, dan Daftar. */
@Composable
internal fun EffectTypeIcon(
    type: NodeType,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val dark = VocaTokens.extras.dark
    Canvas(modifier = modifier) {
        drawEffectIcon(type, center, size.minDimension * 0.42f, tint, dark)
    }
}

/** Bentuk setiap keluarga efek tetap bisa dibedakan di tema monokrom dengan goresan ganda pensil / glow kapur. */
internal fun DrawScope.drawEffectIcon(
    t: NodeType,
    center: Offset,
    r: Float,
    ink: Color,
    dark: Boolean = false,
) {
    val echoOff = Offset(r * 0.055f, r * 0.045f)
    fun at(x: Float, y: Float) = center + Offset(x * r, y * r)
    fun line(x: Float, y: Float, xx: Float, yy: Float, sw: Float = r * 0.16f) {
        val a = at(x, y)
        val b = at(xx, yy)
        if (dark) {
            drawLine(ink.copy(alpha = ink.alpha * 0.16f), a, b, sw * 2.05f, StrokeCap.Round)
            drawLine(ink.copy(alpha = ink.alpha * 0.94f), a, b, sw * 1.05f, StrokeCap.Round)
        } else {
            drawLine(ink.copy(alpha = ink.alpha * 0.28f), a + echoOff, b + echoOff, sw * 0.56f, StrokeCap.Round)
            drawLine(ink.copy(alpha = ink.alpha * 0.94f), a, b, sw, StrokeCap.Round)
        }
    }
    fun strokePath(path: Path, sw: Float, alphaMul: Float = 1f) {
        val c = ink.copy(alpha = ink.alpha * alphaMul)
        if (dark) {
            drawPath(path, c.copy(alpha = c.alpha * 0.16f), style = Stroke(sw * 2.05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, c.copy(alpha = c.alpha * 0.94f), style = Stroke(sw * 1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            withTransform({ translate(echoOff.x, echoOff.y) }) {
                drawPath(path, c.copy(alpha = c.alpha * 0.28f), style = Stroke(sw * 0.56f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawPath(path, c.copy(alpha = c.alpha * 0.94f), style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    fun strokeArc(startAngle: Float, sweepAngle: Float, topLeft: Offset, size: Size, sw: Float) {
        if (dark) {
            drawArc(ink.copy(alpha = ink.alpha * 0.16f), startAngle, sweepAngle, false, topLeft, size, style = Stroke(sw * 2.05f, cap = StrokeCap.Round))
            drawArc(ink.copy(alpha = ink.alpha * 0.94f), startAngle, sweepAngle, false, topLeft, size, style = Stroke(sw * 1.05f, cap = StrokeCap.Round))
        } else {
            drawArc(ink.copy(alpha = ink.alpha * 0.28f), startAngle, sweepAngle, false, topLeft + echoOff, size, style = Stroke(sw * 0.56f, cap = StrokeCap.Round))
            drawArc(ink.copy(alpha = ink.alpha * 0.94f), startAngle, sweepAngle, false, topLeft, size, style = Stroke(sw, cap = StrokeCap.Round))
        }
    }
    fun dot(pos: Offset, radius: Float) {
        if (dark) {
            drawCircle(ink.copy(alpha = ink.alpha * 0.18f), radius * 1.65f, pos)
            drawCircle(ink.copy(alpha = ink.alpha * 0.94f), radius, pos)
        } else {
            drawCircle(ink.copy(alpha = ink.alpha * 0.24f), radius, pos + echoOff * 0.7f)
            drawCircle(ink.copy(alpha = ink.alpha * 0.94f), radius, pos)
        }
    }

    when (t) {
        NodeType.NOISE_REDUCTION -> {
            line(-.85f, .25f, -.45f, .25f)
            line(-.45f, .25f, -.25f, -.45f)
            line(-.25f, -.45f, .0f, .55f)
            line(.0f, .55f, .22f, -.1f)
            line(.22f, -.1f, .85f, -.1f)
            dot(at(.62f, -.62f), r * .14f)
        }
        NodeType.SHIMMER -> {
            val star = Path().apply {
                moveTo(center.x, center.y - r)
                for (i in 0..3) {
                    val x = if (i < 2) r else -r
                    val y = if (i == 0 || i == 3) -r else r
                    val end = if (i % 2 == 0) center + Offset(x, 0f) else center + Offset(0f, y)
                    quadraticTo(center.x + x * .14f, center.y + y * .14f, end.x, end.y)
                }
                close()
            }
            strokePath(star, r * .16f)
            line(.56f, -.72f, .99f, -.72f)
            line(.775f, -.935f, .775f, -.505f)
        }
        NodeType.OUTPUT -> {
            line(-.9f, -.3f, -.9f, .3f)
            for (y in listOf(-1f, 1f)) {
                line(-.9f, .3f * y, -.56f, .3f * y)
                line(-.56f, .3f * y, .02f, .8f * y)
            }
            line(.02f, -.8f, .02f, .8f)
            strokeArc(-43f, 86f, at(-.61f, -.69f), Size(1.38f * r, 1.38f * r), r * .15f)
        }
        NodeType.MIX, NodeType.EQ3, NodeType.EQ5, NodeType.FILTER, NodeType.HPF -> {
            for (i in -1..1) {
                val x = i * .66f
                val y = if (i == 0) -.38f else .2f - i * .18f
                line(x, -.8f, x, .8f)
                line(x - .18f, y, x + .18f, y)
            }
        }
        NodeType.LIMITER, NodeType.GAIN, NodeType.COMPRESSOR, NodeType.EXPANDER, NodeType.DEESSER -> {
            line(-.8f, .8f, .22f, -.22f)
            line(.22f, -.22f, .84f, if (t == NodeType.LIMITER) -.22f else -.47f)
            line(-.8f, -.78f, .84f, -.78f)
        }
        NodeType.DELAY, NodeType.REVERB -> {
            for (i in -1..1) {
                val x = i * .55f
                val h = when (i) { -1 -> .72f; 0 -> .45f; else -> .24f }
                line(x, -h, x, h)
            }
            strokeArc(-55f, 110f, at(-.25f, -.6f), Size(1.1f * r, 1.2f * r), r * .14f)
        }
        NodeType.CHORUS, NodeType.DOUBLER, NodeType.FLANGER, NodeType.PHASER, NodeType.VIBRATO, NodeType.TREMOLO -> {
            val wave = Path().apply {
                moveTo(at(-.9f, .15f).x, at(-.9f, .15f).y)
                cubicTo(at(-.45f, -.75f).x, at(-.45f, -.75f).y, at(.05f, .85f).x, at(.05f, .85f).y, at(.9f, -.1f).x, at(.9f, -.1f).y)
            }
            strokePath(wave, r * .15f)
            if (t == NodeType.CHORUS || t == NodeType.DOUBLER) {
                val echo = Path().apply {
                    moveTo(at(-.78f, .48f).x, at(-.78f, .48f).y)
                    cubicTo(at(-.3f, -.32f).x, at(-.3f, -.32f).y, at(.15f, .92f).x, at(.15f, .92f).y, at(.85f, .24f).x, at(.85f, .24f).y)
                }
                strokePath(echo, r * .12f, alphaMul = 0.6f)
            }
        }
        NodeType.PITCH, NodeType.PITCH_HQ -> {
            line(-.65f, .65f, .45f, -.45f)
            line(-.05f, -.45f, .45f, -.45f)
            line(.45f, -.45f, .45f, .05f)
            if (t == NodeType.PITCH_HQ) {
                dot(at(-.55f, -.52f), r * .13f)
            }
        }
        NodeType.SATURATION, NodeType.BITCRUSHER -> {
            if (t == NodeType.BITCRUSHER) {
                line(-.85f, .55f, -.45f, .55f)
                line(-.45f, .55f, -.45f, -.15f)
                line(-.45f, -.15f, .0f, -.15f)
                line(.0f, -.15f, .0f, -.65f)
                line(.0f, -.65f, .45f, -.65f)
                line(.45f, -.65f, .45f, .35f)
                line(.45f, .35f, .85f, .35f)
            } else {
                val s = Path().apply {
                    moveTo(at(-.85f, .65f).x, at(-.85f, .65f).y)
                    cubicTo(at(-.25f, .65f).x, at(-.25f, .65f).y, at(-.15f, -.65f).x, at(-.15f, -.65f).y, at(.85f, -.65f).x, at(.85f, -.65f).y)
                }
                strokePath(s, r * .16f)
            }
        }
        NodeType.PAN, NodeType.WIDTH -> {
            line(-.82f, 0f, .82f, 0f)
            line(-.82f, 0f, -.48f, -.34f)
            line(-.82f, 0f, -.48f, .34f)
            line(.82f, 0f, .48f, -.34f)
            line(.82f, 0f, .48f, .34f)
        }
        else -> {
            for (i in -2..2) {
                val h = when (i) { -1 -> .9f; 0 -> .54f; 1 -> .7f; else -> .22f }
                line(i * .42f, -h, i * .42f, h)
            }
        }
    }
}
