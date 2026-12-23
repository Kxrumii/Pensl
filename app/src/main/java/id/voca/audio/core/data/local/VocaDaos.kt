package id.voca.audio.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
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

    @Update
    suspend fun update(project: EffectProjectEntity)

    @Query("DELETE FROM effect_projects WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM effect_projects WHERE assetId = :assetId")
    suspend fun countByAsset(assetId: Long): Int

    @Query("DELETE FROM audio_assets WHERE id = :assetId")
    suspend fun deleteAsset(assetId: Long)

    @Query("SELECT fileName FROM audio_assets")
    suspend fun assetFileNames(): List<String>

    @Query("SELECT fileName FROM pending_deletes")
    suspend fun pendingDeletes(): List<String>

    @Query("INSERT OR IGNORE INTO pending_deletes (fileName) VALUES (:fileName)")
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
    @Transaction
    suspend fun deleteProject(id: Long): String? {
        val item = get(id) ?: return null
        deleteById(id)
        if (countByAsset(item.asset.id) > 0) return null
        deleteAsset(item.asset.id)
        addPendingDelete(item.asset.fileName)
        return item.asset.fileName
    }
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
