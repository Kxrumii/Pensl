package id.voca.audio.core.data.repository

import id.voca.audio.core.canvas.TakeNumbering
import id.voca.audio.core.data.local.PracticeSessionDao
import id.voca.audio.core.data.local.PracticeSessionEntity
import id.voca.audio.core.data.local.ProjectUsage
import id.voca.audio.core.data.local.RecordingSessionDao
import id.voca.audio.core.data.local.RecordingSessionEntity
import kotlinx.coroutines.flow.Flow

/**
 * Sesi latihan dan take-nya. Sesi dibuat saat ada aktivitas pertama di workspace (timer jalan atau
 * mulai merekam) dan ditutup saat pengguna meninggalkan workspace. Tiap rekaman yang selesai adalah
 * satu take ([RecordingSessionEntity] dengan `sessionId` dan `takeIndex`). Sesi yang hanya memakai
 * timer tetap tersimpan sebagai sesi tanpa take.
 */
class PracticeSessionRepository(
    private val sessionDao: PracticeSessionDao,
    private val recordingDao: RecordingSessionDao,
    private val recordings: RecordingSessionRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeSession(sessionId: Long): Flow<PracticeSessionEntity?> = sessionDao.observeById(sessionId)

    fun observeAll(): Flow<List<PracticeSessionEntity>> = sessionDao.observeAll()

    fun observeCount(): Flow<Int> = sessionDao.observeCount()

    fun observeProjectUsage(): Flow<List<ProjectUsage>> = sessionDao.observeProjectUsage()

    fun observeTakes(sessionId: Long): Flow<List<RecordingSessionEntity>> = recordingDao.observeTakesOfSession(sessionId)

    suspend fun getSession(sessionId: Long): PracticeSessionEntity? = sessionDao.getById(sessionId)

    suspend fun getTakes(sessionId: Long): List<RecordingSessionEntity> = recordingDao.getTakesOfSession(sessionId)

    suspend fun startSession(projectId: Long?, pageId: Long?, targetDurationSec: Int?): Long =
        sessionDao.insert(
            PracticeSessionEntity(
                projectId = projectId,
                pageId = pageId,
                targetDurationSecSnapshot = targetDurationSec,
                startedAt = clock(),
            ),
        )

    /**
     * Menyimpan rekaman sebagai take berikutnya di [sessionId]. `sessionId` dan `takeIndex` pada
     * [take] ditimpa. Mengembalikan id baris take.
     */
    suspend fun saveTake(sessionId: Long, take: RecordingSessionEntity): Long {
        val index = TakeNumbering.next(recordingDao.maxTakeIndex(sessionId))
        return recordingDao.insert(take.copy(sessionId = sessionId, takeIndex = index))
    }

    suspend fun nextTakeNumber(sessionId: Long): Int = TakeNumbering.next(recordingDao.maxTakeIndex(sessionId))

    /** Menutup sesi. Memanggilnya lagi tidak mengubah waktu selesai yang sudah tercatat. */
    suspend fun closeSession(sessionId: Long) {
        val session = sessionDao.getById(sessionId) ?: return
        if (session.endedAt != null) return
        val lastTakeEnd = recordingDao.getTakesOfSession(sessionId).maxOfOrNull { it.endedAt }
        sessionDao.update(session.copy(endedAt = maxOf(lastTakeEnd ?: 0L, clock())))
    }

    /** Menghapus sesi beserta semua take dan berkas audionya. */
    suspend fun deleteSessionWithTakes(sessionId: Long): Boolean {
        sessionDao.getById(sessionId) ?: return false
        for (take in recordingDao.getTakesOfSession(sessionId)) {
            recordings.deleteSessionWithFiles(take.id)
        }
        return sessionDao.deleteById(sessionId) > 0
    }
}
