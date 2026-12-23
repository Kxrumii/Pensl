package id.voca.audio.core.audio.export.tags

import id.voca.audio.core.audio.export.AudioMetadata
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * Menambah metadata gaya iTunes (`moov/udta/meta/ilst`) ke M4A. Bila `moov` berada di depan data audio, offset
 * potongan (`stco`/`co64`) ikut digeser. Berkas yang susunannya tidak dikenali tidak diubah.
 */
object Mp4Tags {
    private const val MAX_MOOV_BYTES = 64L shl 20
    private val CONTAINERS = setOf("trak", "mdia", "minf", "stbl")

    private class Box(val type: String, val start: Int, val body: Int, val end: Int)

    fun write(file: File, metadata: AudioMetadata) {
        val items = listOf("\u00A9nam" to metadata.title, "\u00A9ART" to metadata.artist, "\u00A9alb" to metadata.album)
            .filter { it.second.isNotBlank() }
        if (items.isEmpty()) return
        val (moovStart, moov) = readMoov(file) ?: return
        val children = boxes(moov, headerBytes(moov), moov.size) ?: return

        val ilst = box("ilst", items.map { (type, value) ->
            box(type, box("data", int(1), int(0), value.toByteArray(Charsets.UTF_8)))
        })
        val handler = box("hdlr", int(0), int(0), latin("mdirappl"), ByteArray(9))
        val meta = box("meta", int(0), handler, ilst)

        var hasUdta = false
        val parts = children.map { child ->
            if (child.type != "udta") {
                moov.copyOfRange(child.start, child.end)
            } else {
                hasUdta = true
                val kept = boxes(moov, child.body, child.end) ?: return
                box("udta", kept.filter { it.type != "meta" }.map { moov.copyOfRange(it.start, it.end) } + listOf(meta))
            }
        }
        val rebuilt = box("moov", if (hasUdta) parts else parts + listOf(box("udta", meta)))

        // Hanya data yang berada sesudah moov lama yang berpindah tempat.
        if (!shiftOffsets(rebuilt, 8, rebuilt.size, moovStart, (rebuilt.size - moov.size).toLong())) return
        splice(file, moovStart, moovStart + moov.size, rebuilt)
    }

    /** Posisi dan isi box `moov` tingkat atas. */
    private fun readMoov(file: File): Pair<Long, ByteArray>? = RandomAccessFile(file, "r").use { input ->
        var at = 0L
        while (input.length() - at >= 8) {
            input.seek(at)
            var size = input.readInt().toLong() and 0xFFFFFFFFL
            val type = ByteArray(4).also { input.readFully(it) }
            if (size == 1L) {
                if (input.length() - at < 16) return null
                size = input.readLong()
            } else if (size == 0L) {
                size = input.length() - at
            }
            if (size < 8 || size > input.length() - at) return null
            if (String(type, Charsets.ISO_8859_1) == "moov") {
                if (size > MAX_MOOV_BYTES) return null
                val data = ByteArray(size.toInt())
                input.seek(at)
                input.readFully(data)
                return at to data
            }
            at += size
        }
        null
    }

    private fun headerBytes(box: ByteArray) = if (ByteBuffer.wrap(box).int == 1) 16 else 8

    /** Box berurutan di `[from, to)`, atau `null` bila ukurannya tidak pas. */
    private fun boxes(data: ByteArray, from: Int, to: Int): List<Box>? {
        val out = mutableListOf<Box>()
        var at = from
        while (at < to) {
            if (to - at < 8) return null
            val size = ByteBuffer.wrap(data, at, 4).int
            if (size < 8 || size > to - at) return null
            out += Box(String(data, at + 4, 4, Charsets.ISO_8859_1), at, at + 8, at + size)
            at += size
        }
        return out
    }

    private fun shiftOffsets(data: ByteArray, from: Int, to: Int, after: Long, delta: Long): Boolean {
        val children = boxes(data, from, to) ?: return false
        return children.all { box ->
            when (box.type) {
                in CONTAINERS -> shiftOffsets(data, box.body, box.end, after, delta)
                "stco", "co64" -> shiftTable(data, box, after, delta)
                else -> true
            }
        }
    }

    private fun shiftTable(data: ByteArray, box: Box, after: Long, delta: Long): Boolean {
        val width = if (box.type == "stco") 4 else 8
        if (box.end - box.body < 8) return false
        val view = ByteBuffer.wrap(data)
        val count = view.getInt(box.body + 4)
        if (count < 0 || count > (box.end - box.body - 8) / width) return false
        for (i in 0 until count) {
            val at = box.body + 8 + i * width
            val old = if (width == 4) view.getInt(at).toLong() and 0xFFFFFFFFL else view.getLong(at)
            if (old <= after) continue
            val moved = old + delta
            if (width == 8) view.putLong(at, moved) else if (moved <= 0xFFFFFFFFL) view.putInt(at, moved.toInt()) else return false
        }
        return true
    }

    private fun box(type: String, vararg parts: ByteArray): ByteArray = box(type, parts.asList())

    private fun box(type: String, parts: List<ByteArray>): ByteArray {
        val size = 8 + parts.sumOf { it.size }
        val out = ByteBuffer.allocate(size).putInt(size).put(latin(type))
        parts.forEach { out.put(it) }
        return out.array()
    }

    private fun int(value: Int) = ByteBuffer.allocate(4).putInt(value).array()

    private fun latin(text: String) = text.toByteArray(Charsets.ISO_8859_1)
}
