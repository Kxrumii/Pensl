package id.voca.audio.ui.project

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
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
 * Gelombang yang bisa diketuk atau digeser untuk pindah posisi. Posisi dibaca di dalam lambda gambar, jadi
 * pemutaran tidak memicu recomposition gelombangnya.
 *
 * Saat [tailStartFraction] < 1f, bagian setelah garis batas menampilkan ekor efek dengan warna lebih lembut.
 * Saat [zoomable] = true, pengguna dapat mencubit (1x..8x) dan menggeser horizontal di Simple Mode.
 */
@Composable
fun WaveformSeekBar(
    levels: List<Float>,
    playback: State<PlaybackState>,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    tailStartFraction: Float = 1f,
    zoomable: Boolean = false,
) {
    val played = MaterialTheme.colorScheme.secondary
    val rest = VocaTokens.extras.meterTrack
    val divider = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val seek by rememberUpdatedState(onSeek)
    val currentTailStart by rememberUpdatedState(tailStartFraction.coerceIn(0.05f, 1f))
    val description = stringResource(R.string.project_waveform_desc)
    var zoom by remember(zoomable) { mutableFloatStateOf(1f) }
    var scroll by remember(zoomable) { mutableFloatStateOf(0f) }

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
                        var dragged = false
                        var multiTouch = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (zoomable && pressed > 1) {
                                multiTouch = true
                                val factor = event.calculateZoom()
                                val pan = event.calculatePan().x
                                val nextZoom = (zoom * factor).coerceIn(1f, 8f)
                                val visibleFraction = 1f / nextZoom
                                val maxScroll = (1f - visibleFraction).coerceAtLeast(0f)
                                val deltaScroll = if (size.width > 0) -pan / (size.width * nextZoom) else 0f
                                zoom = nextZoom
                                scroll = (scroll + deltaScroll).coerceIn(0f, maxScroll)
                                event.changes.forEach { it.consume() }
                            } else {
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!multiTouch && change.pressed) {
                                    if (!dragged && abs(change.position.x - startX) >= viewConfiguration.touchSlop) {
                                        dragged = true
                                    }
                                    if (dragged) {
                                        if (zoomable && zoom > 1.05f) {
                                            val delta = change.position.x - change.previousPosition.x
                                            val maxScroll = (1f - 1f / zoom).coerceAtLeast(0f)
                                            scroll = (scroll - delta / (size.width * zoom)).coerceIn(0f, maxScroll)
                                        } else if (size.width > 0) {
                                            val localX = (change.position.x / size.width).coerceIn(0f, 1f)
                                            seek(fractionToSource(scroll + localX / zoom))
                                        }
                                        change.consume()
                                    }
                                }
                                if (!change.pressed) {
                                    if (!multiTouch && !dragged && size.width > 0) {
                                        val localX = (change.position.x / size.width).coerceIn(0f, 1f)
                                        seek(fractionToSource(scroll + localX / zoom))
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
            val count = levels.size
            if (count == 0) return@Canvas
            val visibleWidth = size.width * zoom
            val offsetX = -scroll * visibleWidth
            val gap = 2.dp.toPx()
            val barWidth = ((visibleWidth - gap * (count - 1)) / count).coerceAtLeast(1f)
            val state = playback.value
            val tailStart = tailStartFraction.coerceIn(0.05f, 1f)
            val totalMs = if (tailStart < 0.995f && state.durationMs > 0L) {
                (state.durationMs / tailStart).coerceAtLeast((state.durationMs + state.tailDurationMs).toFloat())
            } else {
                state.durationMs.toFloat()
            }
            val progressFraction = if (totalMs > 0f) (state.positionMs.toFloat() / totalMs).coerceIn(0f, 1f) else 0f
            val playedBars = progressFraction * count

            for (i in 0 until count) {
                val x = offsetX + i * (barWidth + gap)
                if (x + barWidth < 0f || x > size.width) continue
                val barFraction = (i + 0.5f) / count
                val isTail = tailStart < 0.995f && barFraction >= tailStart
                val height = (size.height * levels[i]).coerceAtLeast(3.dp.toPx())
                val base = if (i < playedBars) played else rest
                val color = if (isTail) base.copy(alpha = if (i < playedBars) 0.65f else 0.55f) else base
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, (size.height - height) / 2f),
                    size = Size(barWidth, height),
                    cornerRadius = CornerRadius(barWidth / 2f),
                )
            }

            if (tailStart < 0.995f) {
                val tailX = offsetX + tailStart * visibleWidth
                if (tailX in 0f..size.width) {
                    drawLine(divider, Offset(tailX, 4.dp.toPx()), Offset(tailX, size.height - 4.dp.toPx()), 1.dp.toPx())
                }
            }
        }

        if (zoomable && zoom > 1.05f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f))
                    .clickable {
                        zoom = 1f
                        scroll = 0f
                    }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text("1×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
