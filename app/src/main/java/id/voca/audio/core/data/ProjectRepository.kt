package id.voca.audio.core.data

import id.voca.audio.core.data.local.AssetOrigin
import id.voca.audio.core.data.local.AudioAssetEntity
import id.voca.audio.core.data.local.EffectProjectEntity
import id.voca.audio.core.data.local.LibraryDao
import id.voca.audio.core.data.local.ProjectGroupEntity
import id.voca.audio.core.data.local.ProjectWithAsset
import id.voca.audio.core.data.local.UserPresetEntity
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.core.preset.EffectPresets
import id.voca.dsp.WavHeader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

data class ProjectItem(
    val id: Long,
    val title: String,
    val presetId: String,
    val nrEnabled: Boolean,
    val asset: AudioAssetEntity,
    val document: String? = null,
    val nrModel: String? = null,
    val revision: Long = 0L,
    val groupId: Long? = null,
)

data class OrphanRecoveryResult(val recoveredCount: Int, val deletedCount: Int)

class ProjectRepository(
    private val dao: LibraryDao,
    private val files: AudioFileManager,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val recovery = Mutex()
    private val legacyCleanup = LegacyCleanup(dao, files)

    fun observeAll(): Flow<List<ProjectItem>> = dao.observeAll().map { rows -> rows.map { it.toItem() } }

    suspend fun get(id: Long): ProjectItem? = dao.get(id)?.toItem()

    fun holdSource(asset: AudioAssetEntity) =
        id.voca.audio.core.audio.AudioLeases.acquire(files.resolveRecordingFile(asset.fileName))

    suspend fun hasAsset(fileName: String): Boolean = fileName in dao.assetFileNames()

    suspend fun legacyCleanupInventory(): LegacyCleanupInventory = legacyCleanup.inventory()

    suspend fun cleanLegacyFiles(reviewed: LegacyCleanupInventory): Boolean =
        legacyCleanup.run(confirmed = true, reviewed = reviewed)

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

    suspend fun rename(id: Long, title: String) = dao.rename(id, title, clock())

    suspend fun setEffect(id: Long, presetId: String, nrEnabled: Boolean) =
        dao.setLegacyEffect(id, presetId, nrEnabled, clock())

    suspend fun saveDocument(
        id: Long,
        expectedRevision: Long,
        presetId: String,
        nrEnabled: Boolean,
        nrModel: String?,
        document: String?,
    ): Boolean = dao.saveDocument(id, expectedRevision, presetId, nrEnabled, nrModel, document, clock()) == 1

    fun observePresets(): Flow<List<UserPresetEntity>> = dao.observePresets()

    suspend fun savePreset(name: String, document: String) = dao.savePreset(UserPresetEntity(name, document))

    suspend fun organizePreset(source: String, target: String, copy: Boolean): Boolean {
        val name = target.trim()
        if (name.length !in 1..60 || name == source) return false
        return if (copy) dao.copyPreset(source, name) != -1L else dao.renamePreset(source, name) == 1
    }

    suspend fun deletePreset(name: String) = dao.deletePreset(name)

    /** Project baru yang memakai audio yang sama. Mengembalikan id-nya, atau 0 bila [id] tidak ada. */
    suspend fun duplicate(id: Long): Long = dao.duplicate(id, clock())

    suspend fun delete(id: Long) {
        val fileName = dao.deleteProject(id) ?: return
        files.deleteDerivedCaches(fileName)
        if (files.deleteRecordingFileSafely(fileName)) dao.removePendingDelete(fileName)
    }

    suspend fun deleteAll(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val fileNames = dao.deleteProjects(ids.distinct())
        for (fileName in fileNames) {
            files.deleteDerivedCaches(fileName)
            if (files.deleteRecordingFileSafely(fileName)) dao.removePendingDelete(fileName)
        }
    }

    fun observeGroups(): Flow<List<ProjectGroupEntity>> = dao.observeGroups()

    suspend fun createGroup(name: String): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return 0L
        return dao.insertGroup(ProjectGroupEntity(name = trimmed, createdAt = clock()))
    }

    suspend fun renameGroup(id: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        dao.renameGroup(id, trimmed)
    }

    suspend fun deleteGroup(id: Long) = dao.deleteGroup(id)

    suspend fun moveToGroup(projectIds: Collection<Long>, groupId: Long?) {
        if (projectIds.isEmpty()) return
        dao.setProjectsGroup(projectIds.distinct(), groupId)
    }

    /**
     * Memproses WAV di folder rekaman yang belum tercatat, misalnya karena proses mati saat merekam.
     * WAV valid minimal [MIN_RECOVERABLE_DURATION_MS] dijadikan project (header diperbaiki dari panjang berkas),
     * yang lebih pendek atau lebih kecil dari satu header dihapus, dan berkas yang bukan WAV PCM 16-bit
     * dibiarkan. Berkas di antrean hapus, sisa pemrosesan v1, dan [inUse] tidak disentuh.
     *
     * Hanya satu pemulihan berjalan dalam satu waktu, dan berkas yang gagal dicatat (misalnya penyimpanan
     * penuh) dilewati untuk dicoba lagi nanti. [inUse] ditanyakan sesudah daftar berkas dibaca, supaya
     * rekaman yang baru dimulai tidak dianggap berkas terputus.
     */
    suspend fun recoverOrphans(inUse: () -> Set<String>): OrphanRecoveryResult = recovery.withLock {
        files.recoverInterruptedImports(::hasAsset)
        val known = dao.assetFileNames().toSet() + dao.pendingDeletes()
        val orphans = files.findOrphanRecordingFiles(known)
        val busy = inUse()
        var recovered = 0
        var deleted = 0
        for (orphan in orphans) {
            if (orphan.name in busy || isLegacyLeftover(orphan.name)) continue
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
            try {
                create(AssetOrigin.RECORDING, orphan.name, info.sampleRate, info.channels, info.durationMs, "", startedAt)
                recovered++
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Berkas tetap ada, jadi dicoba lagi pada pemulihan berikutnya.
            }
        }
        OrphanRecoveryResult(recovered, deleted)
    }

    private fun ProjectWithAsset.toItem() = ProjectItem(
        id = project.id,
        title = project.title,
        presetId = project.presetId,
        nrEnabled = project.nrEnabled,
        asset = asset,
        document = project.document,
        nrModel = project.nrModel,
        revision = project.revision,
        groupId = project.groupId,
    )

    companion object {
        const val MIN_RECOVERABLE_DURATION_MS = 1_000L
    }
}
