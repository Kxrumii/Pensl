package id.voca.audio.core.audio.export

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class WavWriterTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun write(
        samples: FloatArray,
        depth: BitDepth = BitDepth.PCM16,
        dither: Boolean = false,
        metadata: AudioMetadata? = null,
        channels: Int = 2,
    ): File = tmp.newFile().also { out ->
        WavWriter.write(FakeSource(samples, channels), out, depth, dither, metadata)
    }

    private fun File.buffer() = ByteBuffer.wrap(readBytes()).order(ByteOrder.LITTLE_ENDIAN)

    private fun File.data(): ByteArray = readBytes().copyOfRange(44, 44 + buffer().getInt(40))

    private fun File.shorts(): ShortArray {
        val buffer = buffer()
        return ShortArray(buffer.getInt(40) / 2) { buffer.getShort(44 + it * 2) }
    }

    @Test
    fun sixteen_bit_without_dither_keeps_the_data_bytes() {
        val original = tmp.newFile()
        val values = shortArrayOf(0, 1, -1, 12_345, -12_345, 32_767, -32_768, 7)
        val buffer = ByteBuffer.allocate(44 + values.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(id.voca.dsp.WavHeader.buildHeader(44_100, 2, 16, values.size * 2L))
        values.forEach { buffer.putShort(it) }
        original.writeBytes(buffer.array())
        val out = tmp.newFile()

        WavPcmSource(original).use { WavWriter.write(it, out, BitDepth.PCM16, dither = false, metadata = null) }

        assertArrayEquals(original.readBytes(), out.readBytes())
    }

    @Test
    fun twenty_four_bit_writes_three_bytes_per_sample() {
        val out = write(floatArrayOf(0.5f, -1f, 1f, 0f), depth = BitDepth.PCM24)

        assertEquals(24, out.buffer().getShort(34).toInt())
        assertEquals(6, out.buffer().getShort(32).toInt())
        assertArrayEquals(
            byteArrayOf(0, 0, 0x40, 0, 0, 0x80.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x7F, 0, 0, 0),
            out.data(),
        )
    }

    @Test
    fun odd_data_size_is_padded() {
        val out = write(floatArrayOf(0.5f), depth = BitDepth.PCM24, channels = 1, metadata = AudioMetadata("a"))

        assertEquals(3, out.buffer().getInt(40))
        assertEquals("LIST", String(out.readBytes(), 48, 4, Charsets.US_ASCII))
        assertEquals(out.length() - 8, out.buffer().getInt(4).toLong())
    }

    @Test
    fun float_output_has_format_code_3_and_a_44_byte_header() {
        val out = write(floatArrayOf(1.5f, -0.25f, Float.NaN, 0f), depth = BitDepth.FLOAT32, dither = true)
        val buffer = out.buffer()

        assertEquals(3, buffer.getShort(20).toInt())
        assertEquals(32, buffer.getShort(34).toInt())
        assertEquals(44L + 16, out.length())
        assertEquals(36 + 16, buffer.getInt(4))
        assertEquals(1.5f, buffer.getFloat(44), 0f)
        assertEquals(-0.25f, buffer.getFloat(48), 0f)
        assertEquals(0f, buffer.getFloat(52), 0f)
    }

    @Test
    fun metadata_is_stored_in_a_list_info_chunk() {
        val out = write(FloatArray(8), metadata = AudioMetadata("Lagu é", artist = "Ani", album = "Demo"))
        val bytes = out.readBytes()
        val text = String(bytes, Charsets.ISO_8859_1)

        assertEquals(out.length() - 8, out.buffer().getInt(4).toLong())
        assertTrue(text.indexOf("LIST") > 44)
        assertEquals("INFO", text.substring(text.indexOf("LIST") + 8, text.indexOf("LIST") + 12))
        fun value(tag: String): String {
            val at = text.indexOf(tag)
            val size = out.buffer().getInt(at + 4)
            return String(bytes, at + 8, size - 1, Charsets.UTF_8)
        }
        assertEquals("Lagu é", value("INAM"))
        assertEquals("Ani", value("IART"))
        assertEquals("Demo", value("IPRD"))
    }

    @Test
    fun blank_metadata_fields_are_left_out() {
        val text = String(write(FloatArray(4), metadata = AudioMetadata("Judul")).readBytes(), Charsets.ISO_8859_1)

        assertTrue("INAM" in text)
        assertFalse("IART" in text)
        assertFalse("IPRD" in text)
    }

    @Test
    fun samples_are_clamped_and_dithered_within_one_lsb() {
        val input = FloatArray(20_000) { listOf(1.5f, -1.5f, 0.5f, -0.25f)[it % 4] }
        input[0] = Float.NaN

        val out = write(input, dither = true).shorts()

        assertEquals(20_000, out.size)
        assertTrue(abs(out[0].toInt()) <= 1)
        for (i in 4 until out.size step 4) {
            assertEquals(32_767, out[i].toInt())
            assertEquals(-32_768, out[i + 1].toInt())
            assertTrue(abs(out[i + 2] - 16_384) <= 1)
            assertTrue(abs(out[i + 3] + 8_192) <= 1)
        }
        // Dither membuat nilai yang sama tidak selalu dibulatkan ke angka yang sama.
        assertTrue(out.filterIndexed { i, _ -> i % 4 == 2 }.toSet().size > 1)
    }

    @Test
    fun data_over_the_riff_limit_is_refused_and_leaves_no_file() {
        val out = tmp.newFile()

        assertThrows(ExportException::class.java) {
            WavWriter.write(FakeSource(FloatArray(2_000), 2), out, BitDepth.PCM16, false, null, maxDataBytes = 1_000)
        }

        assertFalse(out.exists())
    }

    @Test
    fun cancellation_leaves_no_file_and_progress_ends_at_one() {
        val out = tmp.newFile()
        assertThrows(IllegalStateException::class.java) {
            WavWriter.write(FakeSource(FloatArray(100), 2), out, BitDepth.PCM16, false, null, checkCancelled = { error("batal") })
        }
        assertFalse(out.exists())

        var last = 0f
        WavWriter.write(FakeSource(FloatArray(100_000), 2), tmp.newFile(), BitDepth.PCM16, false, null, onProgress = { last = it })
        assertEquals(1f, last, 0f)
    }

    private class FakeSource(private val samples: FloatArray, override val channels: Int) : PcmSource {
        override val sampleRate = 48_000
        override val totalFrames = (samples.size / channels).toLong()
        private var at = 0

        override fun read(buffer: FloatArray): Int {
            val count = minOf(buffer.size / channels * channels, samples.size - at)
            samples.copyInto(buffer, 0, at, at + count)
            at += count
            return count / channels
        }

        override fun close() = Unit
    }
}
