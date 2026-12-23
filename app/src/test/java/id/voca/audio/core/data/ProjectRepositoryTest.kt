package id.voca.audio.core.data

import id.voca.audio.core.data.local.AssetOrigin
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.dsp.WavCodec
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProjectRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var files: AudioFileManager
    private val dao = FakeLibraryDao()
    private var now = 1_000L
    private lateinit var repository: ProjectRepository

    @Before
    fun setUp() {
        files = AudioFileManager(tmp.newFolder("files"))
        repository = ProjectRepository(dao, files) { now }
    }

    private fun recording(name: String, seconds: Int = 2) = File(files.recordingsDir, name).apply {
        WavCodec.writeMono16Bit(this, FloatArray(48_000 * seconds), 48_000)
    }

    private suspend fun create(name: String) =
        repository.create(AssetOrigin.RECORDING, name, 48_000, 1, 2_000, "Judul")

    @Test
    fun create_starts_with_the_original_preset() = runTest {
        val id = create(recording("a_raw.wav").name)

        val item = repository.get(id)!!

        assertEquals("asli", item.presetId)
        assertFalse(item.nrEnabled)
        assertEquals("a_raw.wav", item.asset.fileName)
        assertEquals("RECORDING", item.asset.origin)
    }

    @Test
    fun rename_and_set_effect_keep_the_audio() = runTest {
        val id = create(recording("a_raw.wav").name)
        now = 5_000L

        repository.rename(id, "Baru")
        repository.setEffect(id, "pendar", nrEnabled = true)

        val item = repository.get(id)!!
        assertEquals("Baru", item.title)
        assertEquals("pendar", item.presetId)
        assertTrue(item.nrEnabled)
        assertEquals(5_000L, dao.projects.getValue(id).updatedAt)
    }

    @Test
    fun delete_keeps_shared_audio_until_last_project() = runTest {
        val file = recording("a_raw.wav")
        val first = create(file.name)
        val second = repository.duplicate(first)

        repository.delete(first)

        assertNull(repository.get(first))
        assertTrue(file.exists())

        repository.delete(second)

        assertFalse(file.exists())
        assertTrue(dao.assets.isEmpty())
        assertTrue(dao.pending.isEmpty())
    }

    @Test
    fun orphan_recovery_adds_unknown_recordings_once() = runTest {
        recording("lama_raw.wav")
        create("lama_raw.wav")
        recording("terputus_raw.wav")
        val short = recording("pendek_raw.wav", seconds = 0)

        val result = repository.recoverOrphans { emptySet() }
        val again = repository.recoverOrphans { emptySet() }

        assertEquals(1, result.recoveredCount)
        assertEquals(1, result.deletedCount)
        assertEquals(0, again.recoveredCount)
        assertFalse(short.exists())
        assertEquals(listOf("lama_raw.wav", "terputus_raw.wav"), dao.assets.values.map { it.fileName })
    }

    @Test
    fun orphan_recovery_never_revives_pending_deletes() = runTest {
        val studio = recording("a_studio.wav")
        val cache = recording("a_denoised.wav")
        val busy = recording("sedang_raw.wav")
        dao.pending += studio.name

        val result = repository.recoverOrphans { setOf(busy.name) }

        assertEquals(0, result.recoveredCount)
        assertTrue(dao.assets.isEmpty())
        assertTrue(studio.exists())
        assertTrue(cache.exists())
        assertTrue(busy.exists())
    }

    @Test
    fun recovery_run_twice_at_once_registers_each_file_once() = runTest {
        recording("terputus_raw.wav")

        val first = async { repository.recoverOrphans { emptySet() } }
        val second = async { repository.recoverOrphans { emptySet() } }

        assertEquals(1, first.await().recoveredCount + second.await().recoveredCount)
        assertEquals(1, dao.assets.size)
    }

    @Test
    fun recovery_skips_a_file_it_cannot_record_and_keeps_going() = runTest {
        val failing = recording("a_raw.wav")
        recording("b_raw.wav")
        dao.failingFileName = failing.name

        val result = repository.recoverOrphans { emptySet() }

        assertEquals(1, result.recoveredCount)
        assertEquals(listOf("b_raw.wav"), dao.assets.values.map { it.fileName })
        assertTrue(failing.exists())
    }

    @Test
    fun recovery_asks_for_files_in_use_after_listing_them() = runTest {
        val started = File(files.recordingsDir, "baru_raw.wav")

        // Perekaman dimulai tepat sesudah daftar berkas terpakai diminta: berkasnya baru berisi sebagian header.
        repository.recoverOrphans {
            started.writeBytes(ByteArray(10))
            emptySet()
        }

        assertTrue(started.exists())
    }

    @Test
    fun deleting_the_last_project_of_a_recording_removes_its_decoded_audio() = runTest {
        val cacheDir = tmp.newFolder("cache")
        val files = AudioFileManager(tmp.newFolder("files2"), cacheDir)
        val repository = ProjectRepository(FakeLibraryDao(), files) { 1_000L }
        files.resolveRecordingFile("a_raw.wav").writeText("x")
        val caches = listOf("pcm/a_raw.wav.fxpc", "nr/nr-a_raw.wav.fxpc-0123.fxpc").map { path ->
            File(cacheDir, path).apply {
                parentFile!!.mkdirs()
                writeText("x")
            }
        }
        val other = File(cacheDir, "pcm/b_raw.wav.fxpc").apply { writeText("x") }
        val first = repository.create(AssetOrigin.RECORDING, "a_raw.wav", 48_000, 1, 10_000, "")
        val copy = repository.duplicate(first)

        repository.delete(first)
        assertEquals(caches, caches.filter { it.exists() })

        repository.delete(copy)
        assertEquals(emptyList<File>(), caches.filter { it.exists() })
        assertTrue(other.exists())
    }
}
