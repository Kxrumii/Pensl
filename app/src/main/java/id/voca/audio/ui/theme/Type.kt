package id.voca.audio.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.voca.audio.R

@OptIn(ExperimentalTextApi::class)
/** Font variabel yang dibundel (lisensi SIL OFL 1.1, teksnya ada di `res/raw/font_licenses.txt`). */
private fun variable(res: Int, weight: Int, style: FontStyle = FontStyle.Normal): Font =
    Font(
        resId = res,
        weight = FontWeight(weight),
        style = style,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
    )

/** Font tulisan tangan sketsa (SIL OFL 1.1, lisensi di `res/raw/font_licenses.txt`). */
val ArchitectsDaughter = FontFamily(
    Font(R.font.architects_daughter, FontWeight.Normal),
)

private val InstrumentSans = FontFamily(
    variable(R.font.instrument_sans, 400),
    variable(R.font.instrument_sans, 500),
    variable(R.font.instrument_sans, 600),
)

/**
 * Skala tipografi Pensl (Opsi B — Ekspresif):
 * - `Architects Daughter` untuk judul, nama project, nama bagian, chip preset, label node, dan tombol utama.
 * - `Instrument Sans` (tabular) untuk teks isi, deskripsi, error, angka durasi/dB/Hz, dan kontrol kecil.
 */
fun vocaTypography(): Typography {
    val base = Typography()
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = ArchitectsDaughter, fontWeight = FontWeight.Normal, letterSpacing = 0.01.em),
        displayMedium = base.displayMedium.copy(fontFamily = ArchitectsDaughter, fontWeight = FontWeight.Normal, letterSpacing = 0.01.em),
        displaySmall = base.displaySmall.copy(fontFamily = ArchitectsDaughter, fontWeight = FontWeight.Normal, letterSpacing = 0.01.em),
        headlineLarge = base.headlineLarge.copy(fontFamily = ArchitectsDaughter, fontWeight = FontWeight.Normal, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = 0.01.em),
        headlineMedium = base.headlineMedium.copy(fontFamily = ArchitectsDaughter, fontWeight = FontWeight.Normal, fontSize = 29.sp, lineHeight = 35.sp, letterSpacing = 0.01.em),
        headlineSmall = base.headlineSmall.copy(fontFamily = ArchitectsDaughter, fontWeight = FontWeight.Normal, fontSize = 24.sp, lineHeight = 30.sp),
        titleLarge = base.titleLarge.copy(fontFamily = ArchitectsDaughter, fontWeight = FontWeight.Normal, fontSize = 20.sp, lineHeight = 26.sp),
        titleMedium = base.titleMedium.copy(fontFamily = ArchitectsDaughter, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 23.sp, letterSpacing = 0.01.em),
        titleSmall = base.titleSmall.copy(fontFamily = ArchitectsDaughter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.01.em),
        bodyLarge = base.bodyLarge.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.Normal),
        bodyMedium = base.bodyMedium.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.Normal),
        bodySmall = base.bodySmall.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.Normal),
        labelLarge = base.labelLarge.copy(fontFamily = ArchitectsDaughter, fontWeight = FontWeight.Normal, fontSize = 14.sp, letterSpacing = 0.01.em),
        labelMedium = base.labelMedium.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.Medium),
        labelSmall = base.labelSmall.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.Medium, letterSpacing = 0.04.em),
    )
}

/** Gaya angka tabular untuk timer, durasi, dan meter agar lebar digit tetap stabil. */
fun vocaNumericStyle(): TextStyle =
    TextStyle(fontFamily = InstrumentSans, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
