package id.voca.audio.ui.record

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.AbPlaybackState
import id.voca.audio.core.audio.SyncedAbAudioPlayer
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.theme.VocaTokens
import id.voca.dsp.PracticeAudioAnalyzer
import java.util.Locale
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Jumlah batang gelombang maksimal. Puncak dari analisis diringkas ke sini supaya gambar tetap murah. */
private const val MaxWaveformBars = 120

/**
 * Pemutar rekaman: gelombang yang bisa diketuk atau digeser untuk pindah posisi, waktu, lalu
 * tombol mundur, putar atau jeda, dan maju. Posisi dibaca di fase gambar dan hanya label waktu
 * yang dikomposisi ulang tiap pembaruan posisi.
 */
@Composable
fun RecordPlayer(
    player: SyncedAbAudioPlayer,
    waveformPeaksCsv: String?,
    modifier: Modifier = Modifier,
) {
    val state = player.state.collectAsStateWithLifecycle()
    val bars = remember(waveformPeaksCsv) {
        waveformDisplayLevels(downsamplePeaks(PracticeAudioAnalyzer.csvToPeaks(waveformPeaksCsv), MaxWaveformBars))
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WaveformSeekBar(
            bars = bars,
            state = state,
            onSeek = { fraction ->
                val duration = state.value.durationMs
                if (duration > 0L) player.seekToMs((fraction * duration).toLong())
            },
        )
        PositionLabels(state)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val loaded = state.value.isLoaded
            IconButton(
                enabled = loaded,
                onClick = { player.seekToMs(state.value.positionMs - 10_000L) },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_replay_10),
                    contentDescription = stringResource(R.string.record_player_back10),
                )
            }
            PlayPauseButton(state = state, onToggle = {
                if (state.value.isPlaying) player.pause() else player.play()
            })
            IconButton(
                enabled = loaded,
                onClick = { player.seekToMs(state.value.positionMs + 10_000L) },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_forward_10),
                    contentDescription = stringResource(R.string.record_player_forward10),
                )
            }
        }
    }
}

@Composable
private fun PlayPauseButton(state: State<AbPlaybackState>, onToggle: () -> Unit) {
    val playing = state.value.isPlaying
    IconButton(
        enabled = state.value.isLoaded,
        onClick = onToggle,
        modifier = Modifier.size(64.dp),
    ) {
        Icon(
            painter = painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = stringResource(if (playing) R.string.record_player_pause else R.string.record_player_play),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp),
        )
    }
}

@Composable
private fun PositionLabels(state: State<AbPlaybackState>) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        NumericText(text = formatClock(state.value.positionMs), style = MaterialTheme.typography.titleMedium)
        NumericText(
            text = formatClock(state.value.durationMs),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Gelombang berupa batang. Bagian yang sudah diputar memakai warna aksen. Posisi dibaca di dalam
 * lambda gambar, jadi menggeser posisi tidak memicu recomposition.
 */
@Composable
private fun WaveformSeekBar(
    bars: List<Float>,
    state: State<AbPlaybackState>,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val played = MaterialTheme.colorScheme.primary
    val rest = VocaTokens.extras.meterTrack
    val desc = stringResource(R.string.record_waveform_desc)
    val stateText = stringResource(
        R.string.record_waveform_state_fmt,
        formatClock(state.value.positionMs),
        formatClock(state.value.durationMs),
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset -> onSeek((offset.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ -> onSeek((change.position.x / size.width).coerceIn(0f, 1f)) }
            }
            .semantics {
                contentDescription = desc
                stateDescription = stateText
                val duration = state.value.durationMs.coerceAtLeast(1L).toFloat()
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = state.value.positionMs.toFloat().coerceIn(0f, duration),
                    range = 0f..duration,
                )
                setProgress { target ->
                    onSeek((target / duration).coerceIn(0f, 1f))
                    true
                }
            },
    ) {
        val count = max(bars.size, 1)
        val gap = 2.dp.toPx()
        val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
        val mid = size.height / 2f
        val duration = state.value.durationMs
        val fraction = if (duration > 0L) (state.value.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
        val playedBars = (fraction * count)
        for (i in 0 until count) {
            val amp = (bars.getOrNull(i) ?: 0.04f).coerceIn(0.04f, 1f)
            val h = (size.height * amp).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                color = if (i < playedBars) played else rest,
                topLeft = Offset(i * (barW + gap), mid - h / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f),
            )
        }
    }
}

/** Meringkas puncak ke paling banyak [maxBars] batang dengan mengambil nilai terbesar tiap kelompok. */
internal fun downsamplePeaks(peaks: List<Float>, maxBars: Int): List<Float> {
    if (peaks.isEmpty() || maxBars <= 0) return emptyList()
    if (peaks.size <= maxBars) return peaks
    val out = ArrayList<Float>(maxBars)
    for (i in 0 until maxBars) {
        val from = (i.toLong() * peaks.size / maxBars).toInt()
        val to = (((i + 1).toLong() * peaks.size / maxBars).toInt()).coerceAtLeast(from + 1)
        var peak = 0f
        for (j in from until to.coerceAtMost(peaks.size)) peak = max(peak, peaks[j])
        out.add(peak)
    }
    return out
}

/**
 * Memetakan puncak linear (0..1 terhadap full-scale) ke tinggi batang 0..1 untuk tampilan. Rekaman dari
 * mikrofon biasanya pelan (puncak 0,02 sampai 0,07), jadi memakai nilai linear membuat bicara dan hening
 * sama-sama pendek. Puncak dinormalisasi terhadap persentil ke-98 (sehingga satu batuk keras tidak
 * menekan semuanya), diubah ke dB dengan lantai [floorDb], lalu dilengkungkan [gamma] supaya jeda dan
 * noise rendah terlihat jelas lebih pendek dari bicara.
 */
internal fun waveformDisplayLevels(peaks: List<Float>, floorDb: Float = -36f, gamma: Float = 1.5f): List<Float> {
    if (peaks.isEmpty()) return emptyList()
    val sorted = peaks.sorted()
    val ref = sorted[((sorted.size - 1) * 0.98f).toInt()].coerceAtLeast(MinPeakReference)
    return peaks.map { peak ->
        val db = 20f * log10(max(peak, 1e-6f) / ref)
        val linear = ((db - floorDb) / -floorDb).coerceIn(0f, 1f)
        linear.pow(gamma)
    }
}

/**
 * Batas bawah acuan puncak (sekitar -30 dBFS). Tanpa batas ini rekaman yang nyaris hening tetap
 * dinormalisasi ke tinggi penuh, sehingga noise ruangan tampak seperti bicara.
 */
private const val MinPeakReference = 0.03f

internal fun formatClock(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
}
