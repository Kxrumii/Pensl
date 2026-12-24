package id.voca.audio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import id.voca.audio.ui.theme.VocaTokens

/**
 * Maskot orisinal Pensl: stickman ber-headphone yang warnanya otomatis mengikuti
 * tema aktif (goresan grafit pada Kertas & Pensil, goresan kapur pada Papan Tulis & Kapur).
 */
@Composable
fun PenslMascot(
    modifier: Modifier = Modifier.size(96.dp),
) {
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onBackground
    val headFill = scheme.surfaceContainerLow
    val accent = scheme.secondary
    val sparkle = scheme.tertiary
    val recordDot = VocaTokens.extras.record

    Canvas(modifier = modifier) {
        val side = size.minDimension
        val u = side / 120f
        val ox = (size.width - side) / 2f
        val oy = (size.height - side) / 2f
        fun pt(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)

        // Latar kertas/kapur melingkar tipis agar maskot menyatu lembut.
        drawCircle(
            color = scheme.surfaceContainerHigh.copy(alpha = 0.72f),
            radius = 52f * u,
            center = pt(60f, 60f),
        )

        // Badan & lengan stickman.
        drawLine(
            color = ink,
            start = pt(60f, 77f),
            end = pt(60f, 97f),
            strokeWidth = 4.2f * u,
            cap = StrokeCap.Round,
        )
        val arms = Path().apply {
            moveTo(pt(43f, 92f).x, pt(43f, 92f).y)
            quadraticTo(pt(52f, 80f).x, pt(52f, 80f).y, pt(60f, 84f).x, pt(60f, 84f).y)
            quadraticTo(pt(68f, 80f).x, pt(68f, 80f).y, pt(77f, 92f).x, pt(77f, 92f).y)
        }
        drawPath(arms, ink, style = Stroke(width = 3.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Kepala.
        val headCenter = pt(60f, 55f)
        val headR = 22f * u
        drawCircle(color = headFill, radius = headR, center = headCenter)
        drawCircle(color = ink, radius = headR, center = headCenter, style = Stroke(width = 4f * u))

        // Mata & senyum ramah.
        drawCircle(color = ink, radius = 2.6f * u, center = pt(52.5f, 53.5f))
        drawCircle(color = ink, radius = 2.6f * u, center = pt(67.5f, 53.5f))
        val smile = Path().apply {
            moveTo(pt(54f, 62f).x, pt(54f, 62f).y)
            quadraticTo(pt(60f, 68f).x, pt(60f, 68f).y, pt(66f, 62f).x, pt(66f, 62f).y)
        }
        drawPath(smile, ink, style = Stroke(width = 3f * u, cap = StrokeCap.Round))

        // Headband headphone melengkung di atas kepala.
        val band = Path().apply {
            moveTo(pt(33f, 52f).x, pt(33f, 52f).y)
            cubicTo(
                pt(33f, 29f).x, pt(33f, 29f).y,
                pt(46f, 20f).x, pt(46f, 20f).y,
                pt(60f, 20f).x, pt(60f, 20f).y,
            )
            cubicTo(
                pt(74f, 20f).x, pt(74f, 20f).y,
                pt(87f, 29f).x, pt(87f, 29f).y,
                pt(87f, 52f).x, pt(87f, 52f).y,
            )
        }
        drawPath(band, ink, style = Stroke(width = 4.5f * u, cap = StrokeCap.Round))

        // Earcup kiri & kanan (aksen biru pensil / kapur + outline grafit/kapur).
        val cupSize = Size(12.5f * u, 22f * u)
        val cupRadius = CornerRadius(6.2f * u, 6.2f * u)
        val leftCup = pt(27f, 44f)
        drawRoundRect(color = accent, topLeft = leftCup, size = cupSize, cornerRadius = cupRadius)
        drawRoundRect(color = ink, topLeft = leftCup, size = cupSize, cornerRadius = cupRadius, style = Stroke(3.2f * u))
        val rightCup = pt(80.5f, 44f)
        drawRoundRect(color = accent, topLeft = rightCup, size = cupSize, cornerRadius = cupRadius)
        drawRoundRect(color = ink, topLeft = rightCup, size = cupSize, cornerRadius = cupRadius, style = Stroke(3.2f * u))

        // Titik indikator rekam kecil pada earcup kanan.
        drawCircle(color = recordDot, radius = 2.1f * u, center = pt(86.8f, 49.5f))

        // Gelombang suara lembut di kanan.
        val wave1 = Path().apply {
            moveTo(pt(97.5f, 49.5f).x, pt(97.5f, 49.5f).y)
            quadraticTo(pt(101.5f, 55f).x, pt(101.5f, 55f).y, pt(97.5f, 60.5f).x, pt(97.5f, 60.5f).y)
        }
        drawPath(wave1, accent, style = Stroke(width = 2.8f * u, cap = StrokeCap.Round))
        val wave2 = Path().apply {
            moveTo(pt(102.5f, 44.5f).x, pt(102.5f, 44.5f).y)
            quadraticTo(pt(108f, 55f).x, pt(108f, 55f).y, pt(102.5f, 65.5f).x, pt(102.5f, 65.5f).y)
        }
        drawPath(wave2, sparkle, style = Stroke(width = 2.4f * u, cap = StrokeCap.Round))

        // Goresan kilau kecil di kiri atas.
        drawLine(sparkle, pt(22f, 27f), pt(22f, 35f), strokeWidth = 2.4f * u, cap = StrokeCap.Round)
        drawLine(sparkle, pt(18f, 31f), pt(26f, 31f), strokeWidth = 2.4f * u, cap = StrokeCap.Round)
    }
}
