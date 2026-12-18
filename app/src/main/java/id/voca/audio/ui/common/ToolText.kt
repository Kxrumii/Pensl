package id.voca.audio.ui.common

import androidx.annotation.StringRes
import id.voca.audio.R
import id.voca.audio.core.data.local.ToolSize
import id.voca.audio.core.data.local.ToolType

@StringRes
fun ToolType.labelRes(): Int = when (this) {
    ToolType.TIMER -> R.string.tool_timer
    ToolType.TEXT -> R.string.tool_text
    ToolType.PDF -> R.string.tool_pdf
    ToolType.IMAGE -> R.string.tool_image
    ToolType.AUDIO -> R.string.tool_audio
    ToolType.MONITORING -> R.string.tool_monitoring
}

@StringRes
fun ToolSize.labelRes(): Int = when (this) {
    ToolSize.S -> R.string.tool_size_s
    ToolSize.M -> R.string.tool_size_m
    ToolSize.L -> R.string.tool_size_l
    ToolSize.FULL -> R.string.tool_size_full
}
