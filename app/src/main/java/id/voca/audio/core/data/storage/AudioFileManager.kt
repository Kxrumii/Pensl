package id.voca.audio.core.data.storage

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

/**
 * Mengelola seluruh berkas privat aplikasi di bawah filesDir dengan validasi canonical path
 * untuk mencegah path traversal dan file terputus.
 */
class AudioFileManager(rootFilesDir: File) {

    constructor(context: Context) : this(context.filesDir)

    val recordingsDir: File = File(rootFilesDir, DIR_RECORDINGS).apply { mkdirs() }
    val modelsDir: File = File(rootFilesDir, DIR_MODELS).apply { mkdirs() }
    val referencesDir: File = File(rootFilesDir, DIR_REFERENCES).apply { mkdirs() }
    val exportsDir: File = File(rootFilesDir, DIR_EXPORTS).apply { mkdirs() }

    fun createNewRawRecordingFileName(): String = "voca_${UUID.randomUUID()}_raw.wav"

    fun deriveStudioFileName(rawFileName: String): String {
        val clean = sanitizeSimpleFileName(rawFileName)
        return when {
            clean.endsWith("_raw.wav", ignoreCase = true) ->
                clean.dropLast("_raw.wav".length) + "_studio.wav"
            clean.endsWith(".wav", ignoreCase = true) ->
                clean.dropLast(".wav".length) + "_studio.wav"
            else -> "${clean}_studio.wav"
        }
    }

    fun resolveRecordingFile(fileName: String): File = resolveInsideDirectory(recordingsDir, fileName)

    fun resolveModelFile(fileName: String): File = resolveInsideDirectory(modelsDir, fileName)

    fun resolveReferenceFile(fileName: String): File = resolveInsideDirectory(referencesDir, fileName)

    fun resolveExportFile(fileName: String): File = resolveInsideDirectory(exportsDir, fileName)

    fun deleteRecordingFileSafely(fileName: String?): Boolean {
        if (fileName.isNullOrBlank()) return false
        return runCatching {
            val file = resolveRecordingFile(fileName)
            !file.exists() || file.delete()
        }.getOrDefault(false)
    }

    fun createReferenceFileName(extension: String): String {
        val safeExt = extension.lowercase(Locale.US)
            .filter { it.isLetterOrDigit() }
            .ifBlank { "bin" }
            .take(12)
        return "ref_${UUID.randomUUID()}.$safeExt"
    }

    suspend fun importReferenceUri(
        context: Context,
        uri: Uri,
        extension: String,
    ): File = withContext(Dispatchers.IO) {
        val fileName = createReferenceFileName(extension)
        val targetFile = resolveReferenceFile(fileName)
        val tmpFile = File(targetFile.parentFile, "$fileName.tmp")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("Tidak dapat membuka berkas referensi dari URI.")
            input.use { stream ->
                FileOutputStream(tmpFile).use { output ->
                    stream.copyTo(output)
                    output.flush()
                }
            }
            if (targetFile.exists()) {
                targetFile.delete()
            }
            check(tmpFile.renameTo(targetFile)) {
                "Gagal menyimpan salinan referensi lokal."
            }
            targetFile
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        }
    }

    /** Menyalin berkas referensi yang sudah ada ke berkas baru (dipakai saat menduplikat halaman). */
    suspend fun duplicateReferenceFile(fileName: String): File? = withContext(Dispatchers.IO) {
        runCatching {
            val source = resolveReferenceFile(fileName)
            if (!source.exists()) return@runCatching null
            val extension = source.extension.ifBlank { "bin" }
            val target = resolveReferenceFile(createReferenceFileName(extension))
            source.copyTo(target, overwrite = false)
            target
        }.getOrNull()
    }

    fun deleteReferenceFileSafely(fileName: String?): Boolean {
        if (fileName.isNullOrBlank()) return false
        return runCatching {
            val file = resolveReferenceFile(fileName)
            !file.exists() || file.delete()
        }.getOrDefault(false)
    }

    fun computeDirectoryBytes(dir: File): Long {
        if (!dir.exists() || !dir.isDirectory) return 0L
        return dir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    /** Ruang rekaman tanpa cache pemrosesan, yang dihitung terpisah di [computeProcessingCacheBytes]. */
    fun computeRecordingsStorageBytes(): Long =
        (recordingsDir.listFiles() ?: emptyArray()).filter { it.isFile && !isProcessingCache(it) }.sumOf { it.length() }

    /**
     * Cache hasil Noise Reduction (`*_denoised.f32`) yang disimpan supaya pemrosesan ulang dengan
     * pengaturan lain tidak perlu menjalankan model lagi. Ukurannya sekitar dua kali rekaman asli.
     */
    fun computeProcessingCacheBytes(): Long =
        (recordingsDir.listFiles() ?: emptyArray()).filter { it.isFile && isProcessingCache(it) }.sumOf { it.length() }

    /** Menghapus cache pemrosesan. Rekaman dan hasil Studio tidak disentuh. Mengembalikan jumlah byte yang dibebaskan. */
    fun deleteProcessingCache(): Long {
        var freed = 0L
        (recordingsDir.listFiles() ?: emptyArray()).filter { it.isFile && isProcessingCache(it) }.forEach { file ->
            val size = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) freed += size
        }
        return freed
    }

    private fun isProcessingCache(file: File): Boolean =
        file.name.endsWith("_denoised.f32") || file.name.endsWith("_denoised.f32.tmp")

    fun computeModelsStorageBytes(): Long = computeDirectoryBytes(modelsDir)

    fun findOrphanRecordingFiles(knownFileNames: Set<String>): List<File> {
        val files = recordingsDir.listFiles() ?: return emptyList()
        return files.filter { file ->
            file.isFile &&
                file.name.endsWith(".wav", ignoreCase = true) &&
                file.name !in knownFileNames
        }
    }

    private fun resolveInsideDirectory(directory: File, fileName: String): File {
        val cleanName = sanitizeSimpleFileName(fileName)
        directory.mkdirs()
        val candidate = File(directory, cleanName)
        val dirCanonical = directory.canonicalPath.trimEnd(File.separatorChar) + File.separatorChar
        val fileCanonical = candidate.canonicalPath
        require(fileCanonical.startsWith(dirCanonical)) {
            "Path di luar direktori privat tidak diizinkan: $fileName"
        }
        return candidate
    }

    private fun sanitizeSimpleFileName(fileName: String): String {
        require(fileName.isNotBlank()) { "Nama file tidak boleh kosong." }
        require('/' !in fileName && '\\' !in fileName) {
            "Nama file tidak boleh mengandung pemisah direktori: $fileName"
        }
        require(fileName != "." && fileName != "..") {
            "Nama file tidak valid: $fileName"
        }
        return fileName
    }

    companion object {
        const val DIR_RECORDINGS = "recordings"
        const val DIR_MODELS = "models"
        const val DIR_REFERENCES = "references"
        const val DIR_EXPORTS = "exports"
    }
}
