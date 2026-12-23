package id.voca.audio.core.data

import id.voca.audio.core.data.local.AssetOrigin
import id.voca.audio.core.data.local.AudioAssetEntity
import id.voca.audio.core.data.local.EffectProjectEntity
import id.voca.audio.core.data.local.LibraryDao
import id.voca.audio.core.data.local.ProjectWithAsset
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.preset.EffectPresets
import id.voca.dsp.WavHeader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ProjectItem(
    val id: Long,
    val title: String,
    val presetId: String,
    val nrEnabled: Boolean,
    val asset: AudioAssetEntity,
)

data class OrphanRecoveryResult(val recoveredCount: Int, val deletedCount: Int)

class ProjectRepository(
    private val dao: LibraryDao,
    private val files: AudioFileManager,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeAll(): Flow<List<ProjectItem>> = dao.observeAll().map { rows -> rows.map { it.toItem() } }

    suspend fun get(id: Long): ProjectItem? = dao.get(id)?.toItem()

    /** Mencatat berkas [fileName] di folder rekaman sebagai project baru dengan preset asli. */
    suspend fun create(
        origin: AssetOrigin,
        fileName: String,
        sampleRateHz: Int,
        channelCount: Int,
        durationMs: Long,
        title: String,
        createdAt: Long = clock(),
    ): Long = dao.insertWithAsset(
        AudioAssetEntity(
            origin = origin.name,
            fileName = fileName,
            sampleRateHz = sampleRateHz,
            channelCount = channelCount,
            durationMs = durationMs,
            createdAt = createdAt,
        ),
        EffectProjectEntity(
            assetId = 0L,
            title = title,
            presetId = EffectPresets.all.first().id,
            nrEnabled = false,
            createdAt = createdAt,
            updatedAt = createdAt,
        ),
    )

    suspend fun rename(id: Long, title: String) = change(id) { it.copy(title = title) }

    suspend fun setEffect(id: Long, presetId: String, nrEnabled: Boolean) =
        change(id) { it.copy(presetId = presetId, nrEnabled = nrEnabled) }

    /** Project baru yang memakai audio yang sama. Mengembalikan id-nya, atau 0 bila [id] tidak ada. */
    suspend fun duplicate(id: Long): Long {
        val source = dao.get(id)?.project ?: return 0L
        val now = clock()
        return dao.insert(source.copy(id = 0L, createdAt = now, updatedAt = now))
    }

    suspend fun delete(id: Long) {
        val fileName = dao.deleteProject(id) ?: return
        if (files.deleteRecordingFileSafely(fileName)) dao.removePendingDelete(fileName)
    }

    /**
     * Memproses WAV di folder rekaman yang belum tercatat, misalnya karena proses mati saat merekam.
     * WAV valid minimal [MIN_RECOVERABLE_DURATION_MS] dijadikan project (header diperbaiki dari panjang berkas),
     * yang lebih pendek atau lebih kecil dari satu header dihapus, dan berkas yang bukan WAV PCM 16-bit
     * dibiarkan. Berkas di antrean hapus, sisa pemrosesan v1, dan [inUse] tidak disentuh.
     */
    suspend fun recoverOrphans(inUse: Set<String>): OrphanRecoveryResult {
        val known = dao.assetFileNames().toSet() + dao.pendingDeletes() + inUse
        var recovered = 0
        var deleted = 0
        for (orphan in files.findOrphanRecordingFiles(known)) {
            if (isLegacyLeftover(orphan.name)) continue
            if (orphan.length() < WavHeader.HEADER_SIZE_BYTES) {
                if (files.deleteRecordingFileSafely(orphan.name)) deleted++
                continue
            }
            val info = runCatching { WavHeader.recoverFromFileLength(orphan) }.getOrNull() ?: continue
            if (info.durationMs < MIN_RECOVERABLE_DURATION_MS) {
                if (files.deleteRecordingFileSafely(orphan.name)) deleted++
                continue
            }
            val startedAt = orphan.lastModified() - info.durationMs
            create(AssetOrigin.RECORDING, orphan.name, info.sampleRate, info.channels, info.durationMs, "", startedAt)
            recovered++
        }
        return OrphanRecoveryResult(recovered, deleted)
    }

    private suspend fun change(id: Long, edit: (EffectProjectEntity) -> EffectProjectEntity) {
        val project = dao.get(id)?.project ?: return
        dao.update(edit(project).copy(updatedAt = clock()))
    }

    private fun ProjectWithAsset.toItem() =
        ProjectItem(project.id, project.title, project.presetId, project.nrEnabled, asset)

    companion object {
        const val MIN_RECOVERABLE_DURATION_MS = 1_000L
    }
}
