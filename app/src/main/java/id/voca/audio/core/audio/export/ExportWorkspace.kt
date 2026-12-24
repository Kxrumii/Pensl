package id.voca.audio.core.audio.export

import java.io.File
import java.util.UUID

/** Setiap proses mendapat folder sendiri. Pembersihan startup boleh selesai sesudah ekspor baru dimulai. */
internal class ExportWorkspace(private val root: File) {
    val directory = File(root, "session-${UUID.randomUUID()}")

    /** Hanya folder sementara milik VOCA, termasuk UUID pekerjaan dari versi lama. */
    fun recover(): Boolean {
        var interrupted = false
        for (old in root.listFiles().orEmpty()) {
            if (old == directory || !old.isDirectory || old.canonicalFile != old.absoluteFile) continue
            val name = old.name.removePrefix("session-")
            if (runCatching { UUID.fromString(name).toString() }.getOrNull() != name) continue
            if (!old.name.startsWith("session-") || !old.list().isNullOrEmpty()) interrupted = true
            old.deleteRecursively()
        }
        return interrupted
    }
}
