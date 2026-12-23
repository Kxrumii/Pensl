package id.voca.audio.core.audio

import id.voca.engine.PcmCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WaveformTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun peaks_follow_the_loudness_over_time() {
        val file = tmp.newFile()
        val left = FloatArray(96_000) { if (it < 48_000) 0f else 0.5f }
        PcmCache.write(file, left)

        val peaks = waveformPeaks(file, bars = 4)

        assertEquals(listOf(0f, 0f, 0.5f, 0.5f), peaks)
    }

    @Test
    fun the_louder_channel_wins_and_short_files_have_fewer_bars() {
        val file = tmp.newFile()
        PcmCache.write(file, floatArrayOf(0.1f, -0.2f), floatArrayOf(-0.4f, 0.1f))

        assertEquals(listOf(0.4f, 0.2f), waveformPeaks(file, bars = 120))
    }

    @Test
    fun quiet_parts_stay_visibly_shorter_than_speech() {
        val levels = waveformDisplayLevels(listOf(0.001f, 0.05f, 0.05f, 0.05f))

        assertEquals(0f, levels[0], 0.05f)
        assertTrue(levels[1] > 0.9f)
    }
}
