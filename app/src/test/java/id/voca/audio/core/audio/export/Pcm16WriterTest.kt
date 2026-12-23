package id.voca.audio.core.audio.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class Pcm16WriterTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun convert(samples: FloatArray): File {
        val source = tmp.newFile().also { writeFloatWav(it, samples) }
        return tmp.newFile().also { Pcm16Writer.convert(source, it) }
    }

    private fun values(wav: File): ShortArray {
        val buffer = ByteBuffer.wrap(wav.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        return ShortArray((buffer.capacity() - 44) / 2) { buffer.getShort(44 + it * 2) }
    }

    @Test
    fun samples_are_clamped_and_dithered_within_one_lsb() {
        val input = FloatArray(20_000) { listOf(1.5f, -1.5f, 0.5f, -0.25f)[it % 4] }
        input[0] = Float.NaN

        val out = values(convert(input))

        assertEquals(20_000, out.size)
        assertTrue(abs(out[0].toInt()) <= 1)
        for (i in 4 until out.size step 4) {
            assertEquals(32_767, out[i].toInt())
            assertEquals(-32_768, out[i + 1].toInt())
            assertTrue(abs(out[i + 2] - 16_383.5) <= 1.5)
            assertTrue(abs(out[i + 3] + 8_191.75) <= 1.5)
        }
        // Dither membuat nilai yang sama tidak selalu dibulatkan ke angka yang sama.
        assertTrue(out.filterIndexed { i, _ -> i % 4 == 2 }.toSet().size > 1)
    }

    @Test
    fun silence_stays_within_one_lsb() {
        val out = values(convert(FloatArray(9_600)))

        assertTrue(out.all { abs(it.toInt()) <= 1 })
        assertTrue(out.any { it.toInt() != 0 })
    }

    @Test
    fun header_sizes_match_data() {
        val wav = convert(FloatArray(2_000))
        val header = ByteBuffer.wrap(wav.readBytes()).order(ByteOrder.LITTLE_ENDIAN)

        assertEquals(44 + 4_000L, wav.length())
        assertEquals(36 + 4_000, header.getInt(4))
        assertEquals(1, header.getShort(20).toInt())
        assertEquals(2, header.getShort(22).toInt())
        assertEquals(48_000, header.getInt(24))
        assertEquals(16, header.getShort(34).toInt())
        assertEquals(4_000, header.getInt(40))
    }
}
