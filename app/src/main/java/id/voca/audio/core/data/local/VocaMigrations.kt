package id.voca.audio.core.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import id.voca.audio.core.preset.EffectPresets
import id.voca.engine.StudioPresetId

/**
 * Migrasi skema Room. v3 ke v5 mempertahankan identitas model NR sebelum tabel latihan dihapus.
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

    /**
     * v3 ke v4. Id project sama dengan id rekaman asal; audio dicatat sekali per nama berkas dengan id rekaman
     * pertamanya. Rekaman tanpa judul (semua rekaman latihan v1) diberi nama dari project latihan dan nomor
     * take-nya, karena tabel project dibuang. Preset Studio dan pemakaian Noise Reduction dicatat di project, lalu nama berkas hasil Studio masuk `pending_deletes` (dihapus oleh `LegacyCleanup`).
     * Nama turunan `_studio.wav` ikut didaftarkan untuk hasil yang tertulis tetapi belum sempat dicatat.
     */
    val MIGRATION_3_4: Migration = migrateLibrary(4)

    /** Lewati v4 agar pilihan model NR masih tersedia ketika project dibentuk. */
    val MIGRATION_3_5: Migration = migrateLibrary(5)

    /** v4 hanya menyimpan status NR. Project aktif dengan model null perlu memilih model. */
    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            addEditorSchema(db)
        }
    }

    /** v5 ke v6: tabel grup proyek satu tingkat dan kolom nullable `groupId` pada `effect_projects`. */
    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `project_groups` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
            )
            db.execSQL(
                "ALTER TABLE `effect_projects` ADD COLUMN `groupId` INTEGER DEFAULT NULL " +
                    "REFERENCES `project_groups`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_effect_projects_groupId` ON `effect_projects` (`groupId`)")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_3_5, MIGRATION_4_5, MIGRATION_5_6)

    private fun migrateLibrary(targetVersion: Int): Migration = object : Migration(3, targetVersion) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `audio_assets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`origin` TEXT NOT NULL, `fileName` TEXT NOT NULL, `sampleRateHz` INTEGER NOT NULL, " +
                    "`channelCount` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_audio_assets_fileName` ON `audio_assets` (`fileName`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `effect_projects` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`assetId` INTEGER NOT NULL, `title` TEXT NOT NULL, `presetId` TEXT NOT NULL, " +
                    "`nrEnabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`assetId`) REFERENCES `audio_assets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_effect_projects_assetId` ON `effect_projects` (`assetId`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `pending_deletes` (`fileName` TEXT NOT NULL, PRIMARY KEY(`fileName`))")

            db.execSQL(
                "INSERT INTO `audio_assets` (`id`, `origin`, `fileName`, `sampleRateHz`, `channelCount`, " +
                    "`durationMs`, `createdAt`) SELECT `id`, 'RECORDING', `rawAudioFileName`, `sampleRateHz`, " +
                    "`channelCount`, `recordedAudioDurationMs`, `startedAt` FROM `recording_sessions` " +
                    "WHERE `id` IN (SELECT MIN(`id`) FROM `recording_sessions` GROUP BY `rawAudioFileName`)",
            )
            val presetCases = StudioPresetId.entries.joinToString(" ") {
                "WHEN '${it.name}' THEN '${EffectPresets.fromLegacy(it.name)}'"
            }
            db.execSQL(
                "INSERT INTO `effect_projects` (`id`, `assetId`, `title`, `presetId`, `nrEnabled`, `createdAt`, " +
                    "`updatedAt`) SELECT r.`id`, " +
                    "(SELECT MIN(f.`id`) FROM `recording_sessions` f WHERE f.`rawAudioFileName` = r.`rawAudioFileName`), " +
                    "CASE WHEN TRIM(r.`title`) <> '' THEN r.`title` ELSE COALESCE((" +
                    "SELECT TRIM(p.`title`) || CASE WHEN r.`takeIndex` IS NULL THEN '' ELSE ' · Take ' || r.`takeIndex` END " +
                    "FROM `projects` p WHERE p.`id` = COALESCE(r.`projectId`, " +
                    "(SELECT s.`projectId` FROM `practice_sessions` s WHERE s.`id` = r.`sessionId`)) " +
                    "AND TRIM(p.`title`) <> ''), '') END, " +
                    "CASE r.`appliedDspPreset` $presetCases ELSE '${EffectPresets.fromLegacy(null)}' END, " +
                    "CASE WHEN r.`appliedDenoiserModelId` IS NULL THEN 0 ELSE 1 END, r.`startedAt`, r.`endedAt` " +
                    "FROM `recording_sessions` r",
            )
            db.execSQL(
                "INSERT OR IGNORE INTO `pending_deletes` (`fileName`) SELECT `studioAudioFileName` " +
                    "FROM `recording_sessions` WHERE `studioAudioFileName` IS NOT NULL",
            )
            db.execSQL(
                "INSERT OR IGNORE INTO `pending_deletes` (`fileName`) " +
                    "SELECT substr(`rawAudioFileName`, 1, length(`rawAudioFileName`) - 8) || '_studio.wav' " +
                    "FROM `recording_sessions` WHERE substr(`rawAudioFileName`, -8) = '_raw.wav'",
            )

            if (targetVersion == 5) {
                addEditorSchema(db)
                db.execSQL(
                    "UPDATE `effect_projects` SET `nrModel` = (" +
                        "SELECT `appliedDenoiserModelId` FROM `recording_sessions` " +
                        "WHERE `recording_sessions`.`id` = `effect_projects`.`id` " +
                        "AND `appliedDenoiserModelId` IN ('GTCRN_SIMPLE', 'DPDFNET_BASELINE', " +
                        "'DPDFNET2_48K', 'DPDFNET8_16K', 'MF2_48K_INT8'))",
                )
            }

            // Anak dulu, baru induk.
            listOf(
                "timeline_markers", "page_tools", "project_pages", "recording_sessions", "practice_sessions",
                "projects", "practice_presets",
            ).forEach { db.execSQL("DROP TABLE `$it`") }
        }
    }

    private fun addEditorSchema(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `effect_projects` ADD COLUMN `document` TEXT")
        db.execSQL("ALTER TABLE `effect_projects` ADD COLUMN `nrModel` TEXT")
        db.execSQL("ALTER TABLE `effect_projects` ADD COLUMN `revision` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `pending_deletes` ADD COLUMN `requiresConfirmation` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `pending_deletes` SET `requiresConfirmation` = 1")
        db.execSQL(
            "CREATE TABLE `user_presets` (`name` TEXT NOT NULL, `document` TEXT NOT NULL, PRIMARY KEY(`name`))",
        )
    }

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
