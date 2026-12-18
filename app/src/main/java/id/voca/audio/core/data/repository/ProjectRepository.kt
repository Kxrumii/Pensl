package id.voca.audio.core.data.repository

import id.voca.audio.core.data.local.PageToolDao
import id.voca.audio.core.data.local.ProjectDao
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class ProjectRepository(
    private val projectDao: ProjectDao,
    private val audioFileManager: AudioFileManager,
    private val toolDao: PageToolDao? = null,
) {
    fun observeAll(): Flow<List<ProjectEntity>> = projectDao.observeAll()

    fun observeCount(): Flow<Int> = projectDao.observeCount()

    /** Project untuk kartu "Lanjutkan": yang terakhir dilatih, atau yang terakhir diubah bila belum pernah berlatih. */
    fun observeLast(): Flow<ProjectEntity?> =
        combine(projectDao.observeLastTrained(), projectDao.observeLastEdited(), ::pickLastProject)

    fun observeByPreset(presetId: Long): Flow<List<ProjectEntity>> = projectDao.observeByPreset(presetId)

    suspend fun getById(id: Long): ProjectEntity? = projectDao.getById(id)

    /** Mengembalikan id project, baik untuk project baru maupun yang diperbarui. */
    suspend fun saveProject(project: ProjectEntity): Long {
        val rowId = projectDao.upsert(project)
        return if (rowId == -1L) project.id else rowId
    }

    suspend fun deleteProjectWithReference(id: Long): Boolean {
        val existing = projectDao.getById(id) ?: return false
        // Halaman dan alat ikut terhapus lewat cascade, jadi daftar media dicatat sebelum project dihapus.
        val toolMedia = toolDao?.getByProject(id)?.mapNotNull { it.mediaFileName }.orEmpty()
        val deleted = projectDao.deleteById(id) > 0
        if (deleted) {
            audioFileManager.deleteReferenceFileSafely(existing.referenceFileName)
            toolMedia.forEach(audioFileManager::deleteReferenceFileSafely)
        }
        return deleted
    }
}
