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

private val Newsreader = FontFamily(
    variable(R.font.newsreader, 500),
    variable(R.font.newsreader, 600),
    variable(R.font.newsreader_italic, 500, FontStyle.Italic),
    variable(R.font.newsreader_italic, 600, FontStyle.Italic),
)

private val InstrumentSans = FontFamily(
    variable(R.font.instrument_sans, 400),
    variable(R.font.instrument_sans, 500),
    variable(R.font.instrument_sans, 600),
)

/** Skala tipografi Pensl: Newsreader untuk judul berasa buku sketsa, Instrument Sans untuk UI. */
fun vocaTypography(): Typography {
    val base = Typography()
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = Newsreader, fontWeight = FontWeight.Medium, letterSpacing = (-0.015).em),
        displayMedium = base.displayMedium.copy(fontFamily = Newsreader, fontWeight = FontWeight.Medium, letterSpacing = (-0.015).em),
        displaySmall = base.displaySmall.copy(fontFamily = Newsreader, fontWeight = FontWeight.Medium, letterSpacing = (-0.015).em),
        headlineLarge = base.headlineLarge.copy(fontFamily = Newsreader, fontWeight = FontWeight.Medium, fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-0.015).em),
        headlineMedium = base.headlineMedium.copy(fontFamily = Newsreader, fontWeight = FontWeight.Medium, fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.01).em),
        headlineSmall = base.headlineSmall.copy(fontFamily = Newsreader, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 30.sp),
        titleLarge = base.titleLarge.copy(fontFamily = Newsreader, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
        titleMedium = base.titleMedium.copy(fontFamily = Newsreader, fontWeight = FontWeight.Medium, fontSize = 19.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
        titleSmall = base.titleSmall.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.Normal),
        bodyMedium = base.bodyMedium.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.Normal),
        bodySmall = base.bodySmall.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.Normal),
        labelLarge = base.labelLarge.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.Medium),
        labelSmall = base.labelSmall.copy(fontFamily = InstrumentSans, fontWeight = FontWeight.Medium, letterSpacing = 0.04.em),
    )
}

/** Gaya angka tabular untuk timer, durasi, dan meter agar lebar digit tetap stabil. */
fun vocaNumericStyle(): TextStyle =
    TextStyle(fontFamily = InstrumentSans, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
