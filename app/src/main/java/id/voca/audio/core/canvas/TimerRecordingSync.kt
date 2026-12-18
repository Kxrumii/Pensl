package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.PageToolEntity
import id.voca.audio.core.data.local.ToolType

/** Kejadian rekaman yang diikuti Timer bila opsi "Mulai bersama rekaman" menyala. */
enum class RecordingEvent { STARTED, PAUSED, RESUMED, STOPPED }

/**
 * Menyelaraskan Timer dengan rekaman di Workspace. Rekaman baru (take baru) memulai Timer dari nol,
 * jeda dan lanjut mengikuti rekaman, dan berhenti menjeda Timer tanpa menghapus waktunya supaya
 * hasilnya tetap terbaca.
 */
object TimerRecordingSync {
    /** Id Timer sumber yang mengikuti rekaman. Timer tertaut membaca state sumbernya, jadi tidak dihitung sendiri. */
    fun followedSources(tools: List<PageToolEntity>): Set<Long> =
        tools.filter {
            it.type == ToolType.TIMER.name && it.linkedTimerToolId == null && it.timerStartsWithRecording
        }.map { it.id }.toSet()

    fun apply(
        states: Map<Long, TimerState>,
        followed: Set<Long>,
        event: RecordingEvent,
        nowMs: Long,
    ): Map<Long, TimerState> {
        if (followed.isEmpty()) return states
        return states.mapValues { (id, state) ->
            if (id !in followed) {
                state
            } else {
                when (event) {
                    RecordingEvent.STARTED -> state.reset().start(nowMs)
                    RecordingEvent.RESUMED -> state.start(nowMs)
                    RecordingEvent.PAUSED, RecordingEvent.STOPPED -> state.pause(nowMs)
                }
            }
        }
    }
}
