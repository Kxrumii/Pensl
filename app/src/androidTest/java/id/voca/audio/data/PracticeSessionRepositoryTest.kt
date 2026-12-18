package id.voca.audio.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.VocaDatabase
import id.voca.audio.core.data.repository.PracticeSessionRepository
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PracticeSessionRepositoryTest {
    private lateinit var db: VocaDatabase
    private lateinit var files: AudioFileManager
    private lateinit var repo: PracticeSessionRepository
    private var now = 1_000L
    private var projectId = 0L

    @Before
    fun setUp() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaDatabase::class.java).allowMainThreadQueries().build()
        files = AudioFileManager(context)
        val recordings = RecordingSessionRepository(db.recordingSessionDao(), db.timelineMarkerDao(), files)
        repo = PracticeSessionRepository(db.practiceSessionDao(), db.recordingSessionDao(), recordings) { now }
        projectId = db.projectDao().upsert(
            ProjectEntity(presetId = null, title = "P", targetDurationSec = 300, createdAt = 1, updatedAt = 1),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun take(file: String, endedAt: Long = 2_000L) = RecordingSessionEntity(
        projectId = projectId, mode = "PRACTICE", title = "", rawAudioFileName = file,
        recordedAudioDurationMs = 3_000, startedAt = 1_500, endedAt = endedAt,
    )

    @Test
    fun takesGetIncreasingIndexesWithinASession() = runBlocking<Unit> {
        val s1 = repo.startSession(projectId, null, 300)
        val s2 = repo.startSession(projectId, null, 300)
        assertEquals(1, repo.nextTakeNumber(s1))

        repo.saveTake(s1, take("voca_a_raw.wav"))
        repo.saveTake(s1, take("voca_b_raw.wav"))
        repo.saveTake(s2, take("voca_c_raw.wav"))

        assertEquals(listOf(1, 2), repo.getTakes(s1).map { it.takeIndex })
        assertEquals(listOf(1), repo.getTakes(s2).map { it.takeIndex })
        assertEquals(3, repo.nextTakeNumber(s1))
        assertTrue(repo.getTakes(s1).all { it.sessionId == s1 })
    }

    @Test
    fun closeSessionIsIdempotentAndNotBeforeLastTake() = runBlocking<Unit> {
        val s = repo.startSession(projectId, null, null)
        repo.saveTake(s, take("voca_d_raw.wav", endedAt = 9_000))
        now = 3_000
        repo.closeSession(s)
        assertEquals(9_000L, repo.getSession(s)!!.endedAt) // tidak lebih awal dari take terakhir
        now = 50_000
        repo.closeSession(s)
        assertEquals(9_000L, repo.getSession(s)!!.endedAt)
    }

    @Test
    fun sessionWithoutTakesIsKeptAndCanBeClosed() = runBlocking<Unit> {
        val s = repo.startSession(projectId, null, 120)
        assertTrue(repo.getTakes(s).isEmpty())
        now = 8_000
        repo.closeSession(s)
        assertEquals(8_000L, repo.getSession(s)!!.endedAt)
        assertEquals(120, repo.getSession(s)!!.targetDurationSecSnapshot)
    }

    @Test
    fun deletingSessionDeletesTakesAndAudioFiles() = runBlocking<Unit> {
        val s = repo.startSession(projectId, null, null)
        val file = files.resolveRecordingFile("voca_e_raw.wav").apply { writeText("riff") }
        val takeId = repo.saveTake(s, take(file.name))

        assertTrue(repo.deleteSessionWithTakes(s))
        assertFalse(file.exists())
        assertNull(db.recordingSessionDao().getById(takeId))
        assertNull(repo.getSession(s))
        assertFalse(repo.deleteSessionWithTakes(s))
    }

    @Test
    fun deletingProjectKeepsSessionsAndTakesWithNullProject() = runBlocking<Unit> {
        val s = repo.startSession(projectId, null, null)
        val takeId = repo.saveTake(s, take("voca_f_raw.wav"))
        db.projectDao().deleteById(projectId)
        assertNull(repo.getSession(s)!!.projectId)
        assertNotNull(db.recordingSessionDao().getById(takeId))
    }
}
