package id.voca.audio.core.data.repository

import id.voca.audio.core.data.local.ProjectDao
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.flow.Flow

class ProjectRepository(
    private val projectDao: ProjectDao,
    private val audioFileManager: AudioFileManager,
) {
    fun observeAll(): Flow<List<ProjectEntity>> = projectDao.observeAll()

    fun observeByPreset(presetId: Long): Flow<List<ProjectEntity>> = projectDao.observeByPreset(presetId)

    suspend fun getById(id: Long): ProjectEntity? = projectDao.getById(id)

    suspend fun saveProject(project: ProjectEntity): Long = projectDao.upsert(project)

    suspend fun deleteProjectWithReference(id: Long): Boolean {
        val existing = projectDao.getById(id) ?: return false
        val deleted = projectDao.deleteById(id) > 0
        if (deleted) {
            audioFileManager.deleteReferenceFileSafely(existing.referenceFileName)
        }
        return deleted
    }
}
