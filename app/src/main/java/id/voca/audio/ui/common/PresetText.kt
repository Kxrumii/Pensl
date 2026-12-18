package id.voca.audio.ui.common

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import id.voca.audio.R
import id.voca.audio.core.canvas.PagePreset
import id.voca.audio.core.canvas.PagePresets
import id.voca.audio.core.data.local.BuiltInPresets
import id.voca.audio.core.data.local.PracticePresetEntity

/**
 * Nama dan deskripsi preset bawaan dirender dari kode preset supaya mengikuti bahasa sistem.
 * Preset buatan pengguna memakai teks yang tersimpan apa adanya.
 */
fun PracticePresetEntity.displayName(context: Context): String {
    if (!isBuiltIn) return name
    return when (code) {
        BuiltInPresets.CODE_PRESENTATION -> context.getString(R.string.preset_presentation_name)
        BuiltInPresets.CODE_VOICE_ACTING -> context.getString(R.string.preset_voice_acting_name)
        BuiltInPresets.CODE_SINGING -> context.getString(R.string.preset_singing_name)
        else -> name
    }
}

fun PracticePresetEntity.displayDescription(context: Context): String {
    if (!isBuiltIn) return description
    return when (code) {
        BuiltInPresets.CODE_PRESENTATION -> context.getString(R.string.preset_presentation_desc)
        BuiltInPresets.CODE_VOICE_ACTING -> context.getString(R.string.preset_voice_acting_desc)
        BuiltInPresets.CODE_SINGING -> context.getString(R.string.preset_singing_desc)
        else -> description
    }
}

@Composable
fun PracticePresetEntity.displayName(): String = displayName(LocalContext.current)

@Composable
fun PracticePresetEntity.displayDescription(): String = displayDescription(LocalContext.current)

/** Nama dan deskripsi preset halaman dirender dari kodenya supaya mengikuti bahasa sistem. */
fun PagePreset.nameRes(): Int = when (code) {
    PagePresets.PRESENTATION -> R.string.preset_presentation_name
    PagePresets.VOICE_ACTING -> R.string.preset_voice_acting_name
    PagePresets.SINGING -> R.string.preset_singing_name
    else -> R.string.preset_quick_name
}

fun PagePreset.descriptionRes(): Int = when (code) {
    PagePresets.PRESENTATION -> R.string.page_preset_presentation_desc
    PagePresets.VOICE_ACTING -> R.string.page_preset_voice_acting_desc
    PagePresets.SINGING -> R.string.page_preset_singing_desc
    else -> R.string.page_preset_quick_desc
}
