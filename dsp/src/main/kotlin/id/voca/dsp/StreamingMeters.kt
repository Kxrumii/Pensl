package id.voca.dsp

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pengukur loudness terintegrasi BS.1770-4 yang menerima sinyal per potongan. Hasilnya sama
 * dengan [LoudnessNormalizer.measureIntegratedLufs] pada sinyal yang sama, dengan memori yang
 * tetap (satu jendela 400 md) ditambah satu angka daya per 100 md.
 */
class StreamingLoudnessMeter(sampleRate: Int) {
    private val stage1: BiquadFilter
    private val stage2: BiquadFilter
    private val blockSize = (0.4 * sampleRate).toInt().coerceAtLeast(1)
    private val hopSize = (0.1 * sampleRate).toInt().coerceAtLeast(1)
    private val ring = DoubleArray(blockSize)
    private val blockPowers = ArrayList<Double>()
    private var total = 0L

    init {
        require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
        val filters = LoudnessNormalizer.createKWeightingFilters(sampleRate)
        stage1 = filters.first
        stage2 = filters.second
    }

    fun add(samples: FloatArray) {
        for (i in samples.indices) {
            val s1 = stage1.processSample(samples[i].toDouble())
            val w = stage2.processSample(s1)
            ring[(total % blockSize).toInt()] = w * w
            total++
            if (total >= blockSize && (total - blockSize) % hopSize == 0L) {
                var sum = 0.0
                val start = ((total - blockSize) % blockSize).toInt()
                for (k in 0 until blockSize) {
                    sum += ring[(start + k) % blockSize]
                }
                val ms = sum / blockSize
                if (ms > SILENCE_MEAN_SQUARE) {
                    val blockLufs = -0.691 + 10.0 * log10(ms)
                    if (blockLufs > ABSOLUTE_GATE_LUFS) blockPowers.add(ms)
                }
            }
        }
    }

    fun integratedLufs(): Double {
        if (total == 0L) return Double.NEGATIVE_INFINITY
        if (total < blockSize) {
            var sum = 0.0
            for (k in 0 until total.toInt()) sum += ring[k]
            val ms = sum / total
            return if (ms <= SILENCE_MEAN_SQUARE) Double.NEGATIVE_INFINITY else -0.691 + 10.0 * log10(ms)
        }
        if (blockPowers.isEmpty()) return Double.NEGATIVE_INFINITY

        val ungatedMeanPower = blockPowers.average()
        val relativeThresholdLufs = -0.691 + 10.0 * log10(ungatedMeanPower) - 10.0
        var gatedSum = 0.0
        var gatedCount = 0
        for (power in blockPowers) {
            val blockLufs = -0.691 + 10.0 * log10(power)
            if (blockLufs > relativeThresholdLufs) {
                gatedSum += power
                gatedCount++
            }
        }
        if (gatedCount == 0) return Double.NEGATIVE_INFINITY
        return -0.691 + 10.0 * log10(gatedSum / gatedCount)
    }

    private companion object {
        const val ABSOLUTE_GATE_LUFS = -70.0
        const val SILENCE_MEAN_SQUARE = 1e-12
    }
}

/**
 * Versi streaming dari [NoiseFloorAnalyzer.measureNoiseFloorDb] (persentil 10%) dan
 * [NoiseFloorAnalyzer.measureRoomToneDb] (persentil 50%). Yang disimpan hanya satu angka dB
 * per jendela, bukan sampelnya.
 */
class StreamingNoiseFloorMeter(
    sampleRate: Int,
    windowMs: Int = 200,
    private val percentile: Double = 0.10,
) {
    private val hpf: HighPassFilter? =
        if (sampleRate > HPF_CUTOFF_HZ * 2.5) HighPassFilter(sampleRate = sampleRate, cutoffHz = HPF_CUTOFF_HZ) else null
    private val windowSize = ((windowMs / 1000.0) * sampleRate).roundToInt().coerceAtLeast(1)
    private val hopSize = (windowSize / 2).coerceAtLeast(1)
    private val ring = DoubleArray(windowSize)
    private val windowsDb = ArrayList<Double>()
    private var total = 0L

    init {
        require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
        require(windowMs > 0) { "windowMs must be positive, got $windowMs" }
    }

    fun add(samples: FloatArray) {
        if (samples.isEmpty()) return
        val filtered = if (hpf != null) samples.copyOf().also { hpf.processInPlace(it) } else samples
        for (i in filtered.indices) {
            val s = filtered[i].toDouble()
            ring[(total % windowSize).toInt()] = s * s
            total++
            if (total >= windowSize && (total - windowSize) % hopSize == 0L) {
                var sum = 0.0
                val start = ((total - windowSize) % windowSize).toInt()
                for (k in 0 until windowSize) {
                    sum += ring[(start + k) % windowSize]
                }
                windowsDb.add(toDb(sum / windowSize))
            }
        }
    }

    fun noiseFloorDb(): Double {
        if (total == 0L) return -120.0
        if (total <= windowSize) {
            var sum = 0.0
            for (k in 0 until total.toInt()) sum += ring[k]
            return toDb(sum / total)
        }
        val valid = windowsDb.filter { it > DIGITAL_SILENCE_THRESHOLD_DB }
        val pool = (if (valid.isNotEmpty()) valid else windowsDb).sorted()
        val idx = ((pool.size - 1) * percentile).roundToInt().coerceIn(0, pool.lastIndex)
        return pool[idx]
    }

    private fun toDb(meanSquare: Double): Double = 10.0 * log10(max(meanSquare, MIN_MEAN_SQUARE))

    private companion object {
        const val MIN_MEAN_SQUARE = 1e-12
        const val DIGITAL_SILENCE_THRESHOLD_DB = -105.0
        const val HPF_CUTOFF_HZ = 85.0
    }
}

/** Melacak puncak mutlak sinyal per potongan. */
class PeakTracker {
    private var maxAbs = 0.0

    fun add(samples: FloatArray) {
        for (i in samples.indices) {
            val a = abs(samples[i].toDouble())
            if (a > maxAbs) maxAbs = a
        }
    }

    fun peakDb(): Double =
        if (maxAbs <= 1e-12) Double.NEGATIVE_INFINITY else 20.0 * log10(max(maxAbs, 1e-12))
}
