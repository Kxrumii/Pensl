package id.voca.audio.ui.common

import android.content.Context
import id.voca.audio.R
import id.voca.audio.core.data.ProjectItem
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Judul yang ditampilkan: rekaman tanpa judul dinamai dari waktu dibuatnya. */
fun projectTitle(context: Context, item: ProjectItem): String =
    item.title.ifBlank { context.getString(R.string.library_untitled_fmt, dateTimeText(item.asset.createdAt)) }

fun dateTimeText(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

/** `m:ss`, atau `j:mm:ss` mulai satu jam. */
fun durationText(millis: Long): String {
    val seconds = millis / 1_000L
    val h = seconds / 3_600L
    val m = (seconds % 3_600L) / 60L
    val s = seconds % 60L
    return if (h > 0) String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s)
    else String.format(Locale.getDefault(), "%d:%02d", m, s)
}
