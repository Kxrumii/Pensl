package id.voca.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class PracticeAudioAnalyzerTest {

    private val sampleRate = 48_000

    @Test
    fun pureSilenceProducesZeroSpeakingAndZeroLongPauses() {
        val samples = FloatArray(sampleRate * 3) // 3 seconds digital silence
        val result = PracticeAudioAnalyzer.analyze(samples, sampleRate)

        assertEquals(3_000L, result.durationMs)
        assertEquals(0L, result.activeSpeakingDurationMs)
        assertEquals(1.0f, result.pauseRatio, 1e-4f)
        assertTrue(result.longPauses.isEmpty())
        assertEquals(200, result.waveformPeaks.size)
        assertTrue(result.waveformPeaks.all { it == 0f })
    }

    @Test
    fun continuousSpeechProducesHighSpeakingRatioAndNoLongPauses() {
        val samples = FloatArray(sampleRate * 3) { i ->
            (0.25 * sin(2.0 * PI * 220.0 * i / sampleRate)).toFloat()
        }
        val result = PracticeAudioAnalyzer.analyze(samples, sampleRate)

        assertEquals(3_000L, result.durationMs)
        assertTrue(result.activeSpeakingDurationMs >= 2_900L)
        assertTrue(result.pauseRatio <= 0.05f)
        assertTrue(result.longPauses.isEmpty())
        assertEquals(200, result.waveformPeaks.size)
    }

    @Test
    fun speechWithLongPauseBetweenSegmentsDetectsExactLongPause() {
        val totalSamples = sampleRate * 6
        val samples = FloatArray(totalSamples)
        // 0..1.5s speech
        for (i in 0 until (sampleRate * 1.5).toInt()) {
            samples[i] = (0.25 * sin(2.0 * PI * 240.0 * i / sampleRate)).toFloat()
        }
        // 1.5s..3.7s silence (2.2s pause)
        // 3.7s..6.0s speech
        for (i in (sampleRate * 3.7).toInt() until totalSamples) {
            samples[i] = (0.25 * sin(2.0 * PI * 260.0 * i / sampleRate)).toFloat()
        }

        val result = PracticeAudioAnalyzer.analyze(samples, sampleRate, longPauseThresholdMs = 1_500L)

        assertEquals(1, result.longPauses.size)
        val pause = result.longPauses.first()
        assertTrue("Expected pause timestamp near 1500ms, was ${pause.timestampMs}", pause.timestampMs in 1460L..1540L)
        assertTrue("Expected pause duration >= 1500ms, was ${pause.durationMs}", pause.durationMs in 2100L..2300L)
        assertTrue(result.activeSpeakingDurationMs in 3_600L..4_000L)
    }

    @Test
    fun peaksCsvRoundTripPreservesClampedValues() {
        val original = listOf(0.0f, 0.125f, 0.5f, 0.9999f, 1.0f)
        val csv = PracticeAudioAnalyzer.peaksToCsv(original)
        val parsed = PracticeAudioAnalyzer.csvToPeaks(csv)

        assertEquals(original.size, parsed.size)
        for (i in original.indices) {
            assertEquals(original[i], parsed[i], 1e-3f)
        }
        assertTrue(PracticeAudioAnalyzer.csvToPeaks(null).isEmpty())
    }
}
