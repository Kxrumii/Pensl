package id.voca.audio.core.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * Satu berkas audio milik aplikasi di `filesDir/recordings`. Bisa dipakai lebih dari satu project (hasil
 * duplikasi); berkasnya baru dihapus saat project terakhir yang memakainya dihapus.
 */
@Entity(tableName = "audio_assets", indices = [Index(value = ["fileName"], unique = true)])
data class AudioAssetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    /** Nama [AssetOrigin]. */
    val origin: String,
    val fileName: String,
    val sampleRateHz: Int,
    val channelCount: Int,
    val durationMs: Long,
    val createdAt: Long,
)

/** Grup proyek satu tingkat untuk merapikan daftar di Beranda. */
@Entity(tableName = "project_groups")
data class ProjectGroupEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val createdAt: Long,
)

/** Project efek: satu audio beserta preset yang dipakai. [title] kosong berarti tampilan membentuknya dari waktu. */
@Entity(
    tableName = "effect_projects",
    foreignKeys = [
        ForeignKey(
            entity = AudioAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["assetId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ProjectGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index(value = ["assetId"]), Index(value = ["groupId"])],
)
data class EffectProjectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val assetId: Long,
    val title: String,
    val presetId: String,
    val nrEnabled: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val document: String? = null,
    val nrModel: String? = null,
    @ColumnInfo(defaultValue = "0")
    val revision: Long = 0L,
    @ColumnInfo(defaultValue = "NULL")
    val groupId: Long? = null,
)

/** Berkas rekaman yang harus dihapus. Baris dihapus sesudah berkasnya hilang, jadi aman bila proses mati. */
@Entity(tableName = "pending_deletes")
data class PendingDeleteEntity(
    @PrimaryKey
    val fileName: String,
    @ColumnInfo(defaultValue = "0")
    val requiresConfirmation: Boolean = false,
)

@Entity(tableName = "user_presets")
data class UserPresetEntity(
    @PrimaryKey
    val name: String,
    val document: String,
)

data class ProjectWithAsset(
    @Embedded val project: EffectProjectEntity,
    @Relation(parentColumn = "assetId", entityColumn = "id") val asset: AudioAssetEntity,
)

/**
 * Status lokal setiap model AI denoiser yang diunduh on-demand ke filesDir/models/.
 */
@Entity(tableName = "downloaded_models")
data class DownloadedModelEntity(
    @PrimaryKey
    val modelId: String,
    val fileName: String,
    val expectedSizeBytes: Long,
    val actualSizeBytes: Long = 0L,
    val sha256: String,
    val status: String = ModelDownloadStatus.NOT_DOWNLOADED.name,
    val downloadedAt: Long? = null,
    val lastError: String? = null,
)
