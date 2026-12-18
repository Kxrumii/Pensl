package id.voca.audio.core.data.repository

import id.voca.audio.core.data.local.RecordingSessionDao
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import id.voca.audio.core.data.local.TimelineMarkerDao
import id.voca.audio.core.data.local.TimelineMarkerEntity
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.domain.model.AnalysisStatus
import id.voca.dsp.WavHeader
import kotlinx.coroutines.flow.Flow
import java.io.File

class RecordingSessionRepository(
    private val sessionDao: RecordingSessionDao,
    private val markerDao: TimelineMarkerDao,
    private val audioFileManager: AudioFileManager,
) {
    fun observeAll(): Flow<List<RecordingSessionEntity>> = sessionDao.observeAll()

    fun observeStandaloneCount(): Flow<Int> = sessionDao.observeStandaloneCount()

    fun observeByMode(mode: SessionMode): Flow<List<RecordingSessionEntity>> =
        sessionDao.observeByMode(mode.name)

    suspend fun getById(id: Long): RecordingSessionEntity? = sessionDao.getById(id)

    suspend fun insertSession(session: RecordingSessionEntity): Long = sessionDao.insert(session)

    suspend fun updateSession(session: RecordingSessionEntity) = sessionDao.update(session)

    fun observeMarkers(sessionId: Long): Flow<List<TimelineMarkerEntity>> =
        markerDao.observeBySession(sessionId)

    suspend fun addMarker(marker: TimelineMarkerEntity): Long = markerDao.insert(marker)

    suspend fun replaceSystemMarkers(sessionId: Long, markers: List<TimelineMarkerEntity>) {
        markerDao.deleteBySessionAndSource(sessionId)
        if (markers.isNotEmpty()) {
            markerDao.insertAll(markers)
        }
    }

    suspend fun deleteMarker(markerId: Long): Boolean = markerDao.deleteById(markerId) > 0

    /**
     * Menghapus baris sesi di Room terlebih dahulu baru menghapus berkas WAV privat
     * agar tidak meninggalkan baris tanpa audio bila penghapusan DB gagal.
     */
    suspend fun deleteSessionWithFiles(sessionId: Long): Boolean {
        val existing = sessionDao.getById(sessionId) ?: return false
        val deletedRows = sessionDao.deleteById(sessionId)
        if (deletedRows > 0) {
            audioFileManager.deleteRecordingFileSafely(existing.rawAudioFileName)
            audioFileManager.deleteRecordingFileSafely(existing.studioAudioFileName)
            return true
        }
        return false
    }

    suspend fun findOrphanRecordingFiles(): List<File> {
        val known = buildSet {
            addAll(sessionDao.getAllRawAudioFileNames())
            addAll(sessionDao.getAllStudioAudioFileNames())
        }
        return audioFileManager.findOrphanRecordingFiles(known)
    }

    /**
     * Memproses WAV yang ada di direktori rekaman tetapi tidak punya sesi, misalnya karena proses
     * mati saat merekam sebelum sesi tercatat.
     *
     * - WAV valid berdurasi minimal [MIN_RECOVERABLE_DURATION_MS]: header diperbaiki dari panjang file
     *   lalu dibuatkan sesi baru (mode Studio, tanpa proyek, tanpa analisis).
     * - WAV valid yang lebih pendek, atau berkas yang lebih kecil dari satu header: dihapus.
     * - Berkas yang bukan WAV PCM 16-bit dikenali: dibiarkan, karena tidak dapat dipastikan aman dihapus.
     *
     * [excludedFileNames] memuat berkas yang masih dipakai perekam (aktif atau baru selesai dan belum
     * dicatat). Judul sesi dikosongkan: tampilan membentuknya dari waktu selesai sesuai bahasa sistem.
     */
    suspend fun recoverOrphanRecordings(
        excludedFileNames: Set<String> = emptySet(),
    ): OrphanRecoveryResult {
        val recoveredIds = mutableListOf<Long>()
        var deleted = 0
        var skipped = 0
        for (orphan in findOrphanRecordingFiles()) {
            if (orphan.name in excludedFileNames) continue

            if (orphan.length() < WavHeader.HEADER_SIZE_BYTES) {
                if (audioFileManager.deleteRecordingFileSafely(orphan.name)) deleted++ else skipped++
                continue
            }
            val recovered = runCatching { WavHeader.recoverFromFileLength(orphan) }.getOrNull()
            when {
                recovered == null -> skipped++
                recovered.durationMs < MIN_RECOVERABLE_DURATION_MS -> {
                    if (audioFileManager.deleteRecordingFileSafely(orphan.name)) deleted++ else skipped++
                }
                else -> {
                    val endedAt = orphan.lastModified()
                    val id = runCatching {
                        sessionDao.insert(
                            RecordingSessionEntity(
                                projectId = null,
                                // Mode asal tidak bisa diketahui dari file. PRACTICE dipilih agar
                                // History membuka Review yang punya pemutar, bukan Studio.
                                mode = SessionMode.PRACTICE.name,
                                title = "",
                                rawAudioFileName = orphan.name,
                                sampleRateHz = recovered.sampleRate,
                                channelCount = recovered.channels,
                                recordedAudioDurationMs = recovered.durationMs,
                                analysisStatus = AnalysisStatus.PENDING.name,
                                startedAt = endedAt - recovered.durationMs,
                                endedAt = endedAt,
                            ),
                        )
                    }.getOrNull()
                    if (id != null) recoveredIds += id else skipped++
                }
            }
        }
        return OrphanRecoveryResult(recoveredSessionIds = recoveredIds, deletedCount = deleted, skippedCount = skipped)
    }

    companion object {
        const val MIN_RECOVERABLE_DURATION_MS = 1_000L
    }
}

data class OrphanRecoveryResult(
    val recoveredSessionIds: List<Long>,
    val deletedCount: Int,
    val skippedCount: Int,
) {
    val recoveredCount: Int get() = recoveredSessionIds.size
}
