package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.TimerMode

/**
 * State satu Timer yang dihitung dari jam, bukan dari penghitung detik, sehingga tetap benar
 * walau tampilan tidak sempat digambar ulang. Semua fungsi menerima waktu sekarang ([nowMs]) supaya
 * bisa dites tanpa jam sungguhan.
 *
 * Untuk Linked Timer, beberapa tampilan membaca satu [TimerState] yang sama: satu state, satu alarm.
 */
data class TimerState(
    val mode: TimerMode,
    /** Target hitung mundur dalam ms. Untuk stopwatch dipakai sebagai batas peringatan (0 berarti tanpa batas). */
    val targetMs: Long,
    val accumulatedMs: Long = 0L,
    /** Waktu saat terakhir dijalankan, atau null bila sedang berhenti. */
    val runningSinceMs: Long? = null,
    /** True setelah alarm hitung mundur sudah dibunyikan, supaya tidak berulang. */
    val alarmed: Boolean = false,
) {
    val isRunning: Boolean get() = runningSinceMs != null

    fun elapsedMs(nowMs: Long): Long {
        val running = runningSinceMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: 0L
        return accumulatedMs + running
    }

    /** Waktu yang ditampilkan: sisa waktu untuk hitung mundur (tidak negatif), waktu berjalan untuk stopwatch. */
    fun displayMs(nowMs: Long): Long = when (mode) {
        TimerMode.COUNTDOWN -> (targetMs - elapsedMs(nowMs)).coerceAtLeast(0L)
        TimerMode.STOPWATCH -> elapsedMs(nowMs)
    }

    /** True bila hitung mundur dengan target sudah habis. */
    fun isFinished(nowMs: Long): Boolean =
        mode == TimerMode.COUNTDOWN && targetMs > 0L && elapsedMs(nowMs) >= targetMs

    fun start(nowMs: Long): TimerState =
        if (isRunning || isFinished(nowMs)) this else copy(runningSinceMs = nowMs)

    fun pause(nowMs: Long): TimerState =
        if (!isRunning) this else copy(accumulatedMs = elapsedMs(nowMs), runningSinceMs = null)

    fun reset(): TimerState = copy(accumulatedMs = 0L, runningSinceMs = null, alarmed = false)

    fun markAlarmed(): TimerState = copy(alarmed = true)

    companion object {
        fun create(mode: TimerMode, targetSec: Int): TimerState =
            TimerState(mode = mode, targetMs = targetSec.coerceAtLeast(0) * 1_000L)
    }
}

/** Nomor take berikutnya dalam sesi, mulai dari 1. */
object TakeNumbering {
    fun next(currentMax: Int): Int = currentMax.coerceAtLeast(0) + 1
}

/** Format waktu timer: m:ss, atau h:mm:ss bila lebih dari satu jam. */
fun formatTimerMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) + 999L) / 1_000L.coerceAtLeast(1L)
    return formatSeconds(totalSec)
}

/** Format stopwatch tanpa pembulatan ke atas (detik penuh yang sudah berlalu). */
fun formatElapsedMs(ms: Long): String = formatSeconds(ms.coerceAtLeast(0L) / 1_000L)

private fun formatSeconds(totalSec: Long): String {
    val h = totalSec / 3_600
    val m = (totalSec % 3_600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
