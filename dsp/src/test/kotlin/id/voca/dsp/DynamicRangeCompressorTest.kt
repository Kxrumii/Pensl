package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

class DynamicRangeCompressorTest {
    private val sampleRate = 48_000

    private fun sineAtDb(levelDb: Double, durationSec: Double = 1.0): FloatArray {
        val amp = 10.0.pow(levelDb / 20.0)
        val n = (sampleRate * durationSec).toInt()
        return FloatArray(n) { i ->
            (amp * sin(2.0 * PI * 1000.0 * i / sampleRate)).toFloat()
        }
    }

    private fun steadyPeakDb(samples: FloatArray): Double {
        var maxAbs = 0.0
        for (i in (sampleRate / 2) until samples.size) {
            val a = abs(samples[i].toDouble())
            if (a > maxAbs) maxAbs = a
        }
        return 20.0 * log10(maxAbs)
    }

    @Test
    fun passesSignalBelowThresholdWithUnityGain() {
        val config = CompressorConfig(
            thresholdDb = -18.0,
            ratio = 4.0,
            kneeDb = 4.0,
            attackMs = 5.0,
            releaseMs = 50.0,
        )
        val compressor = DynamicRangeCompressor(sampleRate, config)
        val input = sineAtDb(-30.0)
        val output = compressor.process(input)

        assertEquals(steadyPeakDb(input), steadyPeakDb(output), 0.1)
    }

    @Test
    fun compressesSignalAboveThresholdAccordingToRatio() {
        val config = CompressorConfig(
            thresholdDb = -20.0,
            ratio = 4.0,
            kneeDb = 0.0,
            attackMs = 1.0,
            releaseMs = 200.0,
        )
        val compressor = DynamicRangeCompressor(sampleRate, config)
        val input = sineAtDb(-4.0) // +16 dB above threshold -> expected ~ +4 dB above threshold = -16 dBFS
        val output = compressor.process(input)

        val outPeakDb = steadyPeakDb(output)
        assertEquals(-16.0, outPeakDb, 0.5)
    }

    @Test
    fun softKneeReducesDynamicRangeGapBetweenQuietAndLoudPassages() {
        val config = StudioPreset.VOICEOVER_CRISP.compressorConfig
        val compressor = DynamicRangeCompressor(sampleRate, config)

        val quietOut = steadyPeakDb(compressor.process(sineAtDb(-32.0)))
        compressor.reset()
        val loudOut = steadyPeakDb(compressor.process(sineAtDb(-6.0)))

        val inputDiff = (-6.0) - (-32.0) // 26 dB
        val outputDiff = loudOut - quietOut
        assertTrue(
            "Expected compressor to shrink 26 dB gap, got $outputDiff dB",
            outputDiff < inputDiff - 8.0,
        )
    }
}
