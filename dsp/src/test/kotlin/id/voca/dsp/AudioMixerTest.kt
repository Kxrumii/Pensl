package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioMixerTest {
    @Test
    fun blendsDryAndWetSignalsProportionally() {
        val dry = floatArrayOf(1.0f, -1.0f, 0.4f, 0.0f)
        val wet = floatArrayOf(0.0f, 1.0f, 0.8f, -0.4f)

        val dryOnly = AudioMixer.blend(dry, wet, 0.0f)
        val half = AudioMixer.blend(dry, wet, 0.5f)
        val wetOnly = AudioMixer.blend(dry, wet, 1.0f)

        assertEquals(dry.size, half.size)
        for (i in dry.indices) {
            assertEquals(dry[i], dryOnly[i], 1e-6f)
            assertEquals((dry[i] + wet[i]) * 0.5f, half[i], 1e-6f)
            assertEquals(wet[i], wetOnly[i], 1e-6f)
        }
    }
}
