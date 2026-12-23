package id.voca.audio.core.audio.export.tags

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Mengganti byte `[start, end)` milik [file] dengan [replacement]. Berkas lama utuh sampai yang baru lengkap. */
internal fun splice(file: File, start: Long, end: Long, replacement: ByteArray) {
    val temp = File(file.path + ".tag")
    try {
        file.inputStream().buffered().use { input ->
            temp.outputStream().buffered().use { output ->
                copy(input, output, start)
                output.write(replacement)
                var skipped = 0L
                while (skipped < end - start) {
                    val n = input.skip(end - start - skipped)
                    if (n <= 0) throw IOException("berkas terpotong")
                    skipped += n
                }
                input.copyTo(output)
            }
        }
        if (!temp.renameTo(file)) throw IOException("tidak bisa mengganti ${file.name}")
    } finally {
        temp.delete()
    }
}

private fun copy(input: InputStream, output: OutputStream, count: Long) {
    val buffer = ByteArray(64 * 1024)
    var left = count
    while (left > 0) {
        val n = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
        if (n < 0) throw IOException("berkas terpotong")
        output.write(buffer, 0, n)
        left -= n
    }
}
