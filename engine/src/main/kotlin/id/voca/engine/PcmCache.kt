package id.voca.engine

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Penulis cache PCM yang dibaca `ChunkedFileSource` di mesin native. Format (little-endian): header 32 byte
 * `[magic "FXPC", versi=1, channels (1/2), sampleRate=48000, frames (uint64), cadangan (uint64)=0]` lalu float32
 * interleaved. Ditulis ke "<file>.tmp" lalu di-rename, jadi pembaca tidak pernah melihat berkas setengah jadi.
 */
object PcmCache {
    private const val HEADER_BYTES = 32
    private const val VERSION = 1
    private const val SAMPLE_RATE = 48_000
    private const val CHUNK_FRAMES = 4096

    /** [right] == null berarti mono. */
    fun write(file: File, left: FloatArray, right: FloatArray? = null) {
        require(right == null || right.size == left.size) { "Panjang kanal kiri dan kanan harus sama" }
        val tmp = File(file.path + ".tmp")
        try {
            BufferedOutputStream(FileOutputStream(tmp), 1 shl 16).use { out ->
                val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
                header.put('F'.code.toByte()).put('X'.code.toByte()).put('P'.code.toByte()).put('C'.code.toByte())
                header.putInt(VERSION)
                header.putInt(if (right == null) 1 else 2)
                header.putInt(SAMPLE_RATE)
                header.putLong(left.size.toLong())
                header.putLong(0L)
                out.write(header.array())

                val channels = if (right == null) 1 else 2
                val buf = ByteBuffer.allocate(CHUNK_FRAMES * channels * 4).order(ByteOrder.LITTLE_ENDIAN)
                var pos = 0
                while (pos < left.size) {
                    val n = minOf(CHUNK_FRAMES, left.size - pos)
                    buf.clear()
                    for (i in 0 until n) {
                        buf.putFloat(left[pos + i])
                        if (right != null) buf.putFloat(right[pos + i])
                    }
                    out.write(buf.array(), 0, n * channels * 4)
                    pos += n
                }
            }
            if (!tmp.renameTo(file)) {
                // renameTo bisa gagal bila tujuan sudah ada di sebagian sistem berkas; ganti secara eksplisit.
                if (file.exists() && !file.delete()) throw java.io.IOException("Tidak bisa mengganti ${file.path}")
                if (!tmp.renameTo(file)) throw java.io.IOException("Tidak bisa menyimpan ${file.path}")
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }
}
