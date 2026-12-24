package id.voca.audio.core.audio.export

import id.voca.audio.core.audio.importer.DecodeStream
import id.voca.audio.core.audio.importer.RateConverter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PcmSourceTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun float_wav_is_read_back_unchanged() {
        val samples = floatArrayOf(0.25f, -0.5f, 1.5f, 0f, -1f, 0.125f)
        val file = tmp.newFile().also { writeFloatWav(it, samples) }

        WavPcmSource(file).use { source ->
            assertEquals(48_000, source.sampleRate)
            assertEquals(2, source.channels)
            assertEquals(3L, source.totalFrames)
            assertArrayEquals(samples, source.readAll(), 0f)
            assertEquals(0, source.read(FloatArray(4)))
        }
    }

    @Test
    fun decoder_source_keeps_the_order_across_chunk_borders() {
        val stream = FakeStream(channels = 2, chunks = listOf(floatArrayOf(1f, 2f), floatArrayOf(), floatArrayOf(3f, 4f, 5f, 6f)))

        DecoderPcmSource(stream).use { source ->
            assertArrayEquals(floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f), source.readAll(bufferSize = 4), 0f)
        }
        assertTrue(stream.closed)
    }

    @Test
    fun decoder_source_folds_more_than_two_channels_to_stereo() {
        // 5.1: hanya FL yang berisi, jadi hasilnya hanya terdengar di kiri.
        val stream = FakeStream(channels = 6, chunks = listOf(floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f)))

        DecoderPcmSource(stream).use { source ->
            assertEquals(2, source.channels)
            val out = source.readAll()
            assertEquals(2, out.size)
            assertTrue(out[0] > 0f)
            assertEquals(0f, out[1], 0f)
        }
    }

    @Test
    fun downmixed_averages_the_two_channels() {
        val stream = FakeStream(channels = 2, chunks = listOf(floatArrayOf(1f, 0f, -0.5f, -0.25f)))

        DecoderPcmSource(stream).downmixed().use { source ->
            assertEquals(1, source.channels)
            assertEquals(48_000, source.sampleRate)
            assertArrayEquals(floatArrayOf(0.5f, -0.375f), source.readAll(), 0f)
        }
        assertTrue(stream.closed)
    }

    @Test
    fun mono_and_same_rate_are_not_wrapped() {
        val source = DecoderPcmSource(FakeStream(channels = 1, chunks = emptyList()))

        assertSame(source, source.downmixed())
        assertSame(source, source.resampled(48_000) { _, _, _ -> error("tidak perlu resampler") })
    }

    @Test
    fun upmixed_to_stereo_duplicates_mono_samples() {
        val stream = FakeStream(channels = 1, chunks = listOf(floatArrayOf(0.5f, -0.25f)))
        DecoderPcmSource(stream).upmixedToStereo().use { source ->
            assertEquals(2, source.channels)
            assertEquals(48_000, source.sampleRate)
            assertArrayEquals(floatArrayOf(0.5f, 0.5f, -0.25f, -0.25f), source.readAll(), 0f)
        }
        assertTrue(stream.closed)
        val stereo = DecoderPcmSource(FakeStream(channels = 2, chunks = emptyList()))
        assertSame(stereo, stereo.upmixedToStereo())
    }

    @Test
    fun resampled_feeds_the_converter_and_finishes_once() {
        val stream = FakeStream(channels = 1, chunks = listOf(floatArrayOf(1f, 2f), floatArrayOf(3f)), durationMs = 1_000)
        val converter = DoublingConverter()

        val source = DecoderPcmSource(stream).resampled(96_000) { inRate, outRate, channels ->
            assertEquals(listOf(48_000, 96_000, 1), listOf(inRate, outRate, channels))
            converter
        }
        source.use {
            assertEquals(96_000, it.sampleRate)
            assertEquals(96_000L, it.totalFrames)
            assertArrayEquals(floatArrayOf(1f, 1f, 2f, 2f, 3f, 3f, 9f), it.readAll(bufferSize = 2), 0f)
            assertEquals(0, it.read(FloatArray(2)))
        }
        assertEquals(1, converter.finishCalls)
        assertTrue(converter.closed)
        assertTrue(stream.closed)
    }

    private fun PcmSource.readAll(bufferSize: Int = 1_024): FloatArray {
        val buffer = FloatArray(bufferSize)
        val out = ArrayList<Float>()
        while (true) {
            val frames = read(buffer)
            if (frames == 0) break
            for (i in 0 until frames * channels) out.add(buffer[i])
        }
        return out.toFloatArray()
    }

    private class FakeStream(
        override val channels: Int,
        chunks: List<FloatArray>,
        override val durationMs: Long = 0,
    ) : DecodeStream {
        override val sampleRate = 48_000
        private val queue = ArrayDeque(chunks)
        var closed = false

        override fun read(): FloatArray? = queue.removeFirstOrNull()

        override fun close() {
            closed = true
        }
    }

    /** Menggandakan tiap sampel dan menambah satu sampel penanda di akhir. */
    private class DoublingConverter : RateConverter {
        var finishCalls = 0
        var closed = false

        override fun process(interleaved: FloatArray, frames: Int) = FloatArray(frames * 2) { interleaved[it / 2] }

        override fun finish(): FloatArray {
            finishCalls++
            return floatArrayOf(9f)
        }

        override fun close() {
            closed = true
        }
    }
}
