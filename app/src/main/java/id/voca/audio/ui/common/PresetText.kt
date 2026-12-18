package id.voca.audio.ui.common

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import id.voca.audio.R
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
