package id.voca.engine

import java.io.File
import java.io.IOException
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

class PcmCacheStreamTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun pattern(n: Int, seed: Int): FloatArray = FloatArray(n) { ((it * 31 + seed) % 2001 - 1000) / 1000f }

    /** Berkas cache PCM yang dirakit tangan (header 32 byte + float32 interleaved), sebagai karakterisasi format. */
    private fun handBuilt(l: FloatArray, r: FloatArray?): ByteArray {
        val channels = if (r == null) 1 else 2
        val bb = ByteBuffer.allocate(32 + l.size * channels * 4).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("FXPC".toByteArray(Charsets.US_ASCII)).putInt(1).putInt(channels).putInt(48_000).putLong(l.size.toLong()).putLong(0L)
        for (i in l.indices) {
            bb.putFloat(l[i])
            if (r != null) bb.putFloat(r[i])
        }
        return bb.array()
    }

    private fun header(
        magic: String = "FXPC",
        version: Int = 1,
        channels: Int = 2,
        rate: Int = 48_000,
        frames: Long = 10,
        dataFrames: Int = 10,
    ): ByteArray {
        val bb = ByteBuffer.allocate(32 + dataFrames * channels.coerceAtLeast(1) * 4).order(ByteOrder.LITTLE_ENDIAN)
        bb.put(magic.toByteArray(Charsets.US_ASCII)).putInt(version).putInt(channels).putInt(rate).putLong(frames).putLong(0L)
        return bb.array()
    }

    private fun readAll(file: File, chunk: Int): Pair<FloatArray, FloatArray> {
        PcmCacheReader(file).use { r ->
            val l = FloatArray(r.frames.toInt())
            val rr = FloatArray(r.frames.toInt())
            val bl = FloatArray(chunk)
            val br = FloatArray(chunk)
            var pos = 0
            while (true) {
                val got = r.read(bl, br, chunk)
                if (got < 0) break
                assertTrue(got in 1..chunk)
                System.arraycopy(bl, 0, l, pos, got)
                System.arraycopy(br, 0, rr, pos, got)
                pos += got
            }
            assertEquals(r.frames.toInt(), pos)
            return l to rr
        }
    }

    @Test
    fun reader_reads_what_writer_wrote() {
        val l = pattern(100_000, 3)
        val r = pattern(100_000, 11)
        val f = File(tmp.root, "st.fxpc")
        PcmCacheWriter(f, 2).use { w ->
            var pos = 0
            while (pos < l.size) {
                val n = minOf(7777, l.size - pos)
                w.write(l.copyOfRange(pos, pos + n), r.copyOfRange(pos, pos + n), n)
                pos += n
            }
            w.finish()
        }
        PcmCacheReader(f).use { rd ->
            assertEquals(100_000L, rd.frames)
            assertEquals(2, rd.channels)
        }
        for (chunk in listOf(4096, 1, 777)) {
            val (gl, gr) = readAll(f, chunk)
            assertArrayEquals("L chunk $chunk", l, gl, 0f)
            assertArrayEquals("R chunk $chunk", r, gr, 0f)
        }
        // Mono: kanal kanan = salinan kiri.
        val m = File(tmp.root, "mono.fxpc")
        PcmCacheWriter(m, 1).use { w ->
            w.write(l, null, l.size)
            w.finish()
        }
        PcmCacheReader(m).use { assertEquals(1, it.channels) }
        val (ml, mr) = readAll(m, 4096)
        assertArrayEquals(l, ml, 0f)
        assertArrayEquals(l, mr, 0f)
        // Sumber kosong: 0 frame, langsung -1.
        val e = File(tmp.root, "empty.fxpc")
        PcmCacheWriter(e, 2).use { it.finish() }
        PcmCacheReader(e).use {
            assertEquals(0L, it.frames)
            assertEquals(-1, it.read(FloatArray(16), FloatArray(16), 16))
        }
    }

    @Test
    fun writer_is_atomic() {
        val f = File(tmp.root, "atomic.fxpc")
        val l = pattern(5000, 1)
        // Sebelum finish berkas tujuan lama tidak berubah (atau tidak ada).
        val w = PcmCacheWriter(f, 1)
        w.write(l, null, l.size)
        assertFalse(f.exists())
        w.abort()
        assertEquals(emptyList<String>(), tmp.root.list()!!.toList())
        w.abort()  // idempoten

        f.writeText("isi lama")
        val w2 = PcmCacheWriter(f, 1)
        w2.write(l, null, l.size)
        assertEquals("isi lama", f.readText())
        w2.finish()
        w2.finish()  // kedua kali aman
        w2.close()
        assertArrayEquals(handBuilt(l, null), f.readBytes())
        assertEquals(listOf("atomic.fxpc"), tmp.root.list()!!.toList())

        // close tanpa finish = abort: tujuan tidak tersentuh dan tidak ada sisa.
        val before = f.readBytes()
        PcmCacheWriter(f, 1).use { it.write(pattern(10, 9), null, 10) }
        assertArrayEquals(before, f.readBytes())
        assertEquals(listOf("atomic.fxpc"), tmp.root.list()!!.toList())

        // finish sesudah abort adalah kesalahan pemakaian.
        val w3 = PcmCacheWriter(f, 1)
        w3.abort()
        assertThrows(IllegalStateException::class.java) { w3.finish() }

        // Dua writer ke path yang sama: masing-masing berkas sementara sendiri, hasil akhir = yang selesai terakhir, utuh.
        val a = pattern(3000, 5)
        val b = pattern(4000, 6)
        val wa = PcmCacheWriter(f, 1)
        val wb = PcmCacheWriter(f, 1)
        wa.write(a, null, a.size)
        wb.write(b, null, b.size)
        wb.finish()
        wa.finish()
        assertArrayEquals(handBuilt(a, null), f.readBytes())
        wa.close()
        wb.close()
        assertEquals(listOf("atomic.fxpc"), tmp.root.list()!!.toList())
    }

    @Test
    fun writer_rejects_bad_arguments() {
        val f = File(tmp.root, "bad.fxpc")
        assertThrows(IllegalArgumentException::class.java) { PcmCacheWriter(f, 3) }
        assertThrows(IllegalArgumentException::class.java) { PcmCacheWriter(f, 0) }
        PcmCacheWriter(f, 2).use { w ->
            assertThrows(IllegalArgumentException::class.java) { w.write(FloatArray(10), null, 10) }
            assertThrows(IllegalArgumentException::class.java) { w.write(FloatArray(10), FloatArray(5), 10) }
            assertThrows(IllegalArgumentException::class.java) { w.write(FloatArray(10), FloatArray(10), 11) }
            assertThrows(IllegalArgumentException::class.java) { w.write(FloatArray(10), FloatArray(10), -1) }
        }
        assertEquals(emptyList<String>(), tmp.root.list()!!.toList())
    }

    @Test
    fun reader_rejects_bad_files() {
        fun load(name: String, bytes: ByteArray): File = File(tmp.root, name).also { it.writeBytes(bytes) }
        fun assertRejected(f: File, fragment: String) {
            val e = assertThrows(IOException::class.java) { PcmCacheReader(f).close() }
            assertTrue("pesan '${e.message}' harus memuat '$fragment'", e.message!!.contains(fragment, ignoreCase = true))
        }
        assertRejected(load("magic.fxpc", header(magic = "RIFF")), "magic")
        assertRejected(load("version.fxpc", header(version = 2)), "versi")
        assertRejected(load("ch3.fxpc", header(channels = 3, dataFrames = 10)), "kanal")
        assertRejected(load("ch0.fxpc", header(channels = 0, dataFrames = 0)), "kanal")
        assertRejected(load("rate.fxpc", header(rate = 44_100)), "sample rate")
        assertRejected(load("short.fxpc", header(frames = 100, dataFrames = 10)), "terpotong")
        assertRejected(load("tiny.fxpc", ByteArray(10)), "header")
        assertRejected(load("empty.bin", ByteArray(0)), "header")
        assertThrows(IOException::class.java) { PcmCacheReader(File(tmp.root, "tidak-ada.fxpc")) }
        // Jumlah frame yang tidak masuk akal (overflow) ditolak, bukan dibaca.
        assertRejected(load("huge.fxpc", header(frames = Long.MAX_VALUE, dataFrames = 1)), "terpotong")
    }

    @Test
    fun reader_detects_file_shrinking_while_reading() {
        val f = File(tmp.root, "shrink.fxpc")
        PcmCacheWriter(f, 1).use {
            it.write(pattern(10_000, 2), null, 10_000)
            it.finish()
        }
        PcmCacheReader(f).use { r ->
            java.io.RandomAccessFile(f, "rw").use { raf -> raf.setLength(32L + 4000 * 4) }
            val l = FloatArray(10_000)
            val rr = FloatArray(10_000)
            assertThrows(IOException::class.java) { r.read(l, rr, 10_000) }
        }
    }

    @Test
    fun pcm_cache_write_and_writer_are_bit_identical_to_hand_built_format() {
        val l = pattern(12_345, 4)
        val r = pattern(12_345, 8)
        val viaCache = File(tmp.root, "cache-st.fxpc")
        PcmCache.write(viaCache, l, r)
        assertArrayEquals(handBuilt(l, r), viaCache.readBytes())
        val viaWriter = File(tmp.root, "writer-st.fxpc")
        PcmCacheWriter(viaWriter, 2).use {
            it.write(l, r, l.size)
            it.finish()
        }
        assertArrayEquals(viaCache.readBytes(), viaWriter.readBytes())
        val monoCache = File(tmp.root, "cache-m.fxpc")
        PcmCache.write(monoCache, l)
        assertArrayEquals(handBuilt(l, null), monoCache.readBytes())
        PcmCache.write(File(tmp.root, "zero.fxpc"), FloatArray(0))
        assertEquals(32L, File(tmp.root, "zero.fxpc").length())
        assertThrows(IllegalArgumentException::class.java) { PcmCache.write(File(tmp.root, "x.fxpc"), l, FloatArray(5)) }
        assertFalse(File(tmp.root, "x.fxpc").exists())
    }
}
