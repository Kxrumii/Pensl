package id.voca.audio.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PracticePresetDao {
    @Query("SELECT * FROM practice_presets ORDER BY isBuiltIn DESC, id ASC")
    fun observeAll(): Flow<List<PracticePresetEntity>>

    @Query("SELECT * FROM practice_presets WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PracticePresetEntity?

    @Query("SELECT * FROM practice_presets WHERE code = :code LIMIT 1")
    suspend fun getByCode(code: String): PracticePresetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preset: PracticePresetEntity): Long

    @Query("DELETE FROM practice_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: Long): Int
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE presetId = :presetId ORDER BY updatedAt DESC, id DESC")
    fun observeByPreset(presetId: Long): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity): Long

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface RecordingSessionDao {
    @Query("SELECT * FROM recording_sessions ORDER BY startedAt DESC, id DESC")
    fun observeAll(): Flow<List<RecordingSessionEntity>>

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
