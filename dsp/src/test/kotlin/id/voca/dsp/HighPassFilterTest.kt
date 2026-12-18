package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class HighPassFilterTest {
    private val sampleRate = 48_000

    private fun sineWave(freqHz: Double, durationSec: Double, amplitude: Float = 0.5f): FloatArray {
        val n = (sampleRate * durationSec).toInt()
        return FloatArray(n) { i ->
            (amplitude * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
        }
    }

    private fun steadyStateRmsDb(samples: FloatArray, skipSamples: Int = sampleRate / 2): Double {
        var sumSq = 0.0
        val count = samples.size - skipSamples
        for (i in skipSamples until samples.size) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        return 10.0 * log10(sumSq / count)
    }

    @Test
    fun attenuatesSubBassRumbleStronglyAt30Hz() {
        val input = sineWave(freqHz = 30.0, durationSec = 2.0)
        val filter = HighPassFilter(sampleRate = sampleRate, cutoffHz = 85.0)
        val output = filter.process(input)

        val gainDb = steadyStateRmsDb(output) - steadyStateRmsDb(input)
        assertTrue("Expected >18 dB attenuation at 30 Hz, got $gainDb dB", gainDb < -18.0)
    }

    @Test
    fun hasMinus3DbPointAtCutoffFrequency() {
        val cutoff = 85.0
        val input = sineWave(freqHz = cutoff, durationSec = 2.0)
        val filter = HighPassFilter(sampleRate = sampleRate, cutoffHz = cutoff)
        val output = filter.process(input)

        val gainDb = steadyStateRmsDb(output) - steadyStateRmsDb(input)
        assertEquals(-3.01, gainDb, 0.35)
    }

    @Test
    fun passesSpeechBandAt1kHzWithoutAttenuation() {
        val input = sineWave(freqHz = 1000.0, durationSec = 1.5)
        val filter = HighPassFilter(sampleRate = sampleRate, cutoffHz = 90.0)
        val output = filter.process(input)

        val gainDb = steadyStateRmsDb(output, skipSamples = sampleRate / 4) -
            steadyStateRmsDb(input, skipSamples = sampleRate / 4)
        assertEquals(0.0, gainDb, 0.1)
    }

    @Test
    fun producesFiniteOutputOnEmptyAndImpulseInputs() {
        val filter = HighPassFilter(sampleRate = sampleRate, cutoffHz = 85.0)
        assertEquals(0, filter.process(FloatArray(0)).size)

        val impulse = FloatArray(1024).apply { this[0] = 1.0f }
        val out = filter.process(impulse)
        assertEquals(1024, out.size)
        assertTrue(out.all { it.isFinite() })
        assertTrue(sqrt(out.sumOf { (it * it).toDouble() }) > 0.0)
    }
}
