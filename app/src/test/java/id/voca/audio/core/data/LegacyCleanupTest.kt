package id.voca.audio.core.data

import id.voca.audio.core.data.local.AssetOrigin
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.dsp.WavCodec
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LegacyCleanupTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var root: File
    private lateinit var files: AudioFileManager
    private val dao = FakeLibraryDao()

    @Before
    fun setUp() {
        root = tmp.newFolder("files")
        files = AudioFileManager(root)
    }

    private fun recording(name: String) = File(files.recordingsDir, name).apply { writeBytes(byteArrayOf(1)) }

    private fun cleanup() = LegacyCleanup(dao, files, root)

    @Test
    fun cleanup_deletes_only_listed_files_and_references() = runTest {
        val raw = recording("a_raw.wav")
        val studio = recording("a_studio.wav")
        val reference = File(root, "references/naskah.pdf").apply {
            parentFile!!.mkdirs()
            writeBytes(byteArrayOf(1))
        }
        dao.pending += "a_studio.wav"

        cleanup().run(confirmed = true)

        assertTrue(raw.exists())
        assertFalse(studio.exists())
        assertFalse(reference.parentFile!!.exists())
        assertTrue(dao.pending.isEmpty())
    }

    @Test
    fun cleanup_resumes_after_interruption() = runTest {
        // Berkas sudah terhapus, barisnya belum: proses mati di antara keduanya.
        dao.pending += "hilang_studio.wav"

        cleanup().run()

        assertTrue(dao.pending.isEmpty())
    }

    @Test
    fun cleanup_ignores_path_traversal() = runTest {
        val outside = File(root, "x").apply { writeBytes(byteArrayOf(1)) }
        dao.pending += "../x"

        cleanup().run()

        assertTrue(outside.exists())
        assertTrue(dao.pending.isEmpty())
    }

    @Test
    fun cleanup_removes_v1_processing_leftovers_but_keeps_referenced_audio() = runTest {
        val leftovers = listOf("a_denoised.f32", "a_denoised.f32.tmp", "a_denoised.wav", "a_studio.wav", "a_studio.wav.tmp")
            .map(::recording)
        // Berkas sisa yang di v1 pernah dipulihkan jadi rekaman tidak boleh hilang.
        val revived = File(files.recordingsDir, "b_denoised.wav")
        WavCodec.writeMono16Bit(revived, FloatArray(48_000), 48_000)
        ProjectRepository(dao, files).create(AssetOrigin.RECORDING, revived.name, 48_000, 1, 2_000, "")

        cleanup().run(confirmed = true)

        leftovers.forEach { assertFalse(it.name, it.exists()) }
        assertTrue(revived.exists())
    }

    @Test
    fun cleanup_never_deletes_audio_that_a_project_uses() = runTest {
        val raw = recording("a_raw.wav")
        ProjectRepository(dao, files).create(AssetOrigin.RECORDING, raw.name, 48_000, 1, 2_000, "")
        dao.pending += raw.name

        cleanup().run()

        assertTrue(raw.exists())
        assertEquals(emptySet<String>(), dao.pending)
    }

    @Test
    fun cleanup_keeps_the_queue_row_when_a_file_cannot_be_deleted() = runTest {
        // Folder berisi tidak bisa dihapus dengan File.delete().
        File(files.recordingsDir, "macet_studio.wav/isi").apply {
            parentFile!!.mkdirs()
            writeBytes(byteArrayOf(1))
        }
        dao.pending += "macet_studio.wav"

        cleanup().run()

        assertEquals(setOf("macet_studio.wav"), dao.pending)
    }

    @Test
    fun startup_preserves_migration_files_and_only_retries_project_deletes() = runTest {
        val studio = recording("a_studio.wav")
        val otherStudio = recording("arbitrary_name.wav")
        val denoised = recording("a_denoised.f32")
        val deletedProject = recording("deleted_raw.wav")
        val references = File(root, "references").apply { mkdir() }
        File(references, "naskah.pdf").writeText("lampiran")
        dao.protectedPending += otherStudio.name
        dao.pending += deletedProject.name

        cleanup().run()

        assertTrue(studio.exists())
        assertTrue(otherStudio.exists())
        assertTrue(denoised.exists())
        assertTrue(references.exists())
        assertFalse(deletedProject.exists())
    }

    @Test
    fun confirmation_covers_only_the_inventory_the_user_reviewed() = runTest {
        val studio = recording("a_studio.wav")
        val pending = recording("other.wav")
        dao.protectedPending += pending.name
        val reference = File(root, "references/notes.pdf").apply {
            parentFile!!.mkdirs()
            writeText("lampiran")
        }
        val service = cleanup()
        val inventory = service.inventory()
        assertEquals(listOf(studio.name, pending.name), inventory.audioFiles)
        assertEquals(listOf(reference.name), inventory.referenceFiles)

        val newer = recording("b_studio.wav")
        assertFalse(service.run(confirmed = true, reviewed = inventory))

        assertTrue(studio.exists())
        assertTrue(pending.exists())
        assertTrue(reference.exists())
        assertTrue(newer.exists())
    }

    @Test
    fun confirmed_cleanup_waits_until_the_source_is_available() = runTest {
        val studio = recording("a_studio.wav")
        val source = File(files.recordingsDir, "a_raw.wav")
        val references = File(root, "references").apply { mkdir() }
        ProjectRepository(dao, files).create(AssetOrigin.RECORDING, source.name, 48_000, 1, 2_000, "")
        dao.protectedPending += studio.name

        assertFalse(cleanup().run(confirmed = true))
        assertTrue(studio.exists())
        assertTrue(references.exists())
        assertEquals(setOf(studio.name), dao.protectedPending)

        WavCodec.writeMono16Bit(source, FloatArray(96_000), 48_000)
        val original = source.readBytes()
        assertTrue(cleanup().run(confirmed = true))
        assertTrue(cleanup().run(confirmed = true))
        assertFalse(studio.exists())
        assertFalse(references.exists())
        org.junit.Assert.assertArrayEquals(original, source.readBytes())
    }
}
