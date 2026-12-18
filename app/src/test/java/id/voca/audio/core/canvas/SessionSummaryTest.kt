package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.RecordingSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionSummaryTest {
    private fun take(durationMs: Long, rating: Int? = null) = RecordingSessionEntity(
        projectId = 1,
        mode = "PRACTICE",
        title = "t",
        rawAudioFileName = "a.wav",
        recordedAudioDurationMs = durationMs,
        selfRating = rating,
        startedAt = 0,
        endedAt = durationMs,
    )

    @Test
    fun sessionWithoutTakesHasNoDeltaEvenWithTarget() {
        val s = SessionSummary.of(emptyList(), targetSec = 300)
        assertEquals(0, s.takeCount)
        assertEquals(0L, s.totalMs)
        assertNull(s.deltaMs)
        assertEquals(TargetStatus.NO_TARGET, s.status)
        assertNull(s.averageRating)
    }

    @Test
    fun withoutTargetThereIsNoStatus() {
        val s = SessionSummary.of(listOf(take(60_000)), targetSec = null)
        assertEquals(TargetStatus.NO_TARGET, s.status)
        assertNull(s.deltaMs)
        assertEquals(SessionSummary.of(listOf(take(60_000)), targetSec = 0).status, TargetStatus.NO_TARGET)
    }

    @Test
    fun comparesLongestTakeAgainstTargetNotTheSum() {
        val s = SessionSummary.of(listOf(take(200_000), take(310_000), take(120_000)), targetSec = 300)
        assertEquals(3, s.takeCount)
        assertEquals(630_000L, s.totalMs)
        assertEquals(310_000L, s.longestTakeMs)
        assertEquals(10_000L, s.deltaMs)
        // 10 detik di atas target 5 menit: toleransi 5% = 15 detik, jadi masih tepat sasaran.
        assertEquals(TargetStatus.ON_TARGET, s.status)
    }

    @Test
    fun overAndUnderBeyondTolerance() {
        assertEquals(TargetStatus.OVER, SessionSummary.of(listOf(take(330_000)), 300).status)
        assertEquals(TargetStatus.UNDER, SessionSummary.of(listOf(take(260_000)), 300).status)
        assertEquals(-40_000L, SessionSummary.of(listOf(take(260_000)), 300).deltaMs)
    }

    @Test
    fun toleranceHasAFiveSecondFloorForShortTargets() {
        // Target 30 detik: 5% = 1,5 detik, tapi batas bawah 5 detik berlaku.
        assertEquals(TargetStatus.ON_TARGET, SessionSummary.of(listOf(take(34_000)), 30).status)
        assertEquals(TargetStatus.OVER, SessionSummary.of(listOf(take(36_000)), 30).status)
    }

    @Test
    fun averageRatingIgnoresUnratedTakes() {
        val s = SessionSummary.of(listOf(take(1_000, 4), take(1_000), take(1_000, 2)), null)
        assertEquals(3.0f, s.averageRating!!, 0.0001f)
    }

    @Test
    fun statusForSingleRecording() {
        assertEquals(TargetStatus.NO_TARGET to null, SessionSummary.statusFor(10_000, null))
        assertEquals(TargetStatus.OVER to 100_000L, SessionSummary.statusFor(400_000, 300))
    }
}
