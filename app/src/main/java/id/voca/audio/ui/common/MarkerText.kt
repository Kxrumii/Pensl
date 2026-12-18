package id.voca.audio.ui.common

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import id.voca.audio.R
import id.voca.audio.core.data.local.MarkerSource
import id.voca.audio.core.data.local.TimelineMarkerEntity
import id.voca.audio.core.data.local.ValidatedMarkerType

/**
 * Label marker yang ditampilkan. Marker otomatis (jeda panjang dari sistem dan penanda bagian)
 * disimpan tanpa label, lalu dirender dari tipe dan datanya supaya mengikuti bahasa sistem.
 * Catatan pengguna tampil apa adanya. [sectionNumber] adalah urutan penanda bagian (mulai dari 1).
 */
fun TimelineMarkerEntity.displayLabel(context: Context, sectionNumber: Int?): String {
    if (label.isNotBlank()) return label
    return when {
        type == ValidatedMarkerType.LONG_PAUSE.name && source == MarkerSource.SYSTEM.name ->
            context.getString(R.string.marker_long_pause_fmt, durationMs / 1000.0)
        type == ValidatedMarkerType.SECTION_MARKER.name ->
            context.getString(R.string.marker_section_fmt, sectionNumber ?: 1)
        else -> ""
    }
}

@Composable
fun TimelineMarkerEntity.displayLabel(sectionNumber: Int?): String =
    displayLabel(LocalContext.current, sectionNumber)
