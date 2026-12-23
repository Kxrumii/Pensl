package id.voca.audio.core.audio.export.tags

import id.voca.audio.core.audio.export.AudioMetadata
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Mengganti paket `OpusTags` di halaman kedua berkas Ogg Opus. Hanya bila paket itu sendirian di halamannya,
 * sehingga halaman audio dan nomor urutnya tidak berubah. Selain itu berkas dibiarkan.
 */
object OpusTags {
    private const val HEADER_BYTES = 27
    private const val CRC_AT = 22
    private const val MAX_SEGMENTS = 255

    private class Page(val start: Long, val header: ByteArray, val lacing: ByteArray, val body: ByteArray) {
        val end = start + HEADER_BYTES + lacing.size + body.size
    }

    fun write(file: File, metadata: AudioMetadata) {
        val page = RandomAccessFile(file, "r").use { input ->
            val head = readPage(input, 0) ?: return
            if (!head.body.startsWith("OpusHead")) return
            readPage(input, head.end) ?: return
        }
        val continued = page.header[5].toInt() and 1 != 0
        val alone = page.lacing.isNotEmpty() &&
            page.lacing.last() != 255.toByte() &&
            page.lacing.dropLast(1).all { it == 255.toByte() }
        if (continued || !alone || !page.body.startsWith("OpusTags") || page.body.size < 12) return
        val vendorLength = ByteBuffer.wrap(page.body, 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
        if (vendorLength < 0 || vendorLength > page.body.size - 12) return
        val vendor = page.body.copyOfRange(12, 12 + vendorLength)

        val packet = "OpusTags".toByteArray(Charsets.US_ASCII) + vorbisComment(vendor, metadata)
        val segments = packet.size / 255 + 1
        if (segments > MAX_SEGMENTS) return
        val lacing = ByteArray(segments) { 255.toByte() }
        lacing[segments - 1] = (packet.size % 255).toByte()
        val header = page.header.copyOf()
        header[HEADER_BYTES - 1] = segments.toByte()
        header.fill(0, CRC_AT, CRC_AT + 4)
        val rebuilt = header + lacing + packet
        ByteBuffer.wrap(rebuilt, CRC_AT, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc(rebuilt))
        splice(file, page.start, page.end, rebuilt)
    }

    private fun readPage(input: RandomAccessFile, start: Long): Page? {
        if (input.length() - start < HEADER_BYTES) return null
        input.seek(start)
        val header = ByteArray(HEADER_BYTES).also { input.readFully(it) }
        if (!header.startsWith("OggS")) return null
        val segments = header[HEADER_BYTES - 1].toInt() and 0xFF
        if (input.length() - input.filePointer < segments) return null
        val lacing = ByteArray(segments).also { input.readFully(it) }
        val size = lacing.sumOf { it.toInt() and 0xFF }
        if (input.length() - input.filePointer < size) return null
        return Page(start, header, lacing, ByteArray(size).also { input.readFully(it) })
    }

    private fun ByteArray.startsWith(text: String) =
        size >= text.length && text.indices.all { this[it] == text[it].code.toByte() }

    private val table = IntArray(256) { index ->
        var value = index shl 24
        repeat(8) { value = if (value < 0) (value shl 1) xor 0x04C11DB7 else value shl 1 }
        value
    }

    /** CRC-32 Ogg: polinomial 0x04C11DB7 tanpa pembalikan, mulai dari 0. */
    private fun crc(data: ByteArray): Int {
        var crc = 0
        for (byte in data) crc = (crc shl 8) xor table[(crc ushr 24) xor (byte.toInt() and 0xFF)]
        return crc
    }
}
