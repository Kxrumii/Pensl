package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.RecordingSessionEntity

/** Posisi durasi aktual terhadap target. */
enum class TargetStatus { NO_TARGET, UNDER, ON_TARGET, OVER }

/**
 * Ringkasan satu sesi latihan dari take-takenya. [deltaMs] = durasi aktual dikurangi target
 * (positif berarti melewati target). Dianggap tepat sasaran bila selisih masih dalam
 * [TOLERANCE_FRACTION] dari target atau [TOLERANCE_MIN_MS], mana yang lebih besar.
 */
data class SessionSummary(
    val takeCount: Int,
    val totalMs: Long,
    val longestTakeMs: Long,
    val targetSec: Int?,
    val deltaMs: Long?,
    val status: TargetStatus,
    val averageRating: Float?,
) {
    companion object {
        const val TOLERANCE_FRACTION = 0.05
        const val TOLERANCE_MIN_MS = 5_000L

        /**
         * [targetSec] diambil dari snapshot sesi. Yang dibandingkan dengan target adalah take
         * terpanjang, karena satu latihan penuh biasanya satu take dan take yang diulang bukan
         * bagian dari durasi yang sama.
         */
        fun of(takes: List<RecordingSessionEntity>, targetSec: Int?): SessionSummary {
            val longest = takes.maxOfOrNull { it.recordedAudioDurationMs } ?: 0L
            val ratings = takes.mapNotNull { it.selfRating }
            val target = targetSec?.takeIf { it > 0 }
            val delta = if (target != null && takes.isNotEmpty()) longest - target * 1_000L else null
            return SessionSummary(
                takeCount = takes.size,
                totalMs = takes.sumOf { it.recordedAudioDurationMs },
                longestTakeMs = longest,
                targetSec = target,
                deltaMs = delta,
                status = statusOf(delta, target),
                averageRating = ratings.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            )
        }

        /** Status untuk satu rekaman tunggal (dipakai layar review take). */
        fun statusFor(actualMs: Long, targetSec: Int?): Pair<TargetStatus, Long?> {
            val target = targetSec?.takeIf { it > 0 } ?: return TargetStatus.NO_TARGET to null
            val delta = actualMs - target * 1_000L
            return statusOf(delta, target) to delta
        }

        private fun statusOf(deltaMs: Long?, targetSec: Int?): TargetStatus {
            if (deltaMs == null || targetSec == null) return TargetStatus.NO_TARGET
            val tolerance = maxOf(TOLERANCE_MIN_MS, (targetSec * 1_000L * TOLERANCE_FRACTION).toLong())
            return when {
                deltaMs > tolerance -> TargetStatus.OVER
                deltaMs < -tolerance -> TargetStatus.UNDER
                else -> TargetStatus.ON_TARGET
            }
        }
    }
}
