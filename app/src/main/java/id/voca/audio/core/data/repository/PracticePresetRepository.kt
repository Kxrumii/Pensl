package id.voca.audio.core.data.repository

import id.voca.audio.core.data.local.BuiltInPresets
import id.voca.audio.core.data.local.PracticePresetDao
import id.voca.audio.core.data.local.PracticePresetEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class PracticePresetRepository(
    private val presetDao: PracticePresetDao,
) {
    fun observeAll(): Flow<List<PracticePresetEntity>> = presetDao.observeAll()

    suspend fun getById(id: Long): PracticePresetEntity? = presetDao.getById(id)

    suspend fun ensureBuiltInPresetsSeeded() {
        val now = System.currentTimeMillis()
        for (preset in BuiltInPresets.createDefaults(now)) {
            if (presetDao.getByCode(preset.code) == null) {
                presetDao.upsert(preset)
            }
        }
    }

    suspend fun saveCustomPreset(
        name: String,
        description: String,
        enableTimer: Boolean,
        enableText: Boolean,
        enableReference: Boolean,
        enableRecordWhilePractice: Boolean,
        defaultTargetDurationSec: Int,
        existingId: Long = 0L,
    ): Long {
        val now = System.currentTimeMillis()
        val existing = if (existingId > 0L) presetDao.getById(existingId) else null
        val code = existing?.code ?: "CUSTOM_${UUID.randomUUID()}"
        val entity = PracticePresetEntity(
            id = existingId,
            code = code,
            name = name.trim(),
            description = description.trim(),
            isBuiltIn = existing?.isBuiltIn ?: false,
            enableTimer = enableTimer,
            enableText = enableText,
            enableClue = existing?.enableClue ?: false,
            enableReference = enableReference,
            enableRecordWhilePractice = enableRecordWhilePractice,
            defaultTargetDurationSec = defaultTargetDurationSec.coerceAtLeast(10),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        val rowId = presetDao.upsert(entity)
        return if (rowId == -1L) entity.id else rowId
    }

    suspend fun deleteCustomPreset(id: Long): Boolean = presetDao.deleteCustomById(id) > 0
}
