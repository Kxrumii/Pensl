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

    @Test
    fun displayLevelsEmptyInputGivesEmpty() {
        assertTrue(waveformDisplayLevels(emptyList()).isEmpty())
    }

    @Test
    fun displayLevelsStayWithinZeroToOne() {
        val out = waveformDisplayLevels(listOf(0f, 0.0001f, 0.01f, 0.5f, 1f))
        assertTrue(out.all { it in 0f..1f })
    }

    @Test
    fun quietRecordingStillSeparatesSpeechFromSilence() {
        // Bentuk seperti rekaman pelan di HP: hening sekitar 0,002, bicara 0,013 sampai 0,065.
        val silence = List(40) { 0.002f }
        val speech = List(40) { 0.013f + (it % 5) * 0.013f }
        val out = waveformDisplayLevels(silence + speech)
        val silenceMax = out.take(40).max()
        val speechMedian = out.drop(40).sorted()[20]
        assertTrue("hening harus rendah: $silenceMax", silenceMax < 0.2f)
        assertTrue("bicara harus jelas lebih tinggi: $speechMedian", speechMedian > 0.45f)
    }

    @Test
    fun nearlySilentRecordingStaysShort() {
        // Take tanpa suara bicara (noise ruangan saja, puncak 0,002 sampai 0,005) tidak boleh tampak seperti bicara.
        val noiseOnly = List(80) { 0.002f + (it % 4) * 0.001f }
        val out = waveformDisplayLevels(noiseOnly)
        assertTrue("noise saja harus pendek: ${out.max()}", out.max() < 0.5f)
    }

    @Test
    fun singleLoudSpikeDoesNotFlattenTheRest() {
        // Satu puncak keras (misalnya batuk) hanya 1 dari 100 batang: persentil ke-98 mengabaikannya.
        val peaks = List(99) { 0.02f } + listOf(0.9f)
        val out = waveformDisplayLevels(peaks)
        assertTrue(out.first() > 0.7f)
    }

    @Test
    fun louderPeakNeverDrawsShorterThanQuieterOne() {
        val out = waveformDisplayLevels(listOf(0.005f, 0.01f, 0.02f, 0.04f))
        assertEquals(out.sorted(), out)
    }
}
