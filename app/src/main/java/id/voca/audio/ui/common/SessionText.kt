package id.voca.audio.ui.common

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import id.voca.audio.R
import id.voca.audio.core.data.local.RecordingSessionEntity
import id.voca.audio.core.data.local.SessionMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Judul sesi yang ditampilkan. Judul kosong berarti judul otomatis, dibentuk dari mode dan waktu
 * selesai sesuai bahasa sistem. Dengan begitu judul otomatis tidak terkunci pada bahasa saat sesi dibuat.
 */
fun RecordingSessionEntity.displayTitle(context: Context): String {
    if (title.isNotBlank()) return title
    val stamp = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(endedAt))
    val resId = if (mode == SessionMode.STUDIO_RECORD.name) {
        R.string.session_title_studio_fmt
    } else {
        R.string.session_recovered_title_fmt
    }
    return context.getString(resId, stamp)
}

@Composable
fun RecordingSessionEntity.displayTitle(): String = displayTitle(LocalContext.current)
