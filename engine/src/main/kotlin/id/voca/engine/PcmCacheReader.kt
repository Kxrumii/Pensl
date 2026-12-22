package id.voca.engine

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Pembaca cache PCM (format di [PcmCache]) secara berurutan tanpa memuat seluruh berkas. Memvalidasi header seperti
 * `ChunkedFileSource::open` di mesin native: magic, versi 1, 1 atau 2 kanal, 48000 Hz, dan ukuran berkas cukup untuk
 * jumlah frame di header. Tidak aman dipakai dari beberapa thread sekaligus.
 *
 * @throws IOException bila berkas tidak ada, bukan cache PCM yang sah, atau terpotong
 */
class PcmCacheReader(file: File) : AutoCloseable {
    private val raf = RandomAccessFile(file, "r")
    private val ch: FileChannel = raf.channel

    /** Jumlah frame menurut header. */
    val frames: Long

    /** 1 atau 2. */
    val channels: Int

    private var position = 0L
    private var buf = ByteBuffer.allocate(0).order(ByteOrder.LITTLE_ENDIAN)

    init {
        try {
            val length = raf.length()
            if (length < HEADER_BYTES) throw IOException("header cache PCM terpotong (${length} byte)")
            val h = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            while (h.hasRemaining()) if (ch.read(h, h.position().toLong()) < 0) throw IOException("header cache PCM terpotong")
            h.flip()
            val magic = ByteArray(4).also { h.get(it) }
            if (!magic.contentEquals("FXPC".toByteArray(Charsets.US_ASCII))) throw IOException("magic bukan FXPC")
            if (h.getInt(4) != 1) throw IOException("versi cache PCM tidak didukung: ${h.getInt(4)}")
            channels = h.getInt(8)
            if (channels != 1 && channels != 2) throw IOException("jumlah kanal tidak didukung: $channels")
            if (h.getInt(12) != 48_000) throw IOException("sample rate bukan 48000 Hz: ${h.getInt(12)}")
            frames = h.getLong(16)
            // Pembagian (bukan perkalian) supaya jumlah frame yang absurd tidak overflow.
            val available = (length - HEADER_BYTES) / (channels * 4L)
            if (frames < 0 || frames > available) throw IOException("berkas terpotong: header menjanjikan $frames frame, hanya ada $available")
        } catch (e: Throwable) {
            raf.close()
            throw e
        }
    }

    /**
     * Membaca sampai [count] frame ke [left] dan [right] (mono: [right] berisi salinan kiri). Mengembalikan jumlah
     * frame yang terbaca (kurang dari [count] hanya di akhir berkas), atau -1 bila sudah habis.
     */
    fun read(left: FloatArray, right: FloatArray, count: Int): Int {
        require(count >= 0 && count <= left.size && count <= right.size) { "count $count di luar ukuran larik" }
        if (position >= frames) return -1
        val n = minOf(count.toLong(), frames - position).toInt()
        if (n == 0) return 0
        val bytes = n * channels * 4
        if (buf.capacity() < bytes) buf = ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.clear().limit(bytes)
        var filePos = HEADER_BYTES + position * channels * 4L
        while (buf.hasRemaining()) {
            val r = ch.read(buf, filePos)
            if (r < 0) throw IOException("berkas terpotong saat dibaca (frame $position)")
            filePos += r
        }
        buf.flip()
        for (i in 0 until n) {
            val l = buf.getFloat()
            left[i] = l
            right[i] = if (channels == 2) buf.getFloat() else l
        }
        position += n
        return n
    }

    override fun close() = raf.close()

    private companion object {
        const val HEADER_BYTES = 32
    }
}
