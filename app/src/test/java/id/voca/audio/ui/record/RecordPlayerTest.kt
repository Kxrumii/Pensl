package id.voca.audio.ui.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordPlayerTest {
    @Test
    fun downsampleKeepsShortInputUntouched() {
        val peaks = listOf(0.1f, 0.5f, 0.3f)
        assertEquals(peaks, downsamplePeaks(peaks, 120))
    }

    @Test
    fun downsampleReturnsEmptyForEmptyOrInvalid() {
        assertTrue(downsamplePeaks(emptyList(), 10).isEmpty())
        assertTrue(downsamplePeaks(listOf(0.5f), 0).isEmpty())
    }

    @Test
    fun downsampleCapsBarCountAndKeepsLoudestPeakPerGroup() {
        val peaks = List(1000) { if (it == 503) 0.9f else 0.1f }
        val out = downsamplePeaks(peaks, 100)
        assertEquals(100, out.size)
        // Puncak 0,9 ada di kelompok ke-50 (indeks 500 sampai 509) dan tidak boleh hilang.
        assertEquals(0.9f, out[50], 0f)
        assertEquals(1, out.count { it == 0.9f })
    }

    @Test
    fun clockFormatsMinutesAndSeconds() {
        assertEquals("00:00", formatClock(-5L))
        assertEquals("01:05", formatClock(65_900L))
        assertEquals("100:00", formatClock(6_000_000L))
    }
}
