package id.voca.audio.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.core.data.local.VocaDatabase
import id.voca.audio.core.data.local.VocaMigrations
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VocaMigrationTest {
    private val dbName = "migration-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        VocaDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private fun insertProject(
        db: androidx.sqlite.db.SupportSQLiteDatabase,
        id: Long,
        title: String,
        script: String,
        target: Int,
        refType: String,
        refFile: String?,
    ) {
        db.execSQL(
            "INSERT INTO projects (id, presetId, title, description, scriptText, targetDurationSec, " +
                "referenceType, referenceFileName, referenceDisplayName, createdAt, updatedAt) " +
                "VALUES ($id, NULL, '$title', '', '$script', $target, '$refType', " +
                (if (refFile == null) "NULL" else "'$refFile'") + ", " +
                (if (refFile == null) "NULL" else "'$title.bin'") + ", 1000, 2000)",
        )
    }

    @Test
    fun migrate1To2_keepsDataAndMapsProjectsToDefaultPage() {
        helper.createDatabase(dbName, 1).apply {
            insertProject(this, 1, "Sidang", "Halo semuanya", 300, "PDF", "ref_a.pdf")
            insertProject(this, 2, "Kosong", "", 0, "NONE", null)
            insertProject(this, 3, "Video", "  ", 60, "VIDEO", "ref_v.mp4")
            execSQL(
                "INSERT INTO recording_sessions (id, projectId, mode, title, rawAudioFileName, sampleRateHz, " +
                    "channelCount, recordedAudioDurationMs, analysisStatus, analysisVersion, generalNotes, startedAt, endedAt) " +
                    "VALUES (10, 1, 'PRACTICE', 'Lama', 'voca_a_raw.wav', 48000, 1, 5000, 'COMPLETED', 1, '', 100, 200)",
            )
            execSQL(
                "INSERT INTO timeline_markers (sessionId, timestampMs, durationMs, type, source, label) " +
                    "VALUES (10, 1000, 0, 'USER_NOTE', 'USER', 'catatan')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(dbName, 2, true, VocaMigrations.MIGRATION_1_2)

        // Rekaman dan marker lama tetap ada, kolom baru null.
        db.query("SELECT rawAudioFileName, sessionId, takeIndex FROM recording_sessions WHERE id = 10").use {
            assertTrue(it.moveToFirst())
            assertEquals("voca_a_raw.wav", it.getString(0))
            assertTrue(it.isNull(1))
            assertTrue(it.isNull(2))
        }
        db.query("SELECT label FROM timeline_markers").use {
            assertTrue(it.moveToFirst())
            assertEquals("catatan", it.getString(0))
        }

        // Tiap project punya tepat satu halaman bawaan.
        db.query("SELECT projectId, position FROM project_pages ORDER BY projectId").use {
            val rows = generateSequence { if (it.moveToNext()) it.getLong(0) to it.getInt(1) else null }.toList()
            assertEquals(listOf(1L to 0, 2L to 0, 3L to 0), rows)
        }

        fun toolsOf(projectId: Long): List<String> =
            db.query(
                "SELECT t.type FROM page_tools t JOIN project_pages p ON p.id = t.pageId " +
                    "WHERE p.projectId = $projectId ORDER BY t.slotIndex",
            ).use { c -> generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList() }

        assertEquals(listOf("TIMER", "TEXT", "PDF"), toolsOf(1))
        assertEquals(emptyList<String>(), toolsOf(2))
        // Naskah hanya spasi tidak dibuat jadi alat Text, referensi video tidak dipetakan.
        assertEquals(listOf("TIMER"), toolsOf(3))

        db.query("SELECT timerTargetSec FROM page_tools WHERE type = 'TIMER' AND pageId IN (SELECT id FROM project_pages WHERE projectId = 1)").use {
            assertTrue(it.moveToFirst())
            assertEquals(300, it.getInt(0))
        }
        db.query("SELECT textContent FROM page_tools WHERE type = 'TEXT'").use {
            assertTrue(it.moveToFirst())
            assertEquals("Halo semuanya", it.getString(0))
        }
        db.query("SELECT mediaFileName, mediaDisplayName FROM page_tools WHERE type = 'PDF'").use {
            assertTrue(it.moveToFirst())
            assertEquals("ref_a.pdf", it.getString(0))
        }

        // Data project lama tidak berubah.
        db.query("SELECT referenceFileName, scriptText FROM projects WHERE id = 1").use {
            assertTrue(it.moveToFirst())
            assertEquals("ref_a.pdf", it.getString(0))
            assertEquals("Halo semuanya", it.getString(1))
        }
        db.query("SELECT COUNT(*) FROM practice_sessions").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migrate2To3_existingTimersStartWithRecordingByDefault() {
        helper.createDatabase(dbName, 2).apply {
            insertProject(this, 1, "Sidang", "", 0, "NONE", null)
            execSQL("INSERT INTO project_pages (id, projectId, position, title, createdAt, updatedAt) VALUES (1, 1, 0, 'Halaman 1', 1, 1)")
            execSQL(
                "INSERT INTO page_tools (id, pageId, type, slotIndex, size, textContent, fontSizeSp, timerMode, " +
                    "timerTargetSec, createdAt, updatedAt) VALUES (5, 1, 'TIMER', 0, 'M', '', 18, 'STOPWATCH', 0, 1, 1)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(dbName, 3, true, VocaMigrations.MIGRATION_2_3)

        db.query("SELECT timerMode, timerStartsWithRecording FROM page_tools WHERE id = 5").use {
            assertTrue(it.moveToFirst())
            assertEquals("STOPWATCH", it.getString(0))
            assertEquals(1, it.getInt(1))
        }
    }

    @Test
    fun migrate3To4_keepsRecordingsAsProjectsAndQueuesStudioFilesForDeletion() {
        helper.createDatabase(dbName, 3).apply {
            insertProject(this, 1, "Sidang", "Halo", 300, "PDF", "ref_a.pdf")
            execSQL("INSERT INTO project_pages (id, projectId, position, title, createdAt, updatedAt) VALUES (1, 1, 0, '', 1, 1)")
            fun recording(id: Int, title: String, file: String, studio: String?, preset: String?, model: String?) = execSQL(
                "INSERT INTO recording_sessions (id, projectId, mode, title, rawAudioFileName, studioAudioFileName, " +
                    "sampleRateHz, channelCount, recordedAudioDurationMs, analysisStatus, analysisVersion, " +
                    "appliedDenoiserModelId, appliedDspPreset, generalNotes, startedAt, endedAt, sessionId, takeIndex) " +
                    "VALUES ($id, NULL, 'STUDIO_RECORD', '$title', '$file', ${studio?.let { "'$it'" } ?: "NULL"}, " +
                    "48000, 1, 5000, 'COMPLETED', 1, ${model?.let { "'$it'" } ?: "NULL"}, " +
                    "${preset?.let { "'$it'" } ?: "NULL"}, '', ${id * 100}, ${id * 100 + 50}, NULL, NULL)",
            )
            // v1 menyimpan judul kosong; take latihan dikenali dari project dan nomor take.
            recording(1, "", "rec_1_raw.wav", null, null, null)
            recording(2, "Diberi nama", "rec_2_raw.wav", "rec_2_studio.wav", "PODCAST_WARM", "GTCRN_SIMPLE")
            recording(3, "", "rec_3_raw.wav", null, "NONE", null)
            execSQL("INSERT INTO practice_sessions (id, projectId, startedAt) VALUES (1, 1, 1)")
            execSQL("UPDATE recording_sessions SET mode = 'PRACTICE', projectId = 1, sessionId = 1, takeIndex = 2 WHERE id = 3")
            execSQL(
                "INSERT INTO timeline_markers (sessionId, timestampMs, durationMs, type, source, label) " +
                    "VALUES (3, 1000, 0, 'USER_NOTE', 'USER', 'catatan')",
            )
            // Dua baris untuk satu berkas (pemulihan v1 yang dijalankan dua kali).
            recording(4, "", "rec_1_raw.wav", null, null, null)
            execSQL(
                "INSERT INTO downloaded_models (modelId, fileName, expectedSizeBytes, actualSizeBytes, sha256, status) " +
                    "VALUES ('GTCRN_SIMPLE', 'gtcrn.onnx', 10, 10, 'x', 'READY')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(dbName, 4, true, VocaMigrations.MIGRATION_3_4)

        fun rows(sql: String): List<String> = db.query(sql).use { c ->
            generateSequence {
                if (c.moveToNext()) (0 until c.columnCount).joinToString("|") { c.getString(it) ?: "null" } else null
            }.toList()
        }

        assertEquals(
            listOf("1|RECORDING|rec_1_raw.wav|5000|100", "2|RECORDING|rec_2_raw.wav|5000|200", "3|RECORDING|rec_3_raw.wav|5000|300"),
            rows("SELECT id, origin, fileName, durationMs, createdAt FROM audio_assets ORDER BY id"),
        )
        assertEquals(
            listOf("1|1||asli|0", "2|2|Diberi nama|podcast|1", "3|3|Sidang · Take 2|asli|0", "4|1||asli|0"),
            rows("SELECT id, assetId, title, presetId, nrEnabled FROM effect_projects ORDER BY id"),
        )
        assertEquals(
            listOf("rec_1_studio.wav", "rec_2_studio.wav", "rec_3_studio.wav"),
            rows("SELECT fileName FROM pending_deletes ORDER BY fileName"),
        )
        assertEquals(listOf("GTCRN_SIMPLE|READY"), rows("SELECT modelId, status FROM downloaded_models"))
        assertEquals(
            emptyList<String>(),
            rows(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('projects', 'recording_sessions', " +
                    "'timeline_markers', 'project_pages', 'page_tools', 'practice_sessions', 'practice_presets')",
            ),
        )
    }

    @Test
    fun migrate1To4_oldDatabaseOpensWithRoom() = runBlocking {
        helper.createDatabase(dbName, 1).apply {
            insertProject(this, 1, "Pidato", "Halo", 300, "PDF", "ref_a.pdf")
            execSQL(
                "INSERT INTO recording_sessions (id, projectId, mode, title, rawAudioFileName, sampleRateHz, " +
                    "channelCount, recordedAudioDurationMs, analysisStatus, analysisVersion, generalNotes, startedAt, endedAt) " +
                    "VALUES (10, 1, 'PRACTICE', '', 'voca_a_raw.wav', 48000, 1, 5000, 'COMPLETED', 1, '', 100, 200)",
            )
            close()
        }
        helper.runMigrationsAndValidate(dbName, 4, true, *VocaMigrations.ALL).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val room = Room.databaseBuilder(context, VocaDatabase::class.java, dbName)
            .addMigrations(*VocaMigrations.ALL).build()
        try {
            val item = room.libraryDao().observeAll().first().single()
            assertEquals("Pidato", item.project.title)
            assertEquals("voca_a_raw.wav", item.asset.fileName)
        } finally {
            room.close()
        }
    }

    @Test
    fun migrate1To2_emptyDatabaseStillMigrates() {
        helper.createDatabase(dbName, 1).close()
        val db = helper.runMigrationsAndValidate(dbName, 2, true, VocaMigrations.MIGRATION_1_2)
        db.query("SELECT COUNT(*) FROM project_pages").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        assertFalse(db.isReadOnly)
    }
}
