package id.voca.audio.core.audio.export.tags

import id.voca.audio.core.audio.export.AudioMetadata
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Isi komentar Vorbis, dipakai FLAC dan Opus. */
internal fun vorbisComment(vendor: ByteArray, metadata: AudioMetadata): ByteArray {
    val comments = listOf("TITLE" to metadata.title, "ARTIST" to metadata.artist, "ALBUM" to metadata.album)
        .filter { it.second.isNotBlank() }
        .map { (key, value) -> "$key=$value".toByteArray(Charsets.UTF_8) }
    val out = ByteArrayOutputStream()
    out.write(littleEndian(vendor.size))
    out.write(vendor)
    out.write(littleEndian(comments.size))
    comments.forEach {
        out.write(littleEndian(it.size))
        out.write(it)
    }
    return out.toByteArray()
}

private fun littleEndian(value: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
