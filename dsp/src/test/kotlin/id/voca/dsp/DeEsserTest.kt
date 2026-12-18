package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

class DeEsserTest {
    private val sampleRate = 48_000

    private fun sineWave(freqHz: Double, levelDb: Double, durationSec: Double = 1.0): FloatArray {
        val amp = 10.0.pow(levelDb / 20.0)
        val n = (sampleRate * durationSec).toInt()
        return FloatArray(n) { i ->
            (amp * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
        }
    }

    private fun steadyRmsDb(samples: FloatArray): Double {
        val start = sampleRate / 4
        var sumSq = 0.0
        for (i in start until samples.size) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        return 10.0 * log10(sumSq / (samples.size - start))
    }

    @Test
    fun leavesVowelFrequenciesAt500HzUntouched() {
        val deEsser = DeEsser(sampleRate, DeEsserConfig(thresholdDb = -22.0, maxReductionDb = 6.0))
        val input = sineWave(freqHz = 500.0, levelDb = -8.0)
        val output = deEsser.process(input)

        assertEquals(steadyRmsDb(input), steadyRmsDb(output), 0.2)
    }

    @Test
    fun leavesQuietSibilanceBelowThresholdUntouched() {
        val deEsser = DeEsser(sampleRate, DeEsserConfig(thresholdDb = -20.0, maxReductionDb = 6.0))
        val input = sineWave(freqHz = 6500.0, levelDb = -32.0)
        val output = deEsser.process(input)

        assertEquals(steadyRmsDb(input), steadyRmsDb(output), 0.1)
    }

    @Test
    fun reducesLoudSibilanceBurstAt6500Hz() {
        val deEsser = DeEsser(
            sampleRate,
            DeEsserConfig(centerFreqHz = 6500.0, thresholdDb = -22.0, maxReductionDb = 6.0),
        )
        val input = sineWave(freqHz = 6500.0, levelDb = -6.0)
        val output = deEsser.process(input)

        val reductionDb = steadyRmsDb(input) - steadyRmsDb(output)
        assertTrue("Expected >2 dB de-essing on loud 6.5 kHz burst, got $reductionDb dB", reductionDb > 2.0)
        assertTrue("Reduction $reductionDb dB exceeded maxReductionDb", reductionDb <= 6.2)
    }
}
