package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

class SoftExpanderTest {
    private val sampleRate = 48_000

    private fun sineAtDb(levelDb: Double, durationSec: Double = 1.0): FloatArray {
        val amp = 10.0.pow(levelDb / 20.0)
        val n = (sampleRate * durationSec).toInt()
        return FloatArray(n) { i ->
            (amp * sin(2.0 * PI * 500.0 * i / sampleRate)).toFloat()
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
    fun passesSpeechAboveThresholdWithUnityGain() {
        val config = ExpanderConfig(thresholdDb = -42.0, ratio = 2.5, maxRangeDb = 14.0)
        val expander = SoftExpander(sampleRate, config)
        val input = sineAtDb(-18.0)
        val output = expander.process(input)

        assertEquals(steadyPeakDb(input), steadyPeakDb(output), 0.1)
    }

    @Test
    fun attenuatesQuietPauseNoiseWithoutExceedingMaxRange() {
        val config = ExpanderConfig(
            thresholdDb = -40.0,
            ratio = 3.0,
            maxRangeDb = 12.0,
            kneeDb = 4.0,
            attackMs = 3.0,
            releaseMs = 80.0,
        )
        val expander = SoftExpander(sampleRate, config)

        // -64 dBFS noise is 24 dB below -40 dBFS threshold -> clamped at maxRangeDb = 12 dB
        val input = sineAtDb(-64.0, durationSec = 1.5)
        val output = expander.process(input)
        val reductionDb = steadyPeakDb(input) - steadyPeakDb(output)

        assertTrue("Expected noticeable attenuation, got $reductionDb dB", reductionDb > 8.0)
        assertTrue("Reduction $reductionDb dB exceeded maxRangeDb=12.0", reductionDb <= 12.2)
    }

    @Test
    fun opensQuicklyOnVocalOnsetAfterPause() {
        val config = ExpanderConfig(
            thresholdDb = -40.0,
            ratio = 2.5,
            maxRangeDb = 14.0,
            attackMs = 3.0,
            releaseMs = 100.0,
        )
        val expander = SoftExpander(sampleRate, config)

        val quietSamples = (sampleRate * 0.5).toInt()
        val loudSamples = (sampleRate * 0.5).toInt()
        val quietAmp = 10.0.pow(-60.0 / 20.0)
        val loudAmp = 10.0.pow(-16.0 / 20.0)

        val input = FloatArray(quietSamples + loudSamples) { i ->
            val amp = if (i < quietSamples) quietAmp else loudAmp
            (amp * sin(2.0 * PI * 400.0 * i / sampleRate)).toFloat()
        }

        val output = expander.process(input)
        // 30 ms after vocal onset, gate should be virtually wide open
        val checkStart = quietSamples + (sampleRate * 0.03).toInt()
        var maxAbs = 0.0
        for (i in checkStart until output.size) {
            val a = abs(output[i].toDouble())
            if (a > maxAbs) maxAbs = a
        }
        assertEquals(-16.0, 20.0 * log10(maxAbs), 0.3)
    }
}
