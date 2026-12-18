package id.voca.audio.core.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migrasi skema Room. Semuanya additive: tabel dan kolom lama tidak diubah atau dihapus supaya
 * rekaman, project, dan marker yang sudah ada tetap utuh.
 */
object VocaMigrations {

    /**
     * v1 ke v2: halaman, alat di halaman, dan sesi latihan, ditambah kolom `sessionId` dan `takeIndex`
     * (nullable) di `recording_sessions`. Rekaman lama tetap berdiri sendiri (sessionId null).
     *
     * Tiap project lama dipetakan ke satu halaman bawaan berisi alat dari data lamanya:
     * Timer dari target durasi, Text dari naskah, dan alat referensi (PDF, Gambar, atau Audio) dari
     * berkas referensi. Referensi video belum punya alat di v1 sehingga tidak dipetakan, tetapi
     * kolomnya di `projects` tidak disentuh.
     */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `project_pages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`projectId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `title` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_project_pages_projectId_position` " +
                    "ON `project_pages` (`projectId`, `position`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `page_tools` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`pageId` INTEGER NOT NULL, `type` TEXT NOT NULL, `slotIndex` INTEGER NOT NULL, " +
                    "`size` TEXT NOT NULL, `textContent` TEXT NOT NULL, `fontSizeSp` INTEGER NOT NULL, " +
                    "`mediaFileName` TEXT, `mediaDisplayName` TEXT, `timerMode` TEXT NOT NULL, " +
                    "`timerTargetSec` INTEGER NOT NULL, `linkedTimerToolId` INTEGER, " +
                    "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`pageId`) REFERENCES `project_pages`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_page_tools_pageId_slotIndex` " +
                    "ON `page_tools` (`pageId`, `slotIndex`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `practice_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`projectId` INTEGER, `pageId` INTEGER, `targetDurationSecSnapshot` INTEGER, " +
                    "`startedAt` INTEGER NOT NULL, `endedAt` INTEGER, " +
                    "FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_practice_sessions_projectId` ON `practice_sessions` (`projectId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_practice_sessions_startedAt` ON `practice_sessions` (`startedAt`)")

            db.execSQL("ALTER TABLE `recording_sessions` ADD COLUMN `sessionId` INTEGER")
            db.execSQL("ALTER TABLE `recording_sessions` ADD COLUMN `takeIndex` INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_recording_sessions_sessionId` ON `recording_sessions` (`sessionId`)")

            backfillDefaultPages(db)
        }
    }

    /** Menambah opsi "Timer mulai bersama rekaman" pada alat Timer. Alat yang sudah ada ikut menyala. */
    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `page_tools` ADD COLUMN `timerStartsWithRecording` INTEGER NOT NULL DEFAULT 1")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

    private fun backfillDefaultPages(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT INTO `project_pages` (`projectId`, `position`, `title`, `createdAt`, `updatedAt`) " +
                "SELECT `id`, 0, '', `createdAt`, `updatedAt` FROM `projects`",
        )
        // Timer dari target durasi.
        db.execSQL(
            "INSERT INTO `page_tools` (`pageId`, `type`, `slotIndex`, `size`, `textContent`, `fontSizeSp`, " +
                "`timerMode`, `timerTargetSec`, `createdAt`, `updatedAt`) " +
                "SELECT pg.`id`, 'TIMER', 0, 'M', '', 18, 'COUNTDOWN', p.`targetDurationSec`, p.`createdAt`, p.`updatedAt` " +
                "FROM `projects` p JOIN `project_pages` pg ON pg.`projectId` = p.`id` WHERE p.`targetDurationSec` > 0",
        )
        // Text dari naskah.
        db.execSQL(
            "INSERT INTO `page_tools` (`pageId`, `type`, `slotIndex`, `size`, `textContent`, `fontSizeSp`, " +
                "`timerMode`, `timerTargetSec`, `createdAt`, `updatedAt`) " +
                "SELECT pg.`id`, 'TEXT', 1, 'L', p.`scriptText`, 18, 'COUNTDOWN', 0, p.`createdAt`, p.`updatedAt` " +
                "FROM `projects` p JOIN `project_pages` pg ON pg.`projectId` = p.`id` WHERE TRIM(p.`scriptText`) <> ''",
        )
        // Alat referensi dari berkas referensi (PDF, Gambar, Audio).
        for (type in listOf("PDF", "IMAGE", "AUDIO")) {
            db.execSQL(
                "INSERT INTO `page_tools` (`pageId`, `type`, `slotIndex`, `size`, `textContent`, `fontSizeSp`, " +
                    "`mediaFileName`, `mediaDisplayName`, `timerMode`, `timerTargetSec`, `createdAt`, `updatedAt`) " +
                    "SELECT pg.`id`, '$type', 2, 'L', '', 18, p.`referenceFileName`, p.`referenceDisplayName`, " +
                    "'COUNTDOWN', 0, p.`createdAt`, p.`updatedAt` " +
                    "FROM `projects` p JOIN `project_pages` pg ON pg.`projectId` = p.`id` " +
                    "WHERE p.`referenceType` = '$type' AND p.`referenceFileName` IS NOT NULL",
            )
        }
    }
}
