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

private val SpaceGrotesk = FontFamily(
    variable(R.font.space_grotesk, 400),
    variable(R.font.space_grotesk, 500),
    variable(R.font.space_grotesk, 700),
)

private val JetBrainsMono = FontFamily(
    variable(R.font.jetbrains_mono, 500),
    variable(R.font.jetbrains_mono, 700),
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

/** Skala tipografi Material 3 untuk satu gaya. */
fun vocaTypography(style: ResolvedStyle): Typography {
    val base = Typography()
    return when (style) {
        ResolvedStyle.STUDIO -> base.copy(
            displayLarge = base.displayLarge.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em),
            displayMedium = base.displayMedium.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em),
            displaySmall = base.displaySmall.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em),
            headlineLarge = base.headlineLarge.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 38.sp, letterSpacing = (-0.02).em),
            headlineMedium = base.headlineMedium.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.02).em),
            headlineSmall = base.headlineSmall.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.01).em),
            titleLarge = base.titleLarge.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold),
            titleMedium = base.titleMedium.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium),
            titleSmall = base.titleSmall.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium),
            bodyLarge = base.bodyLarge.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Normal),
            bodyMedium = base.bodyMedium.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Normal),
            bodySmall = base.bodySmall.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Normal),
            labelLarge = base.labelLarge.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold),
            labelMedium = base.labelMedium.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium),
            labelSmall = base.labelSmall.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium, letterSpacing = 0.1.em),
        )

        ResolvedStyle.PAPER -> base.copy(
            displayLarge = base.displayLarge.copy(fontFamily = Newsreader, fontWeight = FontWeight.Medium, letterSpacing = (-0.015).em),
            displayMedium = base.displayMedium.copy(fontFamily = Newsreader, fontWeight = FontWeight.Medium, letterSpacing = (-0.015).em),
            displaySmall = base.displaySmall.copy(fontFamily = Newsreader, fontWeight = FontWeight.Medium, letterSpacing = (-0.015).em),
            headlineLarge = base.headlineLarge.copy(fontFamily = Newsreader, fontWeight = FontWeight.Medium, fontSize = 42.sp, lineHeight = 44.sp, letterSpacing = (-0.015).em),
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
}

/**
 * Gaya angka untuk timer, durasi, dan meter. Studio memakai monospace, Paper memakai
 * angka tabular dari Instrument Sans supaya lebar digit tidak bergeser saat berubah.
 */
fun vocaNumericStyle(style: ResolvedStyle): TextStyle = when (style) {
    ResolvedStyle.STUDIO -> TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
    ResolvedStyle.PAPER -> TextStyle(fontFamily = InstrumentSans, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
}
