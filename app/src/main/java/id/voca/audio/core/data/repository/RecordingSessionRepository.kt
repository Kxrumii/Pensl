package id.voca.audio.core.data.repository

import id.voca.audio.core.data.local.RecordingSessionDao
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.core.data.local.TimelineMarkerDao
import id.voca.audio.core.data.local.TimelineMarkerEntity
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.flow.Flow
import java.io.File

class RecordingSessionRepository(
    private val sessionDao: RecordingSessionDao,
    private val markerDao: TimelineMarkerDao,
    private val audioFileManager: AudioFileManager,
) {
    fun observeAll(): Flow<List<RecordingSessionEntity>> = sessionDao.observeAll()

    fun observeByMode(mode: SessionMode): Flow<List<RecordingSessionEntity>> =
        sessionDao.observeByMode(mode.name)

    suspend fun getById(id: Long): RecordingSessionEntity? = sessionDao.getById(id)

    suspend fun insertSession(session: RecordingSessionEntity): Long = sessionDao.insert(session)

    suspend fun updateSession(session: RecordingSessionEntity) = sessionDao.update(session)

    fun observeMarkers(sessionId: Long): Flow<List<TimelineMarkerEntity>> =
        markerDao.observeBySession(sessionId)

    suspend fun addMarker(marker: TimelineMarkerEntity): Long = markerDao.insert(marker)

    suspend fun replaceSystemMarkers(sessionId: Long, markers: List<TimelineMarkerEntity>) {
        markerDao.deleteBySessionAndSource(sessionId)
        if (markers.isNotEmpty()) {
            markerDao.insertAll(markers)
        }
    }

    suspend fun deleteMarker(markerId: Long): Boolean = markerDao.deleteById(markerId) > 0

    /**
     * Menghapus baris sesi di Room terlebih dahulu baru menghapus berkas WAV privat
     * agar tidak meninggalkan baris tanpa audio bila penghapusan DB gagal.
     */
    suspend fun deleteSessionWithFiles(sessionId: Long): Boolean {
        val existing = sessionDao.getById(sessionId) ?: return false
        val deletedRows = sessionDao.deleteById(sessionId)
        if (deletedRows > 0) {
            audioFileManager.deleteRecordingFileSafely(existing.rawAudioFileName)
            audioFileManager.deleteRecordingFileSafely(existing.studioAudioFileName)
            return true
        }
        return false
    }

    suspend fun findOrphanRecordingFiles(): List<File> {
        val known = buildSet {
            addAll(sessionDao.getAllRawAudioFileNames())
            addAll(sessionDao.getAllStudioAudioFileNames())
        }
        return audioFileManager.findOrphanRecordingFiles(known)
    }

    suspend fun cleanupOrphanRecordingFiles(activeRecordingFileName: String? = null): Int {
        var deletedCount = 0
        for (orphan in findOrphanRecordingFiles()) {
            if (orphan.name == activeRecordingFileName) continue
            if (audioFileManager.deleteRecordingFileSafely(orphan.name)) {
                deletedCount++
            }
        }
        return deletedCount
    }
}
