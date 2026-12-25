package id.voca.audio.core.data

import id.voca.audio.core.audio.export.WavPcmSource
import id.voca.audio.core.data.local.LibraryDao
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.dsp.WavHeader
import java.io.File

/** Berkas sisa pemrosesan Studio v1 di folder rekaman. Aplikasi sekarang tidak membuat berkas seperti ini. */
internal fun isLegacyLeftover(fileName: String): Boolean =
    listOf("_denoised.f32", "_denoised.f32.tmp", "_denoised.wav", "_studio.wav", "_studio.wav.tmp").any { fileName.endsWith(it) }

data class LegacyCleanupInventory(val audioFiles: List<String>, val referenceFiles: List<String>) {
    val isEmpty: Boolean get() = audioFiles.isEmpty() && referenceFiles.isEmpty()
}

/** Melanjutkan penghapusan project. Sisa Studio dan lampiran latihan memerlukan konfirmasi tersendiri. */
class LegacyCleanup(
    private val dao: LibraryDao,
    private val files: AudioFileManager,
    filesDir: File = files.rootFilesDir,
) {
    private val references = File(filesDir, "references")

    suspend fun inventory(): LegacyCleanupInventory {
        val inUse = dao.assetFileNames().toSet()
        val protected = dao.pendingDeletes().toSet() - dao.pendingDeletes(includeProtected = false).toSet()
        val audio = (protected + legacyRecordingNames()).filter { name ->
            name !in inUse && runCatching { files.resolveRecordingFile(name).isFile }.getOrDefault(false)
        }.sorted()
        val attachments = references.walkTopDown().filter(File::isFile).map { it.relativeTo(references).path }
            .sorted().toList()
        return LegacyCleanupInventory(audio, attachments)
    }

    /** Panggil dengan [confirmed] setelah inventaris diperiksa. Nilai false berarti masih ada pekerjaan. */
    suspend fun run(confirmed: Boolean = false, reviewed: LegacyCleanupInventory? = null): Boolean {
        val inUse = dao.assetFileNames().toSet()
        val approved = if (confirmed && !dao.hasMissingAssets() &&
            dao.recordingFileNames().all(::isReadableRecording)
        ) {
            inventory().takeIf { reviewed == null || reviewed == it }
        } else {
            null
        }
        var queueDrained = true
        val targets = dao.pendingDeletes(includeProtected = false).toSet() + approved?.audioFiles.orEmpty()
        for (name in targets) {
            val valid = runCatching { files.resolveRecordingFile(name) }.isSuccess
            if (name in inUse || !valid || files.deleteRecordingFileSafely(name)) {
                dao.removePendingDelete(name)
            } else {
                queueDrained = false
            }
        }
        if (approved == null) return !confirmed && queueDrained

        val referenceRoot = references.canonicalPath + File.separator
        for (name in approved.referenceFiles) {
            val attachment = references.resolve(name)
            if (attachment.canonicalPath.startsWith(referenceRoot)) attachment.delete()
        }
        references.walkBottomUp().filter(File::isDirectory).forEach { it.delete() }
        return queueDrained && inventory().isEmpty
    }

    private fun legacyRecordingNames(): List<String> = files.recordingsDir.listFiles().orEmpty()
        .filter { it.isFile && isLegacyLeftover(it.name) }
        .map(File::getName)

    private fun isReadableRecording(fileName: String): Boolean = runCatching {
        val file = files.resolveRecordingFile(fileName)
        WavPcmSource(file).use { wav ->
            wav.totalFrames > 0 && file.length() >= WavHeader.HEADER_SIZE_BYTES + wav.totalFrames * wav.channels * 2 &&
                wav.read(FloatArray(wav.channels)) == 1
        }
    }.getOrDefault(false)
}
