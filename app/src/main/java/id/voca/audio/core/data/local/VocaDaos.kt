package id.voca.audio.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PracticePresetDao {
    @Query("SELECT * FROM practice_presets ORDER BY isBuiltIn DESC, id ASC")
    fun observeAll(): Flow<List<PracticePresetEntity>>

    @Query("SELECT * FROM practice_presets WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PracticePresetEntity?

    @Query("SELECT * FROM practice_presets WHERE code = :code LIMIT 1")
    suspend fun getByCode(code: String): PracticePresetEntity?

    /**
     * Insert atau update di tempat. Tidak memakai REPLACE: REPLACE menghapus baris lama dulu sehingga
     * aksi foreign key (SET_NULL, CASCADE) pada baris anak ikut jalan. Mengembalikan id baris bila
     * baru disisipkan dan -1 bila yang terjadi update; gunakan lewat repository.
     */
    @Upsert
    suspend fun upsert(preset: PracticePresetEntity): Long

    @Query("DELETE FROM practice_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: Long): Int
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT COUNT(*) FROM projects")
    fun observeCount(): Flow<Int>

    /** Project dari sesi latihan terbaru yang masih punya project. Kosong bila belum pernah berlatih. */
    @Query(
        "SELECT * FROM projects WHERE id = " +
            "(SELECT projectId FROM practice_sessions WHERE projectId IS NOT NULL ORDER BY startedAt DESC, id DESC LIMIT 1)",
    )
    fun observeLastTrained(): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC, id DESC LIMIT 1")
    fun observeLastEdited(): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE presetId = :presetId ORDER BY updatedAt DESC, id DESC")
    fun observeByPreset(presetId: Long): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProjectEntity?

    /** Lihat catatan di [PracticePresetDao.upsert]: tanpa REPLACE supaya halaman dan rekaman project tidak ikut terhapus. */
    @Upsert
    suspend fun upsert(project: ProjectEntity): Long

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface RecordingSessionDao {
    @Query("SELECT * FROM recording_sessions ORDER BY startedAt DESC, id DESC")
    fun observeAll(): Flow<List<RecordingSessionEntity>>

    /** Rekaman yang berdiri sendiri di riwayat, yaitu yang bukan take dari sebuah sesi latihan. */
    @Query(
        "SELECT COUNT(*) FROM recording_sessions " +
            "WHERE sessionId IS NULL OR sessionId NOT IN (SELECT id FROM practice_sessions)",
    )
    fun observeStandaloneCount(): Flow<Int>

    @Query("SELECT * FROM recording_sessions WHERE mode = :mode ORDER BY startedAt DESC, id DESC")
    fun observeByMode(mode: String): Flow<List<RecordingSessionEntity>>

    @Query("SELECT * FROM recording_sessions WHERE projectId = :projectId ORDER BY startedAt DESC, id DESC")
    fun observeByProject(projectId: Long): Flow<List<RecordingSessionEntity>>

    @Query("SELECT * FROM recording_sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RecordingSessionEntity?

    @Insert
    suspend fun insert(session: RecordingSessionEntity): Long

    @Update
    suspend fun update(session: RecordingSessionEntity)

    @Query("DELETE FROM recording_sessions WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM recording_sessions WHERE sessionId = :sessionId ORDER BY takeIndex ASC, id ASC")
    suspend fun getTakesOfSession(sessionId: Long): List<RecordingSessionEntity>

    @Query("SELECT * FROM recording_sessions WHERE sessionId = :sessionId ORDER BY takeIndex ASC, id ASC")
    fun observeTakesOfSession(sessionId: Long): Flow<List<RecordingSessionEntity>>

    @Query("SELECT COALESCE(MAX(takeIndex), 0) FROM recording_sessions WHERE sessionId = :sessionId")
    suspend fun maxTakeIndex(sessionId: Long): Int

    @Query("SELECT rawAudioFileName FROM recording_sessions")
    suspend fun getAllRawAudioFileNames(): List<String>

    @Query("SELECT studioAudioFileName FROM recording_sessions WHERE studioAudioFileName IS NOT NULL")
    suspend fun getAllStudioAudioFileNames(): List<String>
}

@Dao
interface TimelineMarkerDao {
    @Query("SELECT * FROM timeline_markers WHERE sessionId = :sessionId ORDER BY timestampMs ASC, id ASC")
    fun observeBySession(sessionId: Long): Flow<List<TimelineMarkerEntity>>

    @Insert
    suspend fun insert(marker: TimelineMarkerEntity): Long

    @Insert
    suspend fun insertAll(markers: List<TimelineMarkerEntity>)

    @Query("DELETE FROM timeline_markers WHERE sessionId = :sessionId AND source = :source")
    suspend fun deleteBySessionAndSource(sessionId: Long, source: String = MarkerSource.SYSTEM.name)

    @Query("DELETE FROM timeline_markers WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface DownloadedModelDao {
    @Query("SELECT * FROM downloaded_models")
    fun observeAll(): Flow<List<DownloadedModelEntity>>

    @Query("SELECT * FROM downloaded_models WHERE modelId = :modelId LIMIT 1")
    suspend fun getById(modelId: String): DownloadedModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadedModelEntity)

    @Query("DELETE FROM downloaded_models WHERE modelId = :modelId")
    suspend fun deleteById(modelId: String)
}

@Dao
interface ProjectPageDao {
    @Query("SELECT * FROM project_pages WHERE projectId = :projectId ORDER BY position ASC, id ASC")
    fun observeByProject(projectId: Long): Flow<List<ProjectPageEntity>>

    @Query("SELECT * FROM project_pages WHERE projectId = :projectId ORDER BY position ASC, id ASC")
    suspend fun getByProject(projectId: Long): List<ProjectPageEntity>

    @Query("SELECT * FROM project_pages WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProjectPageEntity?

    @Query("SELECT COUNT(*) FROM project_pages WHERE projectId = :projectId")
    suspend fun countByProject(projectId: Long): Int

    @Insert
    suspend fun insert(page: ProjectPageEntity): Long

    @Update
    suspend fun update(page: ProjectPageEntity)

    @Update
    suspend fun updateAll(pages: List<ProjectPageEntity>)

    @Query("DELETE FROM project_pages WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface PageToolDao {
    @Query("SELECT * FROM page_tools WHERE pageId = :pageId ORDER BY slotIndex ASC, id ASC")
    fun observeByPage(pageId: Long): Flow<List<PageToolEntity>>

    @Query("SELECT * FROM page_tools WHERE pageId = :pageId ORDER BY slotIndex ASC, id ASC")
    suspend fun getByPage(pageId: Long): List<PageToolEntity>

    @Query(
        "SELECT t.* FROM page_tools t JOIN project_pages p ON p.id = t.pageId " +
            "WHERE p.projectId = :projectId ORDER BY p.position ASC, t.slotIndex ASC, t.id ASC",
    )
    suspend fun getByProject(projectId: Long): List<PageToolEntity>

    @Query("SELECT * FROM page_tools WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PageToolEntity?

    @Insert
    suspend fun insert(tool: PageToolEntity): Long

    @Update
    suspend fun update(tool: PageToolEntity)

    @Update
    suspend fun updateAll(tools: List<PageToolEntity>)

    @Query("DELETE FROM page_tools WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("UPDATE page_tools SET linkedTimerToolId = NULL WHERE linkedTimerToolId = :toolId")
    suspend fun clearLinksTo(toolId: Long)

    @Query("SELECT mediaFileName FROM page_tools WHERE mediaFileName IS NOT NULL")
    suspend fun getAllMediaFileNames(): List<String>
}

@Dao
interface PracticeSessionDao {
    @Query("SELECT * FROM practice_sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PracticeSessionEntity?

    @Query("SELECT * FROM practice_sessions WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<PracticeSessionEntity?>

    @Query("SELECT * FROM practice_sessions ORDER BY startedAt DESC, id DESC")
    fun observeAll(): Flow<List<PracticeSessionEntity>>

    @Query("SELECT COUNT(*) FROM practice_sessions")
    fun observeCount(): Flow<Int>

    /** Jumlah sesi dan waktu mulai terakhir tiap project, untuk filter dan urutan daftar Latihan. */
    @Query(
        "SELECT projectId AS projectId, COUNT(*) AS sessionCount, MAX(startedAt) AS lastStartedAt " +
            "FROM practice_sessions WHERE projectId IS NOT NULL GROUP BY projectId",
    )
    fun observeProjectUsage(): Flow<List<ProjectUsage>>

    @Insert
    suspend fun insert(session: PracticeSessionEntity): Long

    @Update
    suspend fun update(session: PracticeSessionEntity)

    @Query("DELETE FROM practice_sessions WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

/** Ringkasan pemakaian satu project dari tabel sesi latihan. */
data class ProjectUsage(
    val projectId: Long,
    val sessionCount: Int,
    val lastStartedAt: Long,
)
