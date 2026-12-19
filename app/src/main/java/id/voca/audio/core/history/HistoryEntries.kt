package id.voca.audio.core.history

import id.voca.audio.core.data.local.PracticeSessionEntity
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class HistoryMode { ALL, PRACTICE, RECORD }

/** Satu baris di riwayat global. Sesi latihan membungkus take-takenya; rekaman lepas berdiri sendiri. */
sealed interface HistoryEntry {
    val sortTime: Long
    val projectId: Long?
    val projectTitle: String?
    val durationMs: Long

    data class Practice(
        val session: PracticeSessionEntity,
        val takes: List<RecordingSessionEntity>,
        override val projectTitle: String?,
    ) : HistoryEntry {
        override val sortTime: Long get() = session.startedAt
        override val projectId: Long? get() = session.projectId
        override val durationMs: Long get() = takes.sumOf { it.recordedAudioDurationMs }
    }

    /** Rekaman tanpa sesi latihan: Studio, Quick Record, hasil pemulihan, dan latihan sebelum skema v2. */
    data class Recording(
        val recording: RecordingSessionEntity,
        override val projectTitle: String?,
    ) : HistoryEntry {
        override val sortTime: Long get() = recording.endedAt
        override val projectId: Long? get() = recording.projectId
        override val durationMs: Long get() = recording.recordedAudioDurationMs

        /**
         * Rekaman hasil pemulihan: mode asalnya tidak diketahui, jadi disimpan sebagai PRACTICE (agar
         * dibuka di Review yang punya pemutar) tanpa project, sesi, urutan take, atau judul.
         */
        val isRecovered: Boolean
            get() = recording.mode == SessionMode.PRACTICE.name &&
                recording.projectId == null &&
                recording.sessionId == null &&
                recording.takeIndex == null &&
                recording.title.isBlank()

        /** Dihitung sebagai latihan di filter dan label History. Rekaman pulihan dihitung sebagai Record. */
        val isPracticeMode: Boolean get() = recording.mode == SessionMode.PRACTICE.name && !isRecovered
    }
}

data class HistorySummary(val entryCount: Int, val totalDurationMs: Long)

object HistoryEntries {
    /**
     * Menyusun riwayat dari rekaman dan sesi latihan, lalu menerapkan filter. Hasil diurutkan dari
     * yang terbaru. [titleOf] memberi judul tampilan sebuah rekaman (sudah mengikuti bahasa sistem)
     * dan dipakai untuk pencarian; [query] juga mencocokkan nama project.
     */
    fun build(
        recordings: List<RecordingSessionEntity>,
        sessions: List<PracticeSessionEntity>,
        projectTitles: Map<Long, String>,
        mode: HistoryMode = HistoryMode.ALL,
        projectId: Long? = null,
        query: String = "",
        titleOf: (RecordingSessionEntity) -> String = { it.title },
    ): List<HistoryEntry> {
        val sessionIds = sessions.mapTo(HashSet()) { it.id }
        val takesBySession = recordings.filter { it.sessionId in sessionIds }.groupBy { it.sessionId!! }

        val entries = buildList<HistoryEntry> {
            for (session in sessions) {
                val takes = takesBySession[session.id].orEmpty().sortedBy { it.takeIndex ?: Int.MAX_VALUE }
                add(HistoryEntry.Practice(session, takes, session.projectId?.let(projectTitles::get)))
            }
            for (recording in recordings) {
                if (recording.sessionId in sessionIds) continue
                add(HistoryEntry.Recording(recording, recording.projectId?.let(projectTitles::get)))
            }
        }

        val needle = query.trim()
        return entries
            .filter { entry ->
                when (mode) {
                    HistoryMode.ALL -> true
                    HistoryMode.PRACTICE -> entry is HistoryEntry.Practice || (entry is HistoryEntry.Recording && entry.isPracticeMode)
                    HistoryMode.RECORD -> entry is HistoryEntry.Recording && !entry.isPracticeMode
                }
            }
            .filter { projectId == null || it.projectId == projectId }
            .filter { entry ->
                if (needle.isEmpty()) return@filter true
                val titles = when (entry) {
                    is HistoryEntry.Practice -> entry.takes.map(titleOf)
                    is HistoryEntry.Recording -> listOf(titleOf(entry.recording))
                } + listOfNotNull(entry.projectTitle)
                titles.any { it.contains(needle, ignoreCase = true) }
            }
            .sortedByDescending { it.sortTime }
    }

    fun summarize(entries: List<HistoryEntry>): HistorySummary =
        HistorySummary(entries.size, entries.sumOf { it.durationMs })

    /** Mengelompokkan per hari (terbaru dulu) mengikuti zona waktu perangkat. */
    fun groupByDay(
        entries: List<HistoryEntry>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Pair<LocalDate, List<HistoryEntry>>> =
        entries.groupBy { Instant.ofEpochMilli(it.sortTime).atZone(zone).toLocalDate() }
            .toList()
            .sortedByDescending { it.first }
}
