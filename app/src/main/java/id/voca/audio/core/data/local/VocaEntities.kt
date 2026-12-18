package id.voca.audio.core.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import id.voca.audio.domain.model.AnalysisStatus

/**
 * Preset Mode Latihan (bawaan maupun custom user) yang berfungsi sebagai saklar modul aktif.
 */
@Entity(
    tableName = "practice_presets",
    indices = [
        Index(value = ["code"], unique = true),
    ],
)
data class PracticePresetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val code: String,
    val name: String,
    val description: String,
    val isBuiltIn: Boolean,
    val enableTimer: Boolean,
    val enableText: Boolean,
    val enableClue: Boolean = false,
    val enableReference: Boolean,
    val enableRecordWhilePractice: Boolean,
    val defaultTargetDurationSec: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * Proyek latihan yang menyimpan skrip/naskah/lirik, target durasi, dan lampiran referensi privat.
 */
@Entity(
    tableName = "projects",
    foreignKeys = [
        ForeignKey(
            entity = PracticePresetEntity::class,
            parentColumns = ["id"],
            childColumns = ["presetId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["presetId"]),
    ],
)
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val presetId: Long?,
    val title: String,
    val description: String = "",
    val scriptText: String = "",
    val targetDurationSec: Int,
    val referenceType: String = ReferenceType.NONE.name,
    val referenceFileName: String? = null,
    val referenceDisplayName: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * Rekaman sesi terpadu untuk Mode Latihan maupun Mode Record Studio (48 kHz mono PCM16 WAV).
 */
@Entity(
    tableName = "recording_sessions",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["startedAt"]),
        Index(value = ["sessionId"]),
    ],
)
data class RecordingSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val projectId: Long?,
    val mode: String,
    val title: String,
    val rawAudioFileName: String,
    val studioAudioFileName: String? = null,
    val sampleRateHz: Int = 48_000,
    val channelCount: Int = 1,
    val recordedAudioDurationMs: Long,
    val activeSpeakingDurationMs: Long? = null,
    val pauseRatio: Float? = null,
    val targetDurationSecSnapshot: Int? = null,
    val waveformPeaksCsv: String? = null,
    val analysisStatus: String = AnalysisStatus.PENDING.name,
    val analysisErrorCode: String? = null,
    val analysisVersion: Int = 1,
    val appliedDenoiserModelId: String? = null,
    val appliedDspPreset: String? = null,
    val outputLufs: Double? = null,
    val peakAfterLimitDb: Double? = null,
    val selfRating: Int? = null,
    val generalNotes: String = "",
    val startedAt: Long,
    val endedAt: Long,
    /**
     * Sesi latihan ([PracticeSessionEntity]) tempat baris ini menjadi satu take. Null untuk rekaman
     * dari Studio, Quick Record, dan rekaman lama sebelum skema v2.
     */
    val sessionId: Long? = null,
    /** Urutan take di dalam sesi, mulai dari 1. Null bila [sessionId] null. */
    val takeIndex: Int? = null,
)

/**
 * Marker linimasa relatif terhadap awal file WAV sesi.
 */
@Entity(
    tableName = "timeline_markers",
    foreignKeys = [
        ForeignKey(
            entity = RecordingSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["sessionId"]),
    ],
)
data class TimelineMarkerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sessionId: Long,
    val timestampMs: Long,
    val durationMs: Long = 0L,
    val type: String,
    val source: String,
    val label: String = "",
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

/**
 * Halaman di dalam project. Tiap halaman punya susunan alat sendiri di grid. [title] kosong berarti
 * tampilan membentuk judul bawaan ("Halaman N") sesuai bahasa perangkat.
 */
@Entity(
    tableName = "project_pages",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["projectId", "position"]),
    ],
)
data class ProjectPageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val projectId: Long,
    val position: Int,
    val title: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * Alat di sebuah halaman. State tiap jenis alat disimpan di kolom bertipe (bukan JSON) supaya
 * migrasi bisa murni SQL dan tidak bergantung pada JSON1 SQLite di API rendah.
 *
 * - TIMER: [timerMode], [timerTargetSec]; [linkedTimerToolId] bila tampilan ini mengikuti Timer lain.
 * - TEXT: [textContent], [fontSizeSp].
 * - PDF, IMAGE, AUDIO: [mediaFileName] (salinan di penyimpanan aplikasi) dan [mediaDisplayName].
 * - MONITORING: tanpa state tambahan.
 */
@Entity(
    tableName = "page_tools",
    foreignKeys = [
        ForeignKey(
            entity = ProjectPageEntity::class,
            parentColumns = ["id"],
            childColumns = ["pageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["pageId", "slotIndex"]),
    ],
)
data class PageToolEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val pageId: Long,
    val type: String,
    val slotIndex: Int,
    val size: String = ToolSize.M.name,
    val textContent: String = "",
    val fontSizeSp: Int = 18,
    val mediaFileName: String? = null,
    val mediaDisplayName: String? = null,
    val timerMode: String = TimerMode.COUNTDOWN.name,
    val timerTargetSec: Int = 0,
    val linkedTimerToolId: Long? = null,
    /** Timer ikut mulai, jeda, dan berhenti bersama rekaman di Workspace. Default nyala. */
    val timerStartsWithRecording: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * Sesi latihan: satu kali pengguna membuka halaman dan berlatih. Berisi satu atau lebih take
 * ([RecordingSessionEntity.sessionId]). Judul tidak disimpan; tampilan membentuknya dari waktu mulai.
 */
@Entity(
    tableName = "practice_sessions",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["startedAt"]),
    ],
)
data class PracticeSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val projectId: Long?,
    val pageId: Long? = null,
    val targetDurationSecSnapshot: Int? = null,
    val startedAt: Long,
    val endedAt: Long? = null,
)
