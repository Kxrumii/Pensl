package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.TimerMode
import id.voca.audio.core.data.local.ToolSize
import id.voca.audio.core.data.local.ToolType

/** Satu alat di dalam preset halaman. Urutan di daftar menjadi urutan slot. */
data class PresetTool(
    val type: ToolType,
    val size: ToolSize,
    val timerMode: TimerMode = TimerMode.COUNTDOWN,
    val timerTargetSec: Int = 0,
)

/**
 * Preset halaman bawaan. Hanya [code] yang disimpan dan dipakai sebagai kunci: nama dan deskripsi
 * dirender di UI dari [code] lewat resource, jadi mengikuti bahasa perangkat.
 */
data class PagePreset(
    val code: String,
    val tools: List<PresetTool>,
    /** Target durasi project saat project baru dibuat dari preset ini. */
    val defaultTargetSec: Int,
)

object PagePresets {
    const val PRESENTATION = "PRESENTATION"
    const val VOICE_ACTING = "VOICE_ACTING"
    const val SINGING = "SINGING"
    const val QUICK = "QUICK"

    val all: List<PagePreset> = listOf(
        PagePreset(
            code = PRESENTATION,
            defaultTargetSec = 300,
            tools = listOf(
                PresetTool(ToolType.TIMER, ToolSize.M, TimerMode.COUNTDOWN, timerTargetSec = 300),
                PresetTool(ToolType.PDF, ToolSize.L),
                PresetTool(ToolType.TEXT, ToolSize.L),
                PresetTool(ToolType.MONITORING, ToolSize.S),
            ),
        ),
        PagePreset(
            code = VOICE_ACTING,
            defaultTargetSec = 120,
            tools = listOf(
                PresetTool(ToolType.TIMER, ToolSize.S, TimerMode.COUNTDOWN, timerTargetSec = 120),
                PresetTool(ToolType.MONITORING, ToolSize.S),
                PresetTool(ToolType.TEXT, ToolSize.L),
                PresetTool(ToolType.AUDIO, ToolSize.M),
            ),
        ),
        PagePreset(
            code = SINGING,
            defaultTargetSec = 210,
            tools = listOf(
                PresetTool(ToolType.TEXT, ToolSize.L),
                PresetTool(ToolType.AUDIO, ToolSize.M),
                PresetTool(ToolType.MONITORING, ToolSize.S),
                PresetTool(ToolType.TIMER, ToolSize.S, TimerMode.STOPWATCH),
            ),
        ),
        PagePreset(
            code = QUICK,
            defaultTargetSec = 60,
            tools = listOf(
                PresetTool(ToolType.TIMER, ToolSize.M, TimerMode.STOPWATCH),
                PresetTool(ToolType.MONITORING, ToolSize.M),
            ),
        ),
    )

    fun byCode(code: String): PagePreset? = all.firstOrNull { it.code == code }
}
