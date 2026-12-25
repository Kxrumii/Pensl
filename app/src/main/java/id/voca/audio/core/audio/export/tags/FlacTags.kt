package id.voca.audio.core.audio.export.tags

import id.voca.audio.core.audio.export.AudioMetadata
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * Melengkapi FLAC dari encoder: jumlah sampel di STREAMINFO (tanpanya pemutar tidak tahu durasinya) dan blok
 * komentar berisi metadata. Berkas yang susunannya tidak dikenali tidak diubah.
 */
object FlacTags {
    private const val STREAMINFO = 0
    private const val VORBIS_COMMENT = 4
    private const val STREAMINFO_BYTES = 34
    private const val MAX_BLOCK = 0xFFFFFF

    private class Block(val type: Int, val data: ByteArray)

    fun write(file: File, metadata: AudioMetadata?, totalFrames: Long) {
        val blocks = mutableListOf<Block>()
        val audioStart = RandomAccessFile(file, "r").use { input ->
            val magic = ByteArray(4)
            if (input.length() < 4) return
            input.readFully(magic)
            if (String(magic, Charsets.US_ASCII) != "fLaC") return
            var last = false
            while (!last) {
                if (input.length() - input.filePointer < 4) return
                val header = input.readInt()
                last = header < 0
                val length = header and MAX_BLOCK
                if (input.length() - input.filePointer < length) return
                blocks += Block(header ushr 24 and 0x7F, ByteArray(length).also { input.readFully(it) })
            }
            input.filePointer
        }
        val info = blocks.first()
        if (info.type != STREAMINFO || info.data.size != STREAMINFO_BYTES) return

        setTotalFrames(info.data, totalFrames)
        if (metadata != null) {
            val comment = vorbisComment(VENDOR, metadata)
            if (comment.size <= MAX_BLOCK) {
                blocks.removeAll { it.type == VORBIS_COMMENT }
                blocks.add(1, Block(VORBIS_COMMENT, comment))
            }
        }
        val out = ByteArrayOutputStream()
        blocks.forEachIndexed { index, block ->
            val last = if (index == blocks.lastIndex) 0x80 else 0
            out.write(ByteBuffer.allocate(4).putInt(((last or block.type) shl 24) or block.data.size).array())
            out.write(block.data)
        }
        splice(file, 4, audioStart, out.toByteArray())
    }

    /** Total sampel adalah 36 bit terakhir sebelum MD5: separuh bawah byte 13 dan byte 14 sampai 17. */
    private fun setTotalFrames(info: ByteArray, frames: Long) {
        info[13] = ((info[13].toInt() and 0xF0) or (frames ushr 32 and 0x0F).toInt()).toByte()
        ByteBuffer.wrap(info, 14, 4).putInt(frames.toInt())
    }

    private val VENDOR = "libFLAC".toByteArray(Charsets.US_ASCII)
}
