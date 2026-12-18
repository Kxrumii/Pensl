package id.voca.dsp

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt

data class RoomCalibration(
    val noiseFloorDb: Double,
    val roomLabel: String,
    val recommendedAttenuationLimitDb: Float,
    val recommendedWetMix: Float,
    val recommendedExpanderThresholdDb: Double,
)

/**
 * Estimates ambient noise floor in dBFS after 85 Hz high-pass filtering and startup-silence
 * rejection, and derives balanced anti-robot denoiser & expander recommendations.
 */
object NoiseFloorAnalyzer {
    private const val MIN_MEAN_SQUARE = 1e-12
    private const val DIGITAL_SILENCE_THRESHOLD_DB = -105.0
    private const val HPF_CUTOFF_HZ = 85.0

    fun measureNoiseFloorDb(
        samples: FloatArray,
        sampleRate: Int,
        windowMs: Int = 200,
    ): Double = measurePercentileDb(samples, sampleRate, windowMs, percentile = 0.10)

    fun measureRoomToneDb(
        samples: FloatArray,
        sampleRate: Int,
        windowMs: Int = 200,
    ): Double = measurePercentileDb(samples, sampleRate, windowMs, percentile = 0.50)

    fun analyzeRoom(samples: FloatArray, sampleRate: Int): RoomCalibration {
        val floorDb = measureRoomToneDb(samples, sampleRate)
        return when {
            floorDb <= -60.0 -> RoomCalibration(
                noiseFloorDb = floorDb,
                roomLabel = "Ruangan Hening",
                recommendedAttenuationLimitDb = 18f,
                recommendedWetMix = 0.90f,
                recommendedExpanderThresholdDb = -50.0,
            )
            floorDb <= -48.0 -> RoomCalibration(
                noiseFloorDb = floorDb,
                roomLabel = "Noise Ringan–Sedang",
                recommendedAttenuationLimitDb = 25f,
                recommendedWetMix = 0.95f,
                recommendedExpanderThresholdDb = -46.0,
            )
            else -> RoomCalibration(
                noiseFloorDb = floorDb,
                roomLabel = "Noise Keras",
                recommendedAttenuationLimitDb = 30f,
                recommendedWetMix = 1.00f,
                recommendedExpanderThresholdDb = -44.0,
            )
        }
    }

    fun computePostAiExpanderThresholdDb(postAiNoiseFloorDb: Double): Double {
        if (!postAiNoiseFloorDb.isFinite() || postAiNoiseFloorDb <= -100.0) {
            return -52.0
        }
        return (postAiNoiseFloorDb + 6.0).coerceIn(-56.0, -42.0)
    }

    private fun measurePercentileDb(
        samples: FloatArray,
        sampleRate: Int,
        windowMs: Int,
        percentile: Double,
    ): Double {
        require(sampleRate > 0) { "sampleRate must be positive, got $sampleRate" }
        require(windowMs > 0) { "windowMs must be positive, got $windowMs" }
        if (samples.isEmpty()) return -120.0

        val filtered = if (sampleRate > HPF_CUTOFF_HZ * 2.5) {
            HighPassFilter(sampleRate = sampleRate, cutoffHz = HPF_CUTOFF_HZ).process(samples)
        } else {
            samples
        }

        val windowSize = ((windowMs / 1000.0) * sampleRate).roundToInt().coerceAtLeast(1)
        if (filtered.size <= windowSize) {
            return rmsDb(filtered, 0, filtered.size)
        }

        val hopSize = (windowSize / 2).coerceAtLeast(1)
        val allWindows = ArrayList<Double>((filtered.size - windowSize) / hopSize + 1)
        var start = 0
        while (start + windowSize <= filtered.size) {
            allWindows.add(rmsDb(filtered, start, start + windowSize))
            start += hopSize
        }

        val validWindows = allWindows.filter { it > DIGITAL_SILENCE_THRESHOLD_DB }
        val pool = (if (validWindows.isNotEmpty()) validWindows else allWindows).sorted()
        val idx = ((pool.size - 1) * percentile).roundToInt().coerceIn(0, pool.lastIndex)
        return pool[idx]
    }

    private fun rmsDb(samples: FloatArray, start: Int, end: Int): Double {
        var sumSq = 0.0
        for (i in start until end) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        val meanSquare = max(sumSq / (end - start), MIN_MEAN_SQUARE)
        return 10.0 * log10(meanSquare)
    }
}
