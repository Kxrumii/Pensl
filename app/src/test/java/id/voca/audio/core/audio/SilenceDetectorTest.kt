package id.voca.audio.core.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilenceDetectorTest {
    private val rate = 48_000
    private val oneSecondOfZeros = ShortArray(rate)

    @Test
    fun triggersAfterThresholdOfExactSilence() {
        val detector = SilenceDetector(rate, thresholdMs = 3_000L)
        assertFalse(detector.feed(oneSecondOfZeros, rate))
        assertFalse(detector.feed(oneSecondOfZeros, rate))
        assertTrue(detector.feed(oneSecondOfZeros, rate))
    }

    @Test
    fun quietRoomNoiseDoesNotTrigger() {
        val detector = SilenceDetector(rate, thresholdMs = 3_000L)
        val noise = ShortArray(rate) { if (it % 7 == 0) 12 else 0 }
        repeat(10) { assertFalse(detector.feed(noise, noise.size)) }
    }

    @Test
    fun soundResetsTheRunAndClearsTheWarning() {
        val detector = SilenceDetector(rate, thresholdMs = 3_000L)
        repeat(3) { detector.feed(oneSecondOfZeros, rate) }
        assertTrue(detector.isSilent())

        val speech = ShortArray(1_024) { 2_000 }
        assertFalse(detector.feed(speech, speech.size))

        assertFalse(detector.feed(oneSecondOfZeros, rate))
    }

    @Test
    fun onlyCountedSamplesAreInspected() {
        val detector = SilenceDetector(rate, thresholdMs = 1_000L)
        val buffer = ShortArray(rate) { 5_000 }
        // Hanya 100 sampel pertama yang valid; sisanya sampah dari pembacaan sebelumnya.
        buffer.fill(0, 0, 100)
        assertFalse(detector.feed(buffer, 100))
        assertFalse(detector.isSilent())
    }
}
