package id.voca.audio.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Project efek, berkas audionya, dan antrean hapus. Satu DAO supaya perubahan gabungan berada dalam satu transaksi. */
@Dao
interface LibraryDao {
    @Transaction
    @Query("SELECT * FROM effect_projects ORDER BY updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<ProjectWithAsset>>

    @Transaction
    @Query("SELECT * FROM effect_projects WHERE id = :id LIMIT 1")
    suspend fun get(id: Long): ProjectWithAsset?

    @Insert
    suspend fun insert(project: EffectProjectEntity): Long

    @Insert
    suspend fun insertAsset(asset: AudioAssetEntity): Long

    @Query("UPDATE effect_projects SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun rename(id: Long, title: String, updatedAt: Long)

    @Query(
        "UPDATE effect_projects SET presetId = :presetId, nrEnabled = :nrEnabled, " +
            "updatedAt = :updatedAt, revision = revision + 1 WHERE id = :id AND document IS NULL",
    )
    suspend fun setLegacyEffect(id: Long, presetId: String, nrEnabled: Boolean, updatedAt: Long)

    @Query(
        "UPDATE effect_projects SET presetId = :presetId, nrEnabled = :nrEnabled, nrModel = :nrModel, " +
            "document = :document, updatedAt = :updatedAt, revision = revision + 1 " +
            "WHERE id = :id AND revision = :expectedRevision",
    )
    suspend fun saveDocument(
        id: Long,
        expectedRevision: Long,
        presetId: String,
        nrEnabled: Boolean,
        nrModel: String?,
        document: String?,
        updatedAt: Long,
    ): Int

    @Transaction
    suspend fun duplicate(id: Long, now: Long): Long {
        val project = get(id)?.project ?: return 0L
        return insert(project.copy(id = 0L, createdAt = now, updatedAt = now, revision = 0L))
    }

    @Query("SELECT * FROM user_presets ORDER BY name")
    fun observePresets(): Flow<List<UserPresetEntity>>

    @Upsert
    suspend fun savePreset(preset: UserPresetEntity)

    @Query("INSERT OR IGNORE INTO user_presets(name, document) SELECT :target, document FROM user_presets WHERE name = :source")
    suspend fun copyPreset(source: String, target: String): Long

    @Query("UPDATE OR IGNORE user_presets SET name = :target WHERE name = :source")
    suspend fun renamePreset(source: String, target: String): Int

    @Query("DELETE FROM user_presets WHERE name = :name")
    suspend fun deletePreset(name: String)

    @Query("DELETE FROM effect_projects WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM effect_projects WHERE assetId = :assetId")
    suspend fun countByAsset(assetId: Long): Int

    @Query("DELETE FROM audio_assets WHERE id = :assetId")
    suspend fun deleteAsset(assetId: Long)

    @Query("SELECT fileName FROM audio_assets")
    suspend fun assetFileNames(): List<String>

    @Query("SELECT fileName FROM audio_assets WHERE origin = 'RECORDING'")
    suspend fun recordingFileNames(): List<String>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM effect_projects p LEFT JOIN audio_assets a ON p.assetId = a.id " +
            "WHERE a.id IS NULL)",
    )
    suspend fun hasMissingAssets(): Boolean

    @Query("SELECT fileName FROM pending_deletes WHERE :includeProtected OR requiresConfirmation = 0")
    suspend fun pendingDeletes(includeProtected: Boolean = true): List<String>

    @Query("INSERT OR REPLACE INTO pending_deletes (fileName, requiresConfirmation) VALUES (:fileName, 0)")
    suspend fun addPendingDelete(fileName: String)

    @Query("DELETE FROM pending_deletes WHERE fileName = :fileName")
    suspend fun removePendingDelete(fileName: String)

    @Transaction
    suspend fun insertWithAsset(asset: AudioAssetEntity, project: EffectProjectEntity): Long =
        insert(project.copy(assetId = insertAsset(asset)))

    /**
     * Menghapus project. Bila audionya tidak dipakai project lain, baris audio ikut dihapus, namanya masuk
     * antrean hapus, dan nama itu dikembalikan supaya pemanggil menghapus berkasnya.
     */
    @Query("SELECT * FROM project_groups ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun observeGroups(): Flow<List<ProjectGroupEntity>>

    @Insert
    suspend fun insertGroup(group: ProjectGroupEntity): Long

    @Query("UPDATE project_groups SET name = :name WHERE id = :id")
    suspend fun renameGroup(id: Long, name: String)

    @Query("DELETE FROM project_groups WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    @Query("UPDATE effect_projects SET groupId = :groupId WHERE id IN (:ids)")
    suspend fun setProjectsGroup(ids: List<Long>, groupId: Long?)

    @Transaction
    suspend fun deleteProject(id: Long): String? {
        val item = get(id) ?: return null
        deleteById(id)
        if (countByAsset(item.asset.id) > 0) return null
        deleteAsset(item.asset.id)
        addPendingDelete(item.asset.fileName)
        return item.asset.fileName
    }

    @Transaction
    suspend fun deleteProjects(ids: List<Long>): List<String> =
        ids.distinct().mapNotNull { deleteProject(it) }
}

@Dao
interface DownloadedModelDao {
    @Query("SELECT * FROM downloaded_models")
    fun observeAll(): Flow<List<DownloadedModelEntity>>

    @Query("SELECT * FROM downloaded_models WHERE modelId = :modelId LIMIT 1")
    suspend fun getById(modelId: String): DownloadedModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadedModelEntity)

    @Query("DELETE FROM downloaded_models WHERE modelId = :modelId")
    suspend fun deleteById(modelId: String)
}
