package id.voca.audio.core.data.repository

import id.voca.audio.core.data.local.RecordingSessionDao
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.core.data.local.TimelineMarkerDao
import id.voca.audio.core.data.local.TimelineMarkerEntity
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.domain.model.AnalysisStatus
import id.voca.dsp.WavCodec
import id.voca.dsp.WavHeader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream

class RecordingSessionRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeSessionDao : RecordingSessionDao {
        private val items = MutableStateFlow<List<RecordingSessionEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<RecordingSessionEntity>> = items
        override fun observeStandaloneCount(): Flow<Int> =
            items.map { list -> list.count { it.sessionId == null } }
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
        override suspend fun getTakesOfSession(sessionId: Long): List<RecordingSessionEntity> =
            items.value.filter { it.sessionId == sessionId }.sortedWith(compareBy({ it.takeIndex }, { it.id }))
        override fun observeTakesOfSession(sessionId: Long): Flow<List<RecordingSessionEntity>> =
            items.map { list -> list.filter { it.sessionId == sessionId }.sortedWith(compareBy({ it.takeIndex }, { it.id })) }
        override suspend fun maxTakeIndex(sessionId: Long): Int =
            items.value.filter { it.sessionId == sessionId }.maxOfOrNull { it.takeIndex ?: 0 } ?: 0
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

    private fun writeUnfinalizedWav(file: File, sampleRate: Int, pcmBytes: Int) {
        FileOutputStream(file).use { out ->
            WavHeader.writePlaceholder(out, sampleRate = sampleRate, channels = 1)
            out.write(ByteArray(pcmBytes) { (it % 90).toByte() })
        }
    }

    @Test
    fun recoverOrphanRecordingsRestoresLongWavDeletesShortAndKeepsUnknown() = runTest {
        val fileManager = AudioFileManager(tempFolder.newFolder("files"))
        val sessionDao = FakeSessionDao()
        val repo = RecordingSessionRepository(sessionDao, FakeMarkerDao(), fileManager)

        val knownFile = fileManager.resolveRecordingFile("voca_known_raw.wav").apply { writeBytes(byteArrayOf(1)) }
        val activeFile = fileManager.resolveRecordingFile("voca_active_raw.wav").apply { writeBytes(byteArrayOf(2)) }
        val longOrphan = fileManager.resolveRecordingFile("voca_long_raw.wav")
        writeUnfinalizedWav(longOrphan, sampleRate = 48_000, pcmBytes = 48_000 * 2 * 3) // 3 detik
        val shortOrphan = fileManager.resolveRecordingFile("voca_short_raw.wav")
        writeUnfinalizedWav(shortOrphan, sampleRate = 48_000, pcmBytes = 48_000) // 0,5 detik
        val stubOrphan = fileManager.resolveRecordingFile("voca_stub_raw.wav").apply { writeBytes(byteArrayOf(3)) }
        val unknownOrphan = fileManager.resolveRecordingFile("voca_unknown_raw.wav").apply { writeBytes(ByteArray(500) { 9 }) }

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

        val result = repo.recoverOrphanRecordings(excludedFileNames = setOf(activeFile.name))

        assertEquals(1, result.recoveredCount)
        assertEquals(2, result.deletedCount)
        assertEquals(1, result.skippedCount)

        assertTrue(knownFile.exists())
        assertTrue(activeFile.exists())
        assertTrue(longOrphan.exists())
        assertFalse(shortOrphan.exists())
        assertFalse(stubOrphan.exists())
        assertTrue(unknownOrphan.exists())

        val session = repo.getById(result.recoveredSessionIds.single())!!
        assertEquals(longOrphan.name, session.rawAudioFileName)
        assertEquals(SessionMode.PRACTICE.name, session.mode)
        assertEquals(null, session.projectId)
        assertEquals(48_000, session.sampleRateHz)
        assertEquals(3_000L, session.recordedAudioDurationMs)
        assertEquals(AnalysisStatus.PENDING.name, session.analysisStatus)
        assertEquals("", session.title)
        assertEquals(session.endedAt - 3_000L, session.startedAt)

        // Header sudah diperbaiki sehingga WAV dapat dibaca.
        assertEquals(48_000 * 3, WavCodec.readMono16Bit(longOrphan).samples.size)
    }

    @Test
    fun recoverOrphanRecordingsIsIdempotent() = runTest {
        val fileManager = AudioFileManager(tempFolder.newFolder("files"))
        val repo = RecordingSessionRepository(FakeSessionDao(), FakeMarkerDao(), fileManager)
        writeUnfinalizedWav(fileManager.resolveRecordingFile("voca_a_raw.wav"), 48_000, 48_000 * 2 * 2)

        val first = repo.recoverOrphanRecordings()
        val second = repo.recoverOrphanRecordings()

        assertEquals(1, first.recoveredCount)
        assertEquals(0, second.recoveredCount)
        assertEquals(0, second.deletedCount)
        assertEquals(1, repo.observeAll().first().size)
    }
}
