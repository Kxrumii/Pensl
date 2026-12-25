package id.voca.audio.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AudioAssetEntity::class,
        ProjectGroupEntity::class,
        EffectProjectEntity::class,
        PendingDeleteEntity::class,
        DownloadedModelEntity::class,
        UserPresetEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class VocaDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun downloadedModelDao(): DownloadedModelDao

    companion object {
        fun build(context: Context): VocaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                VocaDatabase::class.java,
                "voca.db",
            ).addMigrations(*VocaMigrations.ALL).build()
    }
}
