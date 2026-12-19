package id.voca.audio.core.history

import id.voca.audio.core.data.local.PracticeSessionEntity
import id.voca.audio.core.data.local.RecordingSessionEntity
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryEntriesTest {
    private val day = 86_400_000L

    private fun rec(
        id: Long,
        mode: String = "STUDIO_RECORD",
        projectId: Long? = null,
        sessionId: Long? = null,
        takeIndex: Int? = null,
        durationMs: Long = 10_000,
        endedAt: Long = id * 1_000,
        title: String = "",
    ) = RecordingSessionEntity(
        id = id,
        projectId = projectId,
        mode = mode,
        title = title,
        rawAudioFileName = "$id.wav",
        recordedAudioDurationMs = durationMs,
        startedAt = endedAt - durationMs,
        endedAt = endedAt,
        sessionId = sessionId,
        takeIndex = takeIndex,
    )

    private fun session(id: Long, projectId: Long? = 1, startedAt: Long = id * 1_000) =
        PracticeSessionEntity(id = id, projectId = projectId, startedAt = startedAt)

    private val titles = mapOf(1L to "Sidang Akhir", 2L to "Lagu Baru")

    @Test
    fun takesAreGroupedUnderTheirSessionAndNotListedTwice() {
        val recordings = listOf(
            rec(1, "PRACTICE", 1, sessionId = 10, takeIndex = 2),
            rec(2, "PRACTICE", 1, sessionId = 10, takeIndex = 1),
            rec(3, "STUDIO_RECORD"),
        )
        val result = HistoryEntries.build(recordings, listOf(session(10)), titles)
        assertEquals(2, result.size)
        val practice = result.filterIsInstance<HistoryEntry.Practice>().single()
        assertEquals(listOf(2L, 1L), practice.takes.map { it.id })
        assertEquals("Sidang Akhir", practice.projectTitle)
        assertEquals(20_000L, practice.durationMs)
    }

    @Test
    fun sessionWithoutRecordingStillAppears() {
        val result = HistoryEntries.build(emptyList(), listOf(session(5)), titles)
        val entry = result.single() as HistoryEntry.Practice
        assertTrue(entry.takes.isEmpty())
        assertEquals(0L, entry.durationMs)
    }

    @Test
    fun recoveredAndQuickRecordingsAppearAsStandaloneRecordings() {
        val recordings = listOf(rec(1, "STUDIO_RECORD"), rec(2, "PRACTICE", projectId = 2))
        val result = HistoryEntries.build(recordings, emptyList(), titles)
        assertEquals(2, result.size)
        assertTrue(result.all { it is HistoryEntry.Recording })
    }

    @Test
    fun modeFilterSeparatesPracticeFromRecord() {
        val recordings = listOf(
            rec(1, "STUDIO_RECORD"),
            rec(2, "PRACTICE", sessionId = 10, takeIndex = 1),
            rec(3, "PRACTICE", projectId = 2),
        )
        val sessions = listOf(session(10))
        assertEquals(3, HistoryEntries.build(recordings, sessions, titles, HistoryMode.ALL).size)
        assertEquals(2, HistoryEntries.build(recordings, sessions, titles, HistoryMode.PRACTICE).size)
        val record = HistoryEntries.build(recordings, sessions, titles, HistoryMode.RECORD)
        assertEquals(1, record.size)
        assertEquals(1L, (record.single() as HistoryEntry.Recording).recording.id)
    }

    @Test
    fun recoveredRecordingCountsAsRecordNotPractice() {
        val recordings = listOf(
            rec(1, "PRACTICE"),
            rec(2, "PRACTICE", projectId = 2),
            rec(3, "PRACTICE", title = "Judul sendiri"),
            rec(4, "PRACTICE", sessionId = 10, takeIndex = 1),
        )
        val entries = HistoryEntries.build(recordings, listOf(session(10)), titles)
        val byId = entries.filterIsInstance<HistoryEntry.Recording>().associateBy { it.recording.id }
        assertTrue(byId.getValue(1L).isRecovered)
        assertTrue(!byId.getValue(1L).isPracticeMode)
        assertTrue(!byId.getValue(2L).isRecovered)
        assertTrue(byId.getValue(2L).isPracticeMode)
        assertTrue(!byId.getValue(3L).isRecovered)
        val record = HistoryEntries.build(recordings, listOf(session(10)), titles, HistoryMode.RECORD)
        assertEquals(listOf(1L), record.map { (it as HistoryEntry.Recording).recording.id })
    }

    @Test
    fun projectFilterAndSearchByTitleOrProject() {
        val recordings = listOf(
            rec(1, "PRACTICE", projectId = 1, title = "Latihan pagi"),
            rec(2, "PRACTICE", projectId = 2, title = "Take lagu"),
            rec(3, "STUDIO_RECORD", title = "Podcast"),
        )
        assertEquals(listOf(2L), HistoryEntries.build(recordings, emptyList(), titles, projectId = 2).map { (it as HistoryEntry.Recording).recording.id })
        assertEquals(1, HistoryEntries.build(recordings, emptyList(), titles, query = "podcast").size)
        // Query juga mencocokkan nama project, tanpa peduli huruf besar-kecil.
        assertEquals(1, HistoryEntries.build(recordings, emptyList(), titles, query = "SIDANG").size)
        assertEquals(0, HistoryEntries.build(recordings, emptyList(), titles, query = "tidak ada").size)
        assertEquals(3, HistoryEntries.build(recordings, emptyList(), titles, query = "  ").size)
    }

    @Test
    fun searchUsesTheRenderedTitleNotTheStoredOne() {
        val recordings = listOf(rec(1, "STUDIO_RECORD", title = ""))
        val rendered = HistoryEntries.build(recordings, emptyList(), titles, query = "Rekaman Studio") { "Rekaman Studio 18 Des" }
        assertEquals(1, rendered.size)
    }

    @Test
    fun orderedNewestFirstAndGroupedPerDay() {
        val recordings = listOf(
            rec(1, endedAt = 1 * day + 100),
            rec(2, endedAt = 3 * day + 100),
            rec(3, endedAt = 3 * day + 5_000),
        )
        val entries = HistoryEntries.build(recordings, emptyList(), titles)
        assertEquals(listOf(3L, 2L, 1L), entries.map { (it as HistoryEntry.Recording).recording.id })
        val groups = HistoryEntries.groupByDay(entries, ZoneOffset.UTC)
        assertEquals(listOf(LocalDate.of(1970, 1, 4), LocalDate.of(1970, 1, 2)), groups.map { it.first })
        assertEquals(2, groups[0].second.size)
    }

    @Test
    fun summaryCountsEntriesAndSumsDurations() {
        val recordings = listOf(
            rec(1, "PRACTICE", sessionId = 10, takeIndex = 1, durationMs = 30_000),
            rec(2, "PRACTICE", sessionId = 10, takeIndex = 2, durationMs = 45_000),
            rec(3, "STUDIO_RECORD", durationMs = 60_000),
        )
        val summary = HistoryEntries.summarize(HistoryEntries.build(recordings, listOf(session(10)), titles))
        assertEquals(2, summary.entryCount)
        assertEquals(135_000L, summary.totalDurationMs)
    }
}
