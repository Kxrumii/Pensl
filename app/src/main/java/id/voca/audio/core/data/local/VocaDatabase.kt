package id.voca.audio.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PracticePresetEntity::class,
        ProjectEntity::class,
        RecordingSessionEntity::class,
        TimelineMarkerEntity::class,
        DownloadedModelEntity::class,
        ProjectPageEntity::class,
        PageToolEntity::class,
        PracticeSessionEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class VocaDatabase : RoomDatabase() {
    abstract fun practicePresetDao(): PracticePresetDao
    abstract fun projectDao(): ProjectDao
    abstract fun recordingSessionDao(): RecordingSessionDao
    abstract fun timelineMarkerDao(): TimelineMarkerDao
    abstract fun downloadedModelDao(): DownloadedModelDao
    abstract fun projectPageDao(): ProjectPageDao
    abstract fun pageToolDao(): PageToolDao
    abstract fun practiceSessionDao(): PracticeSessionDao

    companion object {
        fun build(context: Context): VocaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                VocaDatabase::class.java,
                "voca.db",
            ).addMigrations(*VocaMigrations.ALL).build()
    }
}
