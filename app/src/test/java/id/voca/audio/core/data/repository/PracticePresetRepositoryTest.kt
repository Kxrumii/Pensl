package id.voca.audio.core.data.repository

import id.voca.audio.core.data.local.BuiltInPresets
import id.voca.audio.core.data.local.PracticePresetDao
import id.voca.audio.core.data.local.PracticePresetEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticePresetRepositoryTest {

    private class FakePracticePresetDao : PracticePresetDao {
        private val items = MutableStateFlow<List<PracticePresetEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<PracticePresetEntity>> =
            items.map { list -> list.sortedWith(compareByDescending<PracticePresetEntity> { it.isBuiltIn }.thenBy { it.id }) }

        override suspend fun getById(id: Long): PracticePresetEntity? =
            items.value.firstOrNull { it.id == id }

        override suspend fun getByCode(code: String): PracticePresetEntity? =
            items.value.firstOrNull { it.code == code }

        override suspend fun upsert(preset: PracticePresetEntity): Long {
            val assignedId = if (preset.id > 0L) preset.id else nextId++
            val saved = preset.copy(id = assignedId)
            items.value = items.value.filterNot { it.id == assignedId || it.code == saved.code } + saved
            return assignedId
        }

        override suspend fun deleteCustomById(id: Long): Int {
            val before = items.value.size
            items.value = items.value.filterNot { it.id == id && !it.isBuiltIn }
            return before - items.value.size
        }
    }

    @Test
    fun seedingBuiltInPresetsIsIdempotent() = runTest {
        val dao = FakePracticePresetDao()
        val repo = PracticePresetRepository(dao)

        repo.ensureBuiltInPresetsSeeded()
        repo.ensureBuiltInPresetsSeeded()

        val all = repo.observeAll().first()
        assertEquals(3, all.size)
        assertEquals(
            setOf(
                BuiltInPresets.CODE_PRESENTATION,
                BuiltInPresets.CODE_VOICE_ACTING,
                BuiltInPresets.CODE_SINGING,
            ),
            all.map { it.code }.toSet(),
        )
    }

    @Test
    fun customPresetCanBeSavedAndDeletedWhileBuiltInIsProtected() = runTest {
        val dao = FakePracticePresetDao()
        val repo = PracticePresetRepository(dao)
        repo.ensureBuiltInPresetsSeeded()

        val builtIn = repo.observeAll().first().first()
        assertFalse(repo.deleteCustomPreset(builtIn.id))

        val customId = repo.saveCustomPreset(
            name = "Latihan Pidato",
            description = "Fokus timer & teks",
            enableTimer = true,
            enableText = true,
            enableReference = false,
            enableRecordWhilePractice = true,
            defaultTargetDurationSec = 180,
        )
        assertTrue(customId > 0L)
        assertEquals(4, repo.observeAll().first().size)

        assertTrue(repo.deleteCustomPreset(customId))
        assertEquals(3, repo.observeAll().first().size)
    }
}
