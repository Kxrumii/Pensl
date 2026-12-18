package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class StudioDspChainTest {
    private val sampleRate = 48_000

    private fun synthesizeVoicePlusRumble(durationSec: Double = 2.0): FloatArray {
        val n = (sampleRate * durationSec).toInt()
        return FloatArray(n) { i ->
            val t = i.toDouble() / sampleRate
            // 180 Hz fundamental + 360 Hz + 2.2 kHz speech harmonics + 35 Hz AC/handling rumble
            val voice = 0.05 * sin(2.0 * PI * 180.0 * t) +
                0.03 * sin(2.0 * PI * 360.0 * t) +
                0.015 * sin(2.0 * PI * 2200.0 * t)
            val rumble = 0.04 * sin(2.0 * PI * 35.0 * t)
            (voice + rumble).toFloat()
        }
    }

    @Test
    fun allPresetsProduceValidLengthNormalizedAndPeakLimitedAudio() {
        val input = synthesizeVoicePlusRumble()
        val ceilingLinear = 10.0.pow(-1.0 / 20.0)

        for (preset in StudioPreset.entries) {
            val result = StudioDspChain.process(input, sampleRate, preset)

            assertEquals(input.size, result.samples.size)
            assertTrue("Non-finite sample in ${preset.name}", result.samples.all { it.isFinite() })
            assertEquals(-16.0, result.outputLufs, 1.5)
            assertTrue(
                "Peak ${result.peakAfterLimitDb} dBFS exceeded -1.0 dBFS for ${preset.name}",
                result.peakAfterLimitDb <= -0.99,
            )
            assertTrue(result.samples.maxOf { kotlin.math.abs(it) } <= ceilingLinear + 1e-5)
        }
    }

    @Test
    fun customDspConfigHonorsTargetLufsAndStageToggles() {
        val input = synthesizeVoicePlusRumble()
        val custom = StudioPreset.NATURAL_CLEAN.toDspConfig().copy(
            hpfEnabled = true,
            hpfCutoffHz = 95.0,
            expander = ExpanderConfig(enabled = true, thresholdDb = -42.0),
            deEsser = DeEsserConfig(enabled = true, thresholdDb = -20.0),
            targetLufs = -14.0,
        )

        val result = StudioDspChain.process(input, sampleRate, custom)
        assertEquals(input.size, result.samples.size)
        assertTrue(result.samples.all { it.isFinite() })
        assertEquals(-14.0, result.outputLufs, 1.5)
        assertTrue(result.peakAfterLimitDb <= -0.99)
    }

    @Test
    fun quietUnprocessedVoiceReachesTargetLufsViaAutoPreGain() {
        val n = sampleRate * 3
        val amp = 10.0.pow(-43.0 / 20.0)
        val quietInput = FloatArray(n) { i ->
            val t = i.toDouble() / sampleRate
            (amp * (0.65 * sin(2.0 * PI * 220.0 * t) + 0.35 * sin(2.0 * PI * 1400.0 * t))).toFloat()
        }
        val config = StudioPreset.NATURAL_CLEAN.toDspConfig().copy(
            autoPreGainEnabled = true,
            autoExpanderThreshold = true,
        )

        val result = StudioDspChain.process(quietInput, sampleRate, config)
        assertEquals(quietInput.size, result.samples.size)
        assertTrue(result.samples.all { it.isFinite() })
        assertTrue("Expected preGainDb > 15.0, got ${result.preGainDb}", result.preGainDb > 15.0)
        assertEquals(-16.0, result.outputLufs, 1.5)
        assertTrue("Peak ${result.peakAfterLimitDb} exceeded -0.99", result.peakAfterLimitDb <= -0.99)
    }
}
