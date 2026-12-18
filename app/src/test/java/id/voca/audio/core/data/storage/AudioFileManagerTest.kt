package id.voca.audio.core.data.storage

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

        val studioName = manager.deriveStudioFileName(rawName)
        assertTrue(studioName.endsWith("_studio.wav"))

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
    fun referenceFileNamingSanitizesExtensionAndDeletesSafely() {
        val manager = AudioFileManager(tempFolder.newFolder("files"))
        val refName = manager.createReferenceFileName("../PDF!")
        assertTrue(refName.startsWith("ref_"))
        assertTrue(refName.endsWith(".pdf"))

        val refFile = manager.resolveReferenceFile(refName).apply { writeBytes(byteArrayOf(1, 2, 3)) }
        assertEquals(manager.referencesDir.canonicalPath, refFile.parentFile?.canonicalPath)
        assertTrue(manager.deleteReferenceFileSafely(refName))
        assertFalse(refFile.exists())
    }
}
