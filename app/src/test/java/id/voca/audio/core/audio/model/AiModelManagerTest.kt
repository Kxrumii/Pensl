package id.voca.audio.core.audio.model

import android.content.ContextWrapper
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.data.local.DownloadedModelDao
import id.voca.audio.core.data.local.DownloadedModelEntity
import id.voca.audio.core.data.local.ModelDownloadStatus
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AiModelManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeDownloadedModelDao : DownloadedModelDao {
        private val items = MutableStateFlow<List<DownloadedModelEntity>>(emptyList())

        override fun observeAll(): Flow<List<DownloadedModelEntity>> = items

        override suspend fun getById(modelId: String): DownloadedModelEntity? =
            items.value.firstOrNull { it.modelId == modelId }

        override suspend fun upsert(entity: DownloadedModelEntity) {
            items.value = items.value.filterNot { it.modelId == entity.modelId } + entity
        }

        override suspend fun deleteById(modelId: String) {
            items.value = items.value.filterNot { it.modelId == modelId }
        }
    }

    @Test
    fun syncWithDiskAndDeleteModelTrackFilePresence() = runTest {
        val fileManager = AudioFileManager(tempFolder.newFolder("files"))
        val dao = FakeDownloadedModelDao()
        val manager = AiModelManager(
            context = ContextWrapper(null),
            modelDao = dao,
            audioFileManager = fileManager,
            deviceCapabilityChecker = DeviceCapabilityChecker(),
            scope = TestScope(testScheduler),
        )

        val gtcrnFile = fileManager.resolveModelFile(DenoiserModel.GTCRN_SIMPLE.fileName)
        gtcrnFile.writeBytes(byteArrayOf(10, 20, 30, 40))

        manager.syncWithDisk()
        val states = manager.observeModels().first()
        val gtcrnState = states.first { it.spec.model == DenoiserModel.GTCRN_SIMPLE }
        val mf2State = states.first { it.spec.model == DenoiserModel.MF2_48K_INT8 }

        assertEquals(ModelDownloadStatus.READY, gtcrnState.status)
        assertEquals(4L, gtcrnState.actualSizeBytes)
        assertEquals(ModelDownloadStatus.NOT_DOWNLOADED, mf2State.status)

        assertTrue(manager.deleteModel(DenoiserModel.GTCRN_SIMPLE))
        assertFalse(gtcrnFile.exists())
        val afterDelete = manager.observeModels().first().first { it.spec.model == DenoiserModel.GTCRN_SIMPLE }
        assertEquals(ModelDownloadStatus.NOT_DOWNLOADED, afterDelete.status)
    }

    @Test
    fun computeSha256MatchesStandardDigest() = runTest {
        val fileManager = AudioFileManager(tempFolder.newFolder("files"))
        val manager = AiModelManager(
            context = ContextWrapper(null),
            modelDao = FakeDownloadedModelDao(),
            audioFileManager = fileManager,
            deviceCapabilityChecker = DeviceCapabilityChecker(),
            scope = TestScope(testScheduler),
        )
        val sample = tempFolder.newFile("sample.bin").apply { writeText("voca-audio") }
        // sha256("voca-audio")
        val actual = manager.computeSha256(sample)
        assertEquals(64, actual.length)
        assertEquals("5e78720a07d03efbc5b9f4b2505ac3d7c8125c192056cd2f7f567bbac1ca6079", actual)
    }
}
