package id.voca.engine

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PcmCacheTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun header(bytes: ByteArray): ByteBuffer = ByteBuffer.wrap(bytes, 0, 32).order(ByteOrder.LITTLE_ENDIAN)

    @Test
    fun pcm_cache_header_bytes() {
        val f = File(tmp.root, "a.fxpc")
        PcmCache.write(f, floatArrayOf(0.1f, 0.2f, 0.3f), floatArrayOf(0.4f, 0.5f, 0.6f))
        val bytes = f.readBytes()
        assertEquals(32 + 3 * 2 * 4, bytes.size)
        assertEquals("FXPC", String(bytes, 0, 4, Charsets.US_ASCII))
        val b = header(bytes)
        assertEquals(1, b.getInt(4))       // versi
        assertEquals(2, b.getInt(8))       // channels
        assertEquals(48000, b.getInt(12))  // sample rate
        assertEquals(3L, b.getLong(16))    // frames
        assertEquals(0L, b.getLong(24))    // cadangan
    }

    @Test
    fun pcm_cache_roundtrip_stereo_and_mono() {
        val l = FloatArray(10_000) { it * 0.0001f - 0.5f }
        val r = FloatArray(10_000) { -it * 0.0001f }
        val stereo = File(tmp.root, "st.fxpc")
        PcmCache.write(stereo, l, r)
        val sb = ByteBuffer.wrap(stereo.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        sb.position(32)
        val gotL = FloatArray(l.size)
        val gotR = FloatArray(r.size)
        for (i in l.indices) {
            gotL[i] = sb.getFloat()
            gotR[i] = sb.getFloat()
        }
        assertArrayEquals(l, gotL, 0f)
        assertArrayEquals(r, gotR, 0f)

        val mono = File(tmp.root, "mo.fxpc")
        PcmCache.write(mono, l)
        val mb = ByteBuffer.wrap(mono.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, mb.getInt(8))
        assertEquals(10_000L, mb.getLong(16))
        mb.position(32)
        val gotM = FloatArray(l.size) { mb.getFloat() }
        assertArrayEquals(l, gotM, 0f)
    }

    @Test
    fun empty_cache_is_header_only_and_no_temp_file_remains() {
        val f = File(tmp.root, "e.fxpc")
        PcmCache.write(f, FloatArray(0))
        assertEquals(32L, f.length())
        assertEquals(0L, header(f.readBytes()).getLong(16))
        assertFalse(File(tmp.root, "e.fxpc.tmp").exists())
    }

    @Test
    fun mismatched_channel_lengths_are_rejected_without_leaving_files() {
        val f = File(tmp.root, "bad.fxpc")
        assertThrows(IllegalArgumentException::class.java) { PcmCache.write(f, FloatArray(10), FloatArray(9)) }
        assertFalse(f.exists())
        assertFalse(File(tmp.root, "bad.fxpc.tmp").exists())
    }

    @Test
    fun overwrite_replaces_existing_file() {
        val f = File(tmp.root, "o.fxpc")
        PcmCache.write(f, FloatArray(100))
        PcmCache.write(f, FloatArray(7))
        assertTrue(f.exists())
        assertEquals(7L, header(f.readBytes()).getLong(16))
    }
}
