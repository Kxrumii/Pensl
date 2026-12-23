package id.voca.audio.core.audio

import id.voca.engine.PcmCacheReader
import java.io.File
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Puncak (0..1) dari cache PCM, diringkas menjadi paling banyak [bars] bagian sama panjang. Dibaca per blok. */
fun waveformPeaks(cache: File, bars: Int): List<Float> = PcmCacheReader(cache).use { reader ->
    val count = minOf(bars.toLong(), reader.frames).toInt()
    if (count <= 0) return emptyList()
    val peaks = FloatArray(count)
    val left = FloatArray(8_192)
    val right = FloatArray(8_192)
    var frame = 0L
    while (true) {
        val n = reader.read(left, right, left.size)
        if (n <= 0) break
        for (i in 0 until n) {
            val bucket = (frame * count / reader.frames).toInt()
            peaks[bucket] = max(peaks[bucket], max(abs(left[i]), abs(right[i])))
            frame++
        }
    }
    peaks.toList()
}

/**
 * Memetakan puncak linear ke tinggi batang 0..1. Rekaman mikrofon biasanya pelan, jadi puncak dinormalisasi
 * terhadap persentil ke-98 (satu batuk keras tidak menekan semuanya), diubah ke dB dengan lantai [floorDb], lalu
 * dilengkungkan [gamma] supaya jeda terlihat jelas lebih pendek dari bicara (D-062).
 */
fun waveformDisplayLevels(peaks: List<Float>, floorDb: Float = -36f, gamma: Float = 1.5f): List<Float> {
    if (peaks.isEmpty()) return emptyList()
    val sorted = peaks.sorted()
    val reference = sorted[((sorted.size - 1) * 0.98f).toInt()].coerceAtLeast(MinPeakReference)
    return peaks.map { peak ->
        val db = 20f * log10(max(peak, 1e-6f) / reference)
        ((db - floorDb) / -floorDb).coerceIn(0f, 1f).pow(gamma)
    }
}

/** Sekitar -30 dBFS. Tanpa batas ini rekaman nyaris hening tampil setinggi bicara. */
private const val MinPeakReference = 0.03f
