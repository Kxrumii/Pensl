package id.voca.audio.core.data.storage

import id.voca.audio.core.audio.AudioLeases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AudioFileManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun fileNamingAndCanonicalResolutionStayInsidePrivateDirectory() {
        val manager = AudioFileManager(tempFolder.newFolder("files"))
        val rawName = manager.createNewRawRecordingFileName()
        assertTrue(rawName.startsWith("voca_"))
        assertTrue(rawName.endsWith("_raw.wav"))

        val resolved = manager.resolveRecordingFile(rawName)
        assertEquals(manager.recordingsDir.canonicalPath, resolved.parentFile?.canonicalPath)
    }

    @Test(expected = IllegalArgumentException::class)
    fun pathTraversalIsRejected() {
        val manager = AudioFileManager(tempFolder.newFolder("files"))
        manager.resolveRecordingFile("../secrets.wav")
    }

    @Test
    fun orphanDetectionAndSafeDeletionOnlyRemoveUnknownOrTargetFiles() {
        val manager = AudioFileManager(tempFolder.newFolder("files"))
        val knownFile = manager.resolveRecordingFile("voca_known_raw.wav").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val orphanFile = manager.resolveRecordingFile("voca_orphan_raw.wav").apply { writeBytes(byteArrayOf(4, 5, 6, 7)) }
        File(manager.recordingsDir, "notes.txt").writeText("ignored")

        assertEquals(7L, manager.computeRecordingsStorageBytes() - "ignored".length)
        val orphans = manager.findOrphanRecordingFiles(setOf(knownFile.name))
        assertEquals(listOf(orphanFile), orphans)

        assertTrue(manager.deleteRecordingFileSafely(orphanFile.name))
        assertFalse(orphanFile.exists())
        assertTrue(knownFile.exists())
    }

    @Test
    fun processing_cache_covers_noise_reduction_and_decoded_audio() {
        val cacheDir = tempFolder.newFolder("cache")
        val manager = AudioFileManager(tempFolder.newFolder("files"), cacheDir)
        listOf("nr/nr-1.fxpc", "pcm/a.wav.fxpc", "lain.bin").forEach { name ->
            java.io.File(cacheDir, name).apply { parentFile!!.mkdirs() }.writeBytes(ByteArray(100))
        }
        val legacy = File(manager.recordingsDir, "a_denoised.f32").apply { writeBytes(ByteArray(100)) }

        org.junit.Assert.assertEquals(200L, manager.computeProcessingCacheBytes())
        org.junit.Assert.assertEquals(200L, manager.deleteProcessingCache())
        org.junit.Assert.assertEquals(0L, manager.computeProcessingCacheBytes())
        org.junit.Assert.assertTrue(java.io.File(cacheDir, "lain.bin").exists())
        assertTrue(legacy.exists())
    }

    @Test
    fun cache_clear_keeps_active_pcm_and_nr_until_their_source_is_released() {
        val cacheDir = tempFolder.newFolder("cache")
        val manager = AudioFileManager(tempFolder.newFolder("files"), cacheDir)
        val source = manager.resolveRecordingFile("source_raw.wav")
        val pcm = File(cacheDir, "pcm/${source.name}.fxpc").apply {
            parentFile!!.mkdirs()
            writeText("PCM")
        }
        val nr = File(cacheDir, "nr/nr-${pcm.name}-hash.fxpc").apply {
            parentFile!!.mkdirs()
            writeText("NR")
        }
        AudioLeases.acquire(source).use {
            assertEquals(0L, manager.deleteProcessingCache())
            assertTrue(pcm.exists())
            assertTrue(nr.exists())
        }
        assertEquals(5L, manager.deleteProcessingCache())
        assertFalse(pcm.exists())
        assertFalse(nr.exists())
    }

    @Test
    fun interrupted_cache_files_are_removed_but_fresh_ones_stay() {
        val cacheDir = tempFolder.newFolder("cache")
        val manager = AudioFileManager(tempFolder.newFolder("files"), cacheDir)
        fun file(path: String, modified: Long) = File(cacheDir, path).apply {
            parentFile!!.mkdirs()
            writeText("x")
            setLastModified(modified)
        }
        val leftovers = listOf(
            file("import-1.part", 1_000_000),
            file("pcm/a_raw.wav.fxpc.tmp", 1_000_000),
            file("pcm/autolevel-1.wav", 1_000_000),
            file("pcm/autolevel-2.wav.part", 1_000_000),
            file("nr/nr-x.fxpc.tmp", 1_000_000),
            file("nr/autolevel-3.wav", 1_000_000),
        )
        val kept = listOf(
            file("import-2.part", 9_000_000),
            file("pcm/a_raw.wav.fxpc", 1_000_000),
            file("nr/nr-x.fxpc", 1_000_000),
        )

        manager.deleteInterruptedCacheFiles(startedBefore = 5_000_000)

        assertEquals(emptyList<File>(), leftovers.filter { it.exists() })
        assertEquals(kept, kept.filter { it.exists() })
    }
}
