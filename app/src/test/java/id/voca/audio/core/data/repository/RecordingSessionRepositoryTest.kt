package id.voca.audio.core.data.repository

import id.voca.audio.core.data.local.RecordingSessionDao
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.core.data.local.TimelineMarkerDao
import id.voca.audio.core.data.local.TimelineMarkerEntity
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecordingSessionRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeSessionDao : RecordingSessionDao {
        private val items = MutableStateFlow<List<RecordingSessionEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<RecordingSessionEntity>> = items
        override fun observeByMode(mode: String): Flow<List<RecordingSessionEntity>> =
            items.map { list -> list.filter { it.mode == mode } }
        override fun observeByProject(projectId: Long): Flow<List<RecordingSessionEntity>> =
            items.map { list -> list.filter { it.projectId == projectId } }
        override suspend fun getById(id: Long): RecordingSessionEntity? =
            items.value.firstOrNull { it.id == id }
        override suspend fun insert(session: RecordingSessionEntity): Long {
            val id = nextId++
            items.value = items.value + session.copy(id = id)
            return id
        }
        override suspend fun update(session: RecordingSessionEntity) {
            items.value = items.value.map { if (it.id == session.id) session else it }
        }
        override suspend fun deleteById(id: Long): Int {
            val before = items.value.size
            items.value = items.value.filterNot { it.id == id }
            return before - items.value.size
        }
        override suspend fun getAllRawAudioFileNames(): List<String> =
            items.value.map { it.rawAudioFileName }
        override suspend fun getAllStudioAudioFileNames(): List<String> =
            items.value.mapNotNull { it.studioAudioFileName }
    }

    private class FakeMarkerDao : TimelineMarkerDao {
        private val items = MutableStateFlow<List<TimelineMarkerEntity>>(emptyList())
        private var nextId = 1L

        override fun observeBySession(sessionId: Long): Flow<List<TimelineMarkerEntity>> =
            items.map { list -> list.filter { it.sessionId == sessionId } }
        override suspend fun insert(marker: TimelineMarkerEntity): Long {
            val id = nextId++
            items.value = items.value + marker.copy(id = id)
            return id
        }
        override suspend fun insertAll(markers: List<TimelineMarkerEntity>) {
            markers.forEach { insert(it) }
        }
        override suspend fun deleteBySessionAndSource(sessionId: Long, source: String) {
            items.value = items.value.filterNot { it.sessionId == sessionId && it.source == source }
        }
        override suspend fun deleteById(id: Long): Int {
            val before = items.value.size
            items.value = items.value.filterNot { it.id == id }
            return before - items.value.size
        }
    }

    @Test
    fun deleteSessionWithFilesRemovesDbRowAndBothWavFiles() = runTest {
        val fileManager = AudioFileManager(tempFolder.newFolder("files"))
        val sessionDao = FakeSessionDao()
        val repo = RecordingSessionRepository(sessionDao, FakeMarkerDao(), fileManager)

        val rawFile = fileManager.resolveRecordingFile("voca_1_raw.wav").apply { writeBytes(byteArrayOf(1, 2)) }
        val studioFile = fileManager.resolveRecordingFile("voca_1_studio.wav").apply { writeBytes(byteArrayOf(3, 4)) }

        val id = repo.insertSession(
            RecordingSessionEntity(
                projectId = null,
                mode = SessionMode.STUDIO_RECORD.name,
                title = "Tes Studio",
                rawAudioFileName = rawFile.name,
                studioAudioFileName = studioFile.name,
                recordedAudioDurationMs = 2_000L,
                startedAt = 100L,
                endedAt = 2_100L,
            ),
        )

        assertTrue(repo.deleteSessionWithFiles(id))
        assertFalse(rawFile.exists())
        assertFalse(studioFile.exists())
        assertEquals(null, repo.getById(id))
    }

    @Test
    fun cleanupOrphanRecordingFilesPreservesKnownAndActiveFiles() = runTest {
        val fileManager = AudioFileManager(tempFolder.newFolder("files"))
        val sessionDao = FakeSessionDao()
        val repo = RecordingSessionRepository(sessionDao, FakeMarkerDao(), fileManager)

        val knownFile = fileManager.resolveRecordingFile("voca_known_raw.wav").apply { writeBytes(byteArrayOf(1)) }
        val activeFile = fileManager.resolveRecordingFile("voca_active_raw.wav").apply { writeBytes(byteArrayOf(2)) }
        val orphanFile = fileManager.resolveRecordingFile("voca_orphan_raw.wav").apply { writeBytes(byteArrayOf(3)) }

        repo.insertSession(
            RecordingSessionEntity(
                projectId = null,
                mode = SessionMode.PRACTICE.name,
                title = "Sesi Known",
                rawAudioFileName = knownFile.name,
                recordedAudioDurationMs = 2_000L,
                startedAt = 10L,
                endedAt = 2_010L,
            ),
        )

        val deletedCount = repo.cleanupOrphanRecordingFiles(activeRecordingFileName = activeFile.name)
        assertEquals(1, deletedCount)
        assertTrue(knownFile.exists())
        assertTrue(activeFile.exists())
        assertFalse(orphanFile.exists())
    }
}
