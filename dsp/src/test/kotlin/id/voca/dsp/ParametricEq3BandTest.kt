package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin

class ParametricEq3BandTest {
    private val sampleRate = 48_000

    private fun sineWave(freqHz: Double, durationSec: Double = 1.5): FloatArray {
        val n = (sampleRate * durationSec).toInt()
        return FloatArray(n) { i ->
            (0.4 * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
        }
    }

    private fun rmsDb(samples: FloatArray): Double {
        val start = sampleRate / 2
        var sumSq = 0.0
        for (i in start until samples.size) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        return 10.0 * log10(sumSq / (samples.size - start))
    }

    @Test
    fun flatZeroDbBandsAreTransparent() {
        val eq = ParametricEq3Band(
            sampleRate = sampleRate,
            lowBand = EqBandConfig(EqBandType.LOW_SHELF, 150.0, 0.0),
            midBand = EqBandConfig(EqBandType.PEAKING, 400.0, 0.0, 1.2),
            highBand = EqBandConfig(EqBandType.HIGH_SHELF, 6000.0, 0.0),
        )
        val input = sineWave(1000.0)
        val output = eq.process(input)

        for (i in input.indices) {
            assertEquals(input[i], output[i], 1e-6f)
        }
    }

    @Test
    fun podcastWarmPresetBoostsLowEndAndCutsLowMidMud() {
        val preset = StudioPreset.PODCAST_WARM
        val eqLow = ParametricEq3Band(sampleRate, preset.lowBand, preset.midBand, preset.highBand)
        val lowIn = sineWave(80.0)
        val lowGainDb = rmsDb(eqLow.process(lowIn)) - rmsDb(lowIn)
        assertTrue("Expected low-end boost in Podcast Warm, got $lowGainDb dB", lowGainDb > 2.0)

        val eqMid = ParametricEq3Band(sampleRate, preset.lowBand, preset.midBand, preset.highBand)
        val midIn = sineWave(400.0)
        val midGainDb = rmsDb(eqMid.process(midIn)) - rmsDb(midIn)
        assertTrue("Expected 400 Hz mud cut in Podcast Warm, got $midGainDb dB", midGainDb < -1.5)
    }

    @Test
    fun voiceoverCrispPresetBoostsHighPresence() {
        val preset = StudioPreset.VOICEOVER_CRISP
        val eq = ParametricEq3Band(sampleRate, preset.lowBand, preset.midBand, preset.highBand)
        val highIn = sineWave(8000.0)
        val highGainDb = rmsDb(eq.process(highIn)) - rmsDb(highIn)
        assertTrue("Expected high-shelf boost in Voiceover Crisp, got $highGainDb dB", highGainDb > 2.5)
    }
}
