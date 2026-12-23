package id.voca.audio.core.data.storage

import android.content.Context
import java.io.File
import java.util.UUID

/**
 * Mengelola seluruh berkas privat aplikasi di bawah filesDir dengan validasi canonical path
 * untuk mencegah path traversal dan file terputus.
 */
class AudioFileManager(rootFilesDir: File, private val cacheDir: File = File(rootFilesDir, "cache")) {

    constructor(context: Context) : this(context.filesDir, context.cacheDir)

    val recordingsDir: File = File(rootFilesDir, DIR_RECORDINGS).apply { mkdirs() }
    val modelsDir: File = File(rootFilesDir, DIR_MODELS).apply { mkdirs() }
    val exportsDir: File = File(rootFilesDir, DIR_EXPORTS).apply { mkdirs() }

    fun createNewRawRecordingFileName(): String = "voca_${UUID.randomUUID()}_raw.wav"

    fun resolveRecordingFile(fileName: String): File = resolveInsideDirectory(recordingsDir, fileName)

    fun resolveModelFile(fileName: String): File = resolveInsideDirectory(modelsDir, fileName)

    fun resolveExportFile(fileName: String): File = resolveInsideDirectory(exportsDir, fileName)

    fun deleteRecordingFileSafely(fileName: String?): Boolean {
        if (fileName.isNullOrBlank()) return false
        return runCatching {
            val file = resolveRecordingFile(fileName)
            !file.exists() || file.delete()
        }.getOrDefault(false)
    }

    /** Membuang audio turunan (cache dekode dan hasil Noise Reduction) milik rekaman [fileName]. */
    fun deleteDerivedCaches(fileName: String) {
        File(cacheDir, "pcm/$fileName.fxpc").delete()
        File(cacheDir, "nr").listFiles()
            ?.filter { it.name.startsWith("nr-$fileName.fxpc-") }
            ?.forEach { it.delete() }
    }

    /** Membuang berkas sementara yang tertinggal dari proses yang mati, yang dibuat sebelum [startedBefore]. */
    fun deleteInterruptedCacheFiles(startedBefore: Long) {
        val imports = cacheDir.listFiles().orEmpty()
            .filter { it.name.startsWith("import-") && it.name.endsWith(".part") }
        val renders = listOf("pcm", "nr")
            .flatMap { File(cacheDir, it).listFiles().orEmpty().toList() }
            .filter { it.name.endsWith(".tmp") || it.name.startsWith("autolevel-") }
        (imports + renders)
            .filter { it.isFile && it.lastModified() < startedBefore }
            .forEach { it.delete() }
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
     * Cache yang bisa dibuat ulang: hasil Noise Reduction (`nr/`), audio yang sudah didekode (`pcm/`), dan sisa
     * cache v1 di folder rekaman.
     */
    fun computeProcessingCacheBytes(): Long = processingCacheFiles().sumOf { it.length() }

    /** Menghapus cache pemrosesan. Rekaman tidak disentuh. Mengembalikan jumlah byte yang dibebaskan. */
    fun deleteProcessingCache(): Long {
        var freed = 0L
        processingCacheFiles().forEach { file ->
            val size = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) freed += size
        }
        return freed
    }

    private fun processingCacheFiles(): List<File> {
        val legacy = (recordingsDir.listFiles() ?: emptyArray()).filter { it.isFile && isProcessingCache(it) }
        val cached = listOf("nr", "pcm").flatMap { name ->
            (File(cacheDir, name).listFiles() ?: emptyArray()).filter { it.isFile }
        }
        return legacy + cached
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
        const val DIR_EXPORTS = "exports"
    }
}
