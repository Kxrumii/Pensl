package id.voca.audio.ui.project

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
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

/**
 * Gelombang yang bisa diketuk atau digeser untuk pindah posisi. Posisi dibaca di dalam lambda gambar, jadi
 * pemutaran tidak memicu recomposition gelombangnya.
 */
@Composable
fun WaveformSeekBar(
    levels: List<Float>,
    playback: State<PlaybackState>,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val played = MaterialTheme.colorScheme.primary
    val rest = VocaTokens.extras.meterTrack
    val seek by rememberUpdatedState(onSeek)
    val description = stringResource(R.string.project_waveform_desc)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp)
            .pointerInput(Unit) {
                detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ -> seek((change.position.x / size.width).coerceIn(0f, 1f)) }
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
        val gap = 2.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
        val state = playback.value
        val playedBars = if (state.durationMs > 0L) state.positionMs.toFloat() / state.durationMs * count else 0f
        for (i in 0 until count) {
            val height = (size.height * levels[i]).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                color = if (i < playedBars) played else rest,
                topLeft = Offset(i * (barWidth + gap), (size.height - height) / 2f),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}
