package id.voca.audio.core.data.storage

import android.content.Context
import id.voca.audio.core.audio.AudioLeases
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Mengelola seluruh berkas privat aplikasi di bawah filesDir dengan validasi canonical path
 * untuk mencegah path traversal dan file terputus.
 */
class AudioFileManager(internal val rootFilesDir: File, private val cacheDir: File = File(rootFilesDir, "cache")) {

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
            AudioLeases.deleteIfIdle(file)
        }.getOrDefault(false)
    }

    /** Membuang audio turunan (cache dekode dan hasil Noise Reduction) milik rekaman [fileName]. */
    fun deleteDerivedCaches(fileName: String) {
        AudioLeases.deleteIfIdle(File(cacheDir, "pcm/$fileName.fxpc"))
        File(cacheDir, "nr").listFiles()
            ?.filter { it.name.startsWith("nr-$fileName.fxpc-") }
            ?.forEach { AudioLeases.deleteIfIdle(it) }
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
            .forEach { AudioLeases.deleteIfIdle(it) }
    }

    fun computeDirectoryBytes(dir: File): Long {
        if (!dir.exists() || !dir.isDirectory) return 0L
        return dir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    /** Ruang folder rekaman, termasuk berkas lama yang masih menunggu konfirmasi pembersihan. */
    fun computeRecordingsStorageBytes(): Long =
        recordingsDir.listFiles().orEmpty().filter { it.isFile }.sumOf { it.length() }

    /** Cache yang bisa dibuat ulang: hasil Noise Reduction (`nr/`) dan audio yang sudah didekode (`pcm/`). */
    fun computeProcessingCacheBytes(): Long = processingCacheFiles().sumOf { it.length() }

    /** Menghapus cache pemrosesan. Rekaman tidak disentuh. Mengembalikan jumlah byte yang dibebaskan. */
    fun deleteProcessingCache(): Long {
        var freed = 0L
        processingCacheFiles().forEach { file ->
            val size = file.length()
            if (runCatching { AudioLeases.deleteIfIdle(file) }.getOrDefault(false)) freed += size
        }
        return freed
    }

    private fun processingCacheFiles(): List<File> =
        listOf("nr", "pcm").flatMap { name ->
            File(cacheDir, name).listFiles().orEmpty().filter { it.isFile }
        }

    fun computeModelsStorageBytes(): Long = computeDirectoryBytes(modelsDir)

    fun findOrphanRecordingFiles(knownFileNames: Set<String>): List<File> {
        val files = recordingsDir.listFiles() ?: return emptyList()
        return files.filter { file ->
            file.isFile &&
                file.name.endsWith(".wav", ignoreCase = true) &&
                file.name !in knownFileNames
        }
    }

    /** Jurnal disimpan bersama sumber agar tetap ada bila sistem menghapus cache. */
    internal suspend fun <T> withImportFiles(
        isRegistered: suspend (String) -> Boolean,
        block: suspend (File, File) -> T,
    ): T {
        val import = importFiles(UUID.randomUUID().toString())
        AudioLeases.acquire(import.marker).use {
            if (!import.marker.createNewFile()) throw IOException("jurnal impor sudah ada")
            try {
                return block(import.staged, import.original)
            } finally {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    finishImport(import, isRegistered)
                }
            }
        }
    }

    internal suspend fun recoverInterruptedImports(isRegistered: suspend (String) -> Boolean) {
        for (marker in recordingsDir.listFiles().orEmpty()) {
            val id = IMPORT_MARKER.matchEntire(marker.name)?.groupValues?.get(1) ?: continue
            if (AudioLeases.inUse(marker) || !marker.isFile) continue
            finishImport(importFiles(id), isRegistered)
        }
    }

    private suspend fun finishImport(import: ImportFiles, isRegistered: suspend (String) -> Boolean) {
        val registered = try {
            isRegistered(import.original.name)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Exception) {
            return // Commit bisa sudah terjadi. Coba lagi setelah database dapat dibaca.
        }
        val stagedRemoved = deleteRecordingFileSafely(import.staged.name)
        if (!registered) deleteDerivedCaches(import.original.name)
        val originalHandled = registered || deleteRecordingFileSafely(import.original.name)
        if (stagedRemoved && originalHandled) import.marker.delete()
    }

    private fun importFiles(id: String) = ImportFiles(
        marker = resolveRecordingFile(".import_$id.pending"),
        staged = resolveRecordingFile(".import_$id.part"),
        original = resolveRecordingFile("import_$id.media"),
    )

    private data class ImportFiles(val marker: File, val staged: File, val original: File)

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

        private val IMPORT_MARKER = Regex("""\.import_([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})\.pending""")
    }
}
