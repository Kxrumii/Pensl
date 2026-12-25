package id.voca.audio.ui.project

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.audio.playback.PlaybackState
import id.voca.audio.ui.common.durationText
import id.voca.audio.ui.theme.VocaTokens
import kotlin.math.abs

/**
 * Gelombang bergulir dengan garis playhead tetap di tengah (dipakai di Simple Mode dan Canvas Mode).
 * Menggeser waveform ke kanan memundurkan audio sampai detik 0:00 tepat di garis tengah; menggeser
 * ke kiri memajukan hingga akhir/ekor. Saat [zoomable] = true, dua jari mencubit untuk zoom 1×..12×
 * yang selalu terkunci di playhead tengah.
 */
@Composable
fun WaveformSeekBar(
    levels: List<Float>,
    playback: State<PlaybackState>,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    tailStartFraction: Float = 1f,
    zoomable: Boolean = false,
    dimmed: Boolean = false,
) {
    val played = MaterialTheme.colorScheme.secondary
    val rest = VocaTokens.extras.meterTrack
    val playheadColor = MaterialTheme.colorScheme.onSurface
    val divider = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val seek by rememberUpdatedState(onSeek)
    val currentTailStart by rememberUpdatedState(tailStartFraction.coerceIn(0.05f, 1f))
    val currentLevelsCount by rememberUpdatedState(levels.size)
    val description = stringResource(R.string.project_waveform_desc)
    var zoom by remember(zoomable) { mutableFloatStateOf(1f) }

    fun currentTotalMs(state: PlaybackState): Float {
        val tailStart = currentTailStart
        return if (tailStart < 0.995f && state.durationMs > 0L) {
            (state.durationMs / tailStart).coerceAtLeast((state.durationMs + state.tailDurationMs).toFloat())
        } else {
            state.durationMs.toFloat()
        }
    }

    fun currentProgress(state: PlaybackState): Float {
        val totalMs = currentTotalMs(state)
        return if (totalMs > 0f) (state.positionMs.toFloat() / totalMs).coerceIn(0f, 1f) else 0f
    }

    fun fractionToSource(worldFraction: Float): Float =
        (worldFraction.coerceIn(0f, 1f) / currentTailStart).coerceIn(0f, 1f)

    Box(modifier = modifier.fillMaxWidth().height(112.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .pointerInput(zoomable) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val startX = down.position.x
                        val startProgress = currentProgress(playback.value)
                        val baseBar = (if (zoomable) 2.8f else 2.0f).dp.toPx()
                        val baseGap = (if (zoomable) 2.0f else 1.4f).dp.toPx()
                        var dragged = false
                        var multiTouch = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (zoomable && pressed > 1) {
                                multiTouch = true
                                val factor = event.calculateZoom()
                                zoom = (zoom * factor).coerceIn(1f, 12f)
                                event.changes.forEach { it.consume() }
                            } else {
                                val count = currentLevelsCount.coerceAtLeast(1)
                                val baseTrackWidth = maxOf(size.width * 0.85f, count * (baseBar + baseGap))
                                val trackWidth = (baseTrackWidth * zoom).coerceAtLeast(1f)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!multiTouch && change.pressed) {
                                    val totalDx = change.position.x - startX
                                    if (!dragged && abs(totalDx) >= viewConfiguration.touchSlop) {
                                        dragged = true
                                    }
                                    if (dragged) {
                                        val target = (startProgress - totalDx / trackWidth).coerceIn(0f, 1f)
                                        seek(fractionToSource(target))
                                        change.consume()
                                    }
                                }
                                if (!change.pressed) {
                                    if (!multiTouch && !dragged && size.width > 0) {
                                        val centerX = size.width / 2f
                                        val target = (startProgress + (change.position.x - centerX) / trackWidth).coerceIn(0f, 1f)
                                        seek(fractionToSource(target))
                                    }
                                    change.consume()
                                    break
                                }
                            }
                        }
                    }
                }
                .semantics {
                    contentDescription = description
                    val state = playback.value
                    val duration = state.durationMs.coerceAtLeast(1L).toFloat()
                    stateDescription = "${durationText(state.positionMs)} / ${durationText(state.durationMs)}"
                    progressBarRangeInfo =
                        ProgressBarRangeInfo(state.positionMs.toFloat().coerceIn(0f, duration), 0f..duration)
                    setProgress { target ->
                        seek((target / duration).coerceIn(0f, 1f))
                        true
                    }
                },
        ) {
            val centerX = size.width / 2f
            val baseBarWidth = (if (zoomable) 2.8f else 2.0f).dp.toPx()
            val baseGap = (if (zoomable) 2.0f else 1.4f).dp.toPx()
            val count = levels.size
            val contentAlpha = if (dimmed) 0.42f else 1f

            if (count > 0) {
                val baseTrackWidth = maxOf(size.width * 0.85f, count * (baseBarWidth + baseGap))
                val trackWidth = baseTrackWidth * zoom
                val barStep = trackWidth / count
                val barWidth = (barStep - baseGap.coerceAtMost(barStep * 0.45f)).coerceAtLeast(1.2.dp.toPx())
                val state = playback.value
                val tailStart = currentTailStart
                val progressFraction = currentProgress(state)
                val playedBars = progressFraction * count

                // Garis sumbu tipis sepanjang track agar batas awal & akhir terasa jelas.
                val startX = centerX - progressFraction * trackWidth
                val endX = startX + trackWidth
                drawLine(
                    color = divider.copy(alpha = divider.alpha * 0.45f * contentAlpha),
                    start = Offset(startX.coerceAtLeast(0f), size.height / 2f),
                    end = Offset(endX.coerceAtMost(size.width), size.height / 2f),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                for (i in 0 until count) {
                    val centerBar = centerX + ((i + 0.5f) / count - progressFraction) * trackWidth
                    val x = centerBar - barWidth / 2f
                    if (x + barWidth < 0f || x > size.width) continue
                    val barFraction = (i + 0.5f) / count
                    val isTail = tailStart < 0.995f && barFraction >= tailStart
                    val height = (size.height * 0.86f * levels[i]).coerceAtLeast(2.5.dp.toPx())
                    val base = if (i < playedBars) played else rest
                    val tailAlpha = if (isTail) (if (i < playedBars) 0.65f else 0.52f) else 1f
                    drawRoundRect(
                        color = base.copy(alpha = base.alpha * tailAlpha * contentAlpha),
                        topLeft = Offset(x, (size.height - height) / 2f),
                        size = Size(barWidth, height),
                        cornerRadius = CornerRadius(barWidth / 2f),
                    )
                }

                if (tailStart < 0.995f) {
                    val tailX = centerX + (tailStart - progressFraction) * trackWidth
                    if (tailX in 0f..size.width) {
                        drawLine(
                            color = divider.copy(alpha = divider.alpha * contentAlpha),
                            start = Offset(tailX, 4.dp.toPx()),
                            end = Offset(tailX, size.height - 4.dp.toPx()),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }
            }

            // Garis playhead tetap di tengah.
            val headWidth = (if (zoomable) 2.2f else 1.8f).dp.toPx()
            drawLine(
                color = playheadColor,
                start = Offset(centerX, 2.dp.toPx()),
                end = Offset(centerX, size.height - 2.dp.toPx()),
                strokeWidth = headWidth,
                cap = StrokeCap.Round,
            )
            val dotR = (if (zoomable) 3.0f else 2.2f).dp.toPx()
            drawCircle(playheadColor, dotR, Offset(centerX, dotR + 0.5.dp.toPx()))
            drawCircle(playheadColor, dotR, Offset(centerX, size.height - dotR - 0.5.dp.toPx()))
        }

        if (zoomable && zoom > 1.05f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f))
                    .clickable { zoom = 1f }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text("1×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
