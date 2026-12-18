package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class LoudnessNormalizerTest {
    private val sampleRate = 48_000

    private fun sineWave(freqHz: Double, peakDb: Double, durationSec: Double = 2.0): FloatArray {
        val amp = 10.0.pow(peakDb / 20.0)
        val n = (sampleRate * durationSec).toInt()
        return FloatArray(n) { i ->
            (amp * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
        }
    }

    @Test
    fun measures1kHzFullScaleSineConsistentWithItuBs1770() {
        // 0 dBFS 1 kHz sine has RMS = -3.01 dBFS; K-weighting at 1 kHz adds ~+0.68 dB,
        // and BS.1770 formula has -0.691 dB offset -> ~ -3.0 dBFS / LKFS.
        val sine = sineWave(freqHz = 1000.0, peakDb = 0.0)
        val lufs = LoudnessNormalizer.measureIntegratedLufs(sine, sampleRate)
        assertEquals(-3.0, lufs, 0.4)
    }

    @Test
    fun normalizesQuietSignalToTargetMinus16Lufs() {
        val quiet = sineWave(freqHz = 1000.0, peakDb = -28.0)
        val result = LoudnessNormalizer.normalize(quiet, sampleRate, targetLufs = -16.0)
        val measuredOut = LoudnessNormalizer.measureIntegratedLufs(result.samples, sampleRate)

        assertEquals(-16.0, measuredOut, 0.25)
        assertTrue("Expected positive gain applied, got ${result.appliedGainDb}", result.appliedGainDb > 10.0)
    }

    @Test
    fun attenuatesOverlyLoudSignalDownToMinus16Lufs() {
        val loud = sineWave(freqHz = 1000.0, peakDb = -3.0)
        val result = LoudnessNormalizer.normalize(loud, sampleRate, targetLufs = -16.0)
        val measuredOut = LoudnessNormalizer.measureIntegratedLufs(result.samples, sampleRate)

        assertEquals(-16.0, measuredOut, 0.25)
        assertTrue("Expected negative gain applied, got ${result.appliedGainDb}", result.appliedGainDb < -5.0)
    }

    @Test
    fun silenceReturnsNegativeInfinityAndLeavesBufferZero() {
        val silence = FloatArray(sampleRate)
        val lufs = LoudnessNormalizer.measureIntegratedLufs(silence, sampleRate)
        assertTrue(lufs == Double.NEGATIVE_INFINITY)

        val result = LoudnessNormalizer.normalize(silence, sampleRate, targetLufs = -16.0)
        assertEquals(0.0, result.appliedGainDb, 0.0)
        assertTrue(result.samples.all { it == 0.0f })
    }
}
