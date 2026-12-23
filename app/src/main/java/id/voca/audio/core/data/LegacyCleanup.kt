package id.voca.audio.core.data

import id.voca.audio.core.data.local.LibraryDao
import id.voca.audio.core.data.storage.AudioFileManager
import java.io.File

/** Berkas sisa pemrosesan Studio v1 di folder rekaman. Aplikasi sekarang tidak membuat berkas seperti ini. */
internal fun isLegacyLeftover(fileName: String): Boolean =
    listOf("_denoised.f32", "_denoised.f32.tmp", "_denoised.wav", "_studio.wav", "_studio.wav.tmp").any { fileName.endsWith(it) }

/**
 * Membereskan berkas yang tidak dipakai lagi: antrean `pending_deletes`, sisa pemrosesan v1, dan lampiran
 * latihan. Berkas yang dipakai sebuah project tidak pernah dihapus. Aman diulang di setiap buka aplikasi.
 */
class LegacyCleanup(
    private val dao: LibraryDao,
    private val files: AudioFileManager,
    private val filesDir: File,
) {
    suspend fun run() {
        val inUse = dao.assetFileNames().toSet()
        for (name in dao.pendingDeletes()) {
            val valid = runCatching { files.resolveRecordingFile(name) }.isSuccess
            // Baris dipertahankan hanya bila berkasnya masih ada dan gagal dihapus, supaya dicoba lagi.
            if (name in inUse || !valid || files.deleteRecordingFileSafely(name)) dao.removePendingDelete(name)
        }
        files.recordingsDir.listFiles().orEmpty()
            .filter { it.isFile && isLegacyLeftover(it.name) && it.name !in inUse }
            .forEach { it.delete() }
        File(filesDir, "references").deleteRecursively()
    }
}
