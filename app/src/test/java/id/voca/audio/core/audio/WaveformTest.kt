package id.voca.audio.core.audio

import id.voca.engine.EdgeSpec
import id.voca.engine.GraphSpec
import id.voca.engine.NodeSpec
import id.voca.engine.NodeType
import id.voca.engine.PcmCache
import id.voca.engine.RenderOutcome
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun waveformPeaksFromWavFloat_reads_stereo_float_wav_and_tail_length() {
        val wav = tmp.newFile("out.wav")
        val frames = 96_000
        writeFloatStereoWav(wav, frames) { i ->
            val l = if (i < 48_000) 0.5f else 0.1f
            val r = if (i < 48_000) 0.2f else 0.25f
            l to r
        }

        val (peaks, totalFrames) = waveformPeaksFromWavFloat(wav, bars = 4)

        assertEquals(frames.toLong(), totalFrames)
        assertEquals(4, peaks.size)
        assertEquals(0.5f, peaks[0], 1e-4f)
        assertEquals(0.5f, peaks[1], 1e-4f)
        assertEquals(0.25f, peaks[2], 1e-4f)
        assertEquals(0.25f, peaks[3], 1e-4f)
    }

    @Test
    fun waveformProcessed_skips_audio_longer_than_limit() = runTest {
        val cache = tmp.newFile("long.fxpc")
        PcmCache.write(cache, FloatArray(48_000 * 4))
        val graph = GraphSpec(
            listOf(NodeSpec(0, NodeType.SOURCE), NodeSpec(1, NodeType.REVERB), NodeSpec(2, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1), EdgeSpec(1, 2)),
        )
        var rendered = false

        val result = waveformProcessed(cache, graph, tmp.newFolder("tmp"), maxSourceSeconds = 2L) { _, _, _ ->
            rendered = true
            RenderOutcome.Success(0L)
        }

        assertNull(result)
        assertFalse(rendered)
    }

    @Test
    fun waveformProcessed_cleans_up_temp_file_on_success_and_failure() = runTest {
        val cache = tmp.newFile("short.fxpc")
        PcmCache.write(cache, FloatArray(48_000) { 0.3f })
        val graph = GraphSpec(
            listOf(NodeSpec(0, NodeType.SOURCE), NodeSpec(1, NodeType.REVERB), NodeSpec(2, NodeType.OUTPUT)),
            listOf(EdgeSpec(0, 1), EdgeSpec(1, 2)),
        )
        val tempDir = tmp.newFolder("wtmp")

        val ok = waveformProcessed(cache, graph, tempDir, bars = 4) { _, _, out ->
            writeFloatStereoWav(out, 96_000) { i -> if (i < 48_000) 0.4f to 0.4f else 0.1f to 0.1f }
            RenderOutcome.Success(96_000L)
        }
        assertNotNull(ok)
        assertTrue(ok!!.processed)
        assertEquals(1_000L, ok.sourceDurationMs)
        assertEquals(2_000L, ok.totalDurationMs)
        assertEquals(0.5f, ok.tailStartFraction, 1e-4f)
        assertTrue(tempDir.listFiles().orEmpty().isEmpty())

        val failed = waveformProcessed(cache, graph, tempDir, bars = 4) { _, _, out ->
            out.writeText("partial")
            RenderOutcome.Failed("boom")
        }
        assertNull(failed)
        assertTrue(tempDir.listFiles().orEmpty().isEmpty())
    }

    private fun writeFloatStereoWav(file: File, frames: Int, sampleAt: (Int) -> Pair<Float, Float>) {
        val dataBytes = frames * 8
        val bb = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray(Charsets.US_ASCII))
        bb.putInt(36 + dataBytes)
        bb.put("WAVE".toByteArray(Charsets.US_ASCII))
        bb.put("fmt ".toByteArray(Charsets.US_ASCII))
        bb.putInt(16)
        bb.putShort(3) // IEEE float
        bb.putShort(2) // stereo
        bb.putInt(48_000)
        bb.putInt(48_000 * 8)
        bb.putShort(8)
        bb.putShort(32)
        bb.put("data".toByteArray(Charsets.US_ASCII))
        bb.putInt(dataBytes)
        for (i in 0 until frames) {
            val (l, r) = sampleAt(i)
            bb.putFloat(l)
            bb.putFloat(r)
        }
        file.writeBytes(bb.array())
    }
}
