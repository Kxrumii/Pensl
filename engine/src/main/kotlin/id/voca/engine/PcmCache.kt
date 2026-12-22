package id.voca.engine

import java.io.File

/**
 * Penulis cache PCM yang dibaca `ChunkedFileSource` di mesin native. Format (little-endian): header 32 byte
 * `[magic "FXPC", versi=1, channels (1/2), sampleRate=48000, frames (uint64), cadangan (uint64)=0]` lalu float32
 * interleaved. Ditulis ke berkas sementara lalu dipindah atomik, jadi pembaca tidak pernah melihat berkas setengah jadi.
 * Untuk sumber yang terlalu besar dimuat sekaligus, pakai [PcmCacheWriter] (streaming) dan [PcmCacheReader].
 */
object PcmCache {
    /** [right] == null berarti mono. */
    fun write(file: File, left: FloatArray, right: FloatArray? = null) {
        require(right == null || right.size == left.size) { "Panjang kanal kiri dan kanan harus sama" }
        PcmCacheWriter(file, if (right == null) 1 else 2).use { w ->
            w.write(left, right, left.size)
            w.finish()
        }
    }
}
