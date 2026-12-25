package id.voca.audio.core.audio.export.tags

import id.voca.audio.core.audio.export.AudioMetadata
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/** Tag ID3v2.3 untuk ditaruh di depan frame MP3. Teksnya UTF-16 supaya terbaca pemutar lama. */
object Id3Tag {

    /** Kosong bila tidak ada satu pun teks. */
    fun bytes(metadata: AudioMetadata): ByteArray {
        val frames = ByteArrayOutputStream()
        listOf("TIT2" to metadata.title, "TPE1" to metadata.artist, "TALB" to metadata.album)
            .filter { it.second.isNotBlank() }
            .forEach { (id, value) ->
                val text = value.toByteArray(Charsets.UTF_16LE)
                frames.write(id.toByteArray(Charsets.US_ASCII))
                // Penanda encoding, BOM, teks, dan penutup dua byte.
                frames.write(ByteBuffer.allocate(4).putInt(text.size + 5).array())
                frames.write(byteArrayOf(0, 0, 1, 0xFF.toByte(), 0xFE.toByte()))
                frames.write(text)
                frames.write(byteArrayOf(0, 0))
            }
        val size = frames.size()
        if (size == 0) return ByteArray(0)
        // Ukuran header ditulis "syncsafe": 7 bit per byte.
        val syncsafe = ByteArray(4) { ((size shr (21 - 7 * it)) and 0x7F).toByte() }
        return "ID3".toByteArray(Charsets.US_ASCII) + byteArrayOf(3, 0, 0) + syncsafe + frames.toByteArray()
    }
}
