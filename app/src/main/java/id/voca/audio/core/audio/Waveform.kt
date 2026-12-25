package id.voca.audio.core.audio

import id.voca.engine.GraphSpec
import id.voca.engine.NodeType
import id.voca.engine.OfflineExport
import id.voca.engine.PcmCacheReader
import id.voca.engine.RenderOutcome
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Data gelombang tampilan beserta batas durasi sumber vs total (termasuk ekor efek). */
data class WaveformData(
    val levels: List<Float>,
    val sourceDurationMs: Long,
    val totalDurationMs: Long,
    val processed: Boolean,
) {
    val tailStartFraction: Float
        get() = if (totalDurationMs > 0L) (sourceDurationMs.toFloat() / totalDurationMs).coerceIn(0f, 1f) else 1f
}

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
 * Membaca puncak (0..1) dari berkas WAV IEEE float 32-bit secara streaming.
 * Mengembalikan pasangan `(peaks, totalFrames)`.
 */
fun waveformPeaksFromWavFloat(wav: File, bars: Int): Pair<List<Float>, Long> {
    if (bars <= 0 || !wav.isFile) return emptyList<Float>() to 0L
    BufferedInputStream(FileInputStream(wav), 32 * 1024).use { input ->
        fun readExact(dst: ByteArray, length: Int = dst.size): Boolean {
            var offset = 0
            while (offset < length) {
                val n = input.read(dst, offset, length - offset)
                if (n <= 0) return false
                offset += n
            }
            return true
        }

        val riff = ByteArray(12)
        if (!readExact(riff)) return emptyList<Float>() to 0L
        if (String(riff, 0, 4, Charsets.US_ASCII) != "RIFF" || String(riff, 8, 4, Charsets.US_ASCII) != "WAVE") {
            return emptyList<Float>() to 0L
        }

        val header = ByteArray(8)
        var channels = 0
        var bitsPerSample = 0
        var audioFormat = 0
        var dataBytes = -1L

        while (readExact(header)) {
            val chunkId = String(header, 0, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(header, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
            if (chunkId == "fmt ") {
                if (chunkSize < 16L) return emptyList<Float>() to 0L
                val fmt = ByteArray(chunkSize.toInt())
                if (!readExact(fmt)) return emptyList<Float>() to 0L
                val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                audioFormat = bb.short.toInt() and 0xFFFF
                channels = bb.short.toInt() and 0xFFFF
                bb.int // sampleRate
                bb.int // byteRate
                bb.short // blockAlign
                bitsPerSample = bb.short.toInt() and 0xFFFF
            } else if (chunkId == "data") {
                dataBytes = chunkSize
                break
            } else {
                var toSkip = chunkSize + (chunkSize and 1L)
                while (toSkip > 0L) {
                    val skipped = input.skip(toSkip)
                    if (skipped <= 0L) return emptyList<Float>() to 0L
                    toSkip -= skipped
                }
            }
        }

        if (audioFormat != 3 || bitsPerSample != 32 || channels <= 0 || dataBytes < 0L) {
            return emptyList<Float>() to 0L
        }
        val bytesPerFrame = channels * 4
        val totalFrames = dataBytes / bytesPerFrame
        val count = minOf(bars.toLong(), totalFrames).toInt()
        if (count <= 0) return emptyList<Float>() to totalFrames

        val peaks = FloatArray(count)
        val chunkFrames = 8_192
        val byteBuf = ByteArray(chunkFrames * bytesPerFrame)
        val floatBuf = ByteBuffer.wrap(byteBuf).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        var frame = 0L
        var remainingFrames = totalFrames
        while (remainingFrames > 0L) {
            val framesNow = minOf(chunkFrames.toLong(), remainingFrames).toInt()
            val bytesNow = framesNow * bytesPerFrame
            if (!readExact(byteBuf, bytesNow)) break
            floatBuf.rewind()
            for (i in 0 until framesNow) {
                var peak = 0f
                for (ch in 0 until channels) {
                    val sample = floatBuf.get()
                    val a = if (sample.isFinite()) abs(sample) else 0f
                    if (a > peak) peak = a
                }
                val bucket = (frame * count / totalFrames).toInt().coerceIn(0, count - 1)
                if (peak > peaks[bucket]) peaks[bucket] = peak
                frame++
            }
            remainingFrames -= framesNow
        }
        return peaks.toList() to frame
    }
}

/**
 * Menghitung waveform hasil graf (termasuk ekor efek) untuk audio sampai [maxSourceSeconds].
 * Mengembalikan `null` bila durasi melebihi batas atau render gagal/dibatalkan.
 */
suspend fun waveformProcessed(
    cache: File,
    graph: GraphSpec,
    tempDir: File,
    bars: Int = 360,
    maxSourceSeconds: Long = 180L,
    render: suspend (GraphSpec, File, File) -> RenderOutcome = { g, s, o -> OfflineExport.render(g, s, o) },
): WaveformData? {
    val sourceFrames = try {
        PcmCacheReader(cache).use { it.frames }
    } catch (_: Exception) {
        return null
    }
    if (sourceFrames <= 0L || sourceFrames > maxSourceSeconds * SAMPLE_RATE) return null
    val sourceMs = sourceFrames * 1_000L / SAMPLE_RATE
    val hasActiveEffect = graph.nodes.any {
        !it.bypass && it.type != NodeType.SOURCE && it.type != NodeType.OUTPUT && !it.type.kotlinOnly
    }
    if (!hasActiveEffect) {
        val peaks = try {
            waveformPeaks(cache, bars)
        } catch (_: Exception) {
            return null
        }
        return WaveformData(waveformDisplayLevels(peaks), sourceMs, sourceMs, processed = false)
    }

    tempDir.mkdirs()
    val tmp = File(tempDir, "waveform-${UUID.randomUUID()}.wav")
    return try {
        when (val outcome = render(graph, cache, tmp)) {
            is RenderOutcome.Success -> {
                val (peaks, readFrames) = waveformPeaksFromWavFloat(tmp, bars)
                if (peaks.isEmpty()) return null
                val totalFrames = max(outcome.frames, readFrames)
                val totalMs = max(sourceMs, totalFrames * 1_000L / SAMPLE_RATE)
                WaveformData(waveformDisplayLevels(peaks), sourceMs, totalMs, processed = true)
            }
            RenderOutcome.Cancelled, is RenderOutcome.Failed -> null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } finally {
        tmp.delete()
    }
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
private const val SAMPLE_RATE = 48_000L
