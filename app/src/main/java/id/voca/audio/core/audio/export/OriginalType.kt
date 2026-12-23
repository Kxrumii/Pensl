package id.voca.audio.core.audio.export

import java.io.File

/** Berkas asli di folder rekaman dan cara menulis salinannya ke dokumen pilihan pengguna. */
class Originals(val file: (fileName: String) -> File, val documents: ExportTarget)

data class OriginalType(val extension: String, val mimeType: String)

/** Banyak byte di awal berkas yang dibutuhkan [originalType]. */
const val ORIGINAL_HEAD_BYTES = 12

private val generic = OriginalType("bin", "application/octet-stream")

/** Jenis berkas dari byte awalnya, karena berkas impor disimpan tanpa ekstensi aslinya. */
fun originalType(head: ByteArray): OriginalType {
    val text = String(head, Charsets.ISO_8859_1)
    val first = head.getOrNull(0)?.toInt()?.and(0xFF)
    val second = head.getOrNull(1)?.toInt()?.and(0xFF) ?: 0
    return when {
        text.startsWith("RIFF") && text.drop(8).startsWith("WAVE") -> OriginalType("wav", "audio/wav")
        text.startsWith("fLaC") -> OriginalType("flac", "audio/flac")
        text.startsWith("OggS") -> OriginalType("ogg", "audio/ogg")
        text.startsWith("ID3") -> OriginalType("mp3", "audio/mpeg")
        text.startsWith("#!AMR") -> OriginalType("amr", "audio/amr")
        text.startsWith("\u001A\u0045\u00DF\u00A3") -> OriginalType("mkv", "video/x-matroska")
        text.drop(4).startsWith("ftyp") -> when {
            text.drop(8).startsWith("M4A") -> OriginalType("m4a", "audio/mp4")
            text.drop(8).startsWith("3g") -> OriginalType("3gp", "video/3gpp")
            else -> OriginalType("mp4", "video/mp4")
        }
        // ADTS (AAC) diperiksa sebelum sinkronisasi MP3, karena polanya lebih sempit.
        first == 0xFF && second and 0xF6 == 0xF0 -> OriginalType("aac", "audio/aac")
        first == 0xFF && second and 0xE0 == 0xE0 -> OriginalType("mp3", "audio/mpeg")
        else -> generic
    }
}
