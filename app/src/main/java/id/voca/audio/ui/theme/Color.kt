package id.voca.audio.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Satu skema warna lengkap. Ada empat: Studio dan Paper, masing-masing terang dan gelap.
 * Studio gelap dan Paper terang berasal dari mockup yang dipilih. Studio terang dan
 * Paper gelap diturunkan dari token yang sama. Pasangan teks dijaga minimal 4,5:1 oleh
 * `PaletteContrastTest`, dan garis tepi minimal 3:1.
 */
data class VocaPalette(
    val dark: Boolean,
    val background: Color,
    val onBackground: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val onSurfaceMuted: Color,
    val outline: Color,
    val outlineVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val record: Color,
    val onRecord: Color,
    val error: Color,
    val onError: Color,
)

object VocaPalettes {
    val StudioDark = VocaPalette(
        dark = true,
        background = Color(0xFF17140F),
        onBackground = Color(0xFFF2EBDD),
        surface = Color(0xFF221E18),
        surfaceHigh = Color(0xFF2C261D),
        surfaceHighest = Color(0xFF352E23),
        onSurfaceMuted = Color(0xFFA8A090),
        outline = Color(0xFF7A705F),
        outlineVariant = Color(0xFF332D24),
        primary = Color(0xFFF5A524),
        onPrimary = Color(0xFF17140F),
        primaryContainer = Color(0xFF3A2B12),
        onPrimaryContainer = Color(0xFFFFD99A),
        secondary = Color(0xFFC9BFA9),
        onSecondary = Color(0xFF17140F),
        secondaryContainer = Color(0xFF2C261D),
        onSecondaryContainer = Color(0xFFF2EBDD),
        record = Color(0xFFFF5A4F),
        onRecord = Color(0xFF17140F),
        error = Color(0xFFFF8A80),
        onError = Color(0xFF2B0A07),
    )

    val StudioLight = VocaPalette(
        dark = false,
        background = Color(0xFFFAF5EA),
        onBackground = Color(0xFF1E1A13),
        surface = Color(0xFFF1EADB),
        surfaceHigh = Color(0xFFE8DFCB),
        surfaceHighest = Color(0xFFDFD4BC),
        onSurfaceMuted = Color(0xFF5F5747),
        outline = Color(0xFF857858),
        outlineVariant = Color(0xFFD9CFB9),
        primary = Color(0xFF8A5200),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDDA8),
        onPrimaryContainer = Color(0xFF2B1A00),
        secondary = Color(0xFF5C4F36),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE8DFCB),
        onSecondaryContainer = Color(0xFF2B2415),
        record = Color(0xFFA82923),
        onRecord = Color(0xFFFFFFFF),
        error = Color(0xFFB3261E),
        onError = Color(0xFFFFFFFF),
    )

    val PaperLight = VocaPalette(
        dark = false,
        background = Color(0xFFF6F1E7),
        onBackground = Color(0xFF1F1B16),
        surface = Color(0xFFFBF8F1),
        surfaceHigh = Color(0xFFEFE8D8),
        surfaceHighest = Color(0xFFE6DDC9),
        onSurfaceMuted = Color(0xFF6B6358),
        outline = Color(0xFF8B8272),
        outlineVariant = Color(0xFFDDD3C0),
        primary = Color(0xFF1F1B16),
        onPrimary = Color(0xFFF6F1E7),
        primaryContainer = Color(0xFFD9E8E4),
        onPrimaryContainer = Color(0xFF0E3330),
        secondary = Color(0xFF1F5F5B),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD9E8E4),
        onSecondaryContainer = Color(0xFF0E3330),
        record = Color(0xFFAE3A19),
        onRecord = Color(0xFFFFFFFF),
        error = Color(0xFFB3261E),
        onError = Color(0xFFFFFFFF),
    )

    val PaperDark = VocaPalette(
        dark = true,
        background = Color(0xFF181613),
        onBackground = Color(0xFFEDE6D8),
        surface = Color(0xFF201D19),
        surfaceHigh = Color(0xFF2A2621),
        surfaceHighest = Color(0xFF34302A),
        onSurfaceMuted = Color(0xFFA59D8E),
        outline = Color(0xFF7A7366),
        outlineVariant = Color(0xFF3A352D),
        primary = Color(0xFFEDE6D8),
        onPrimary = Color(0xFF181613),
        primaryContainer = Color(0xFF1F3F3C),
        onPrimaryContainer = Color(0xFFBFE6E0),
        secondary = Color(0xFF7FC4BC),
        onSecondary = Color(0xFF0B2B28),
        secondaryContainer = Color(0xFF1F3F3C),
        onSecondaryContainer = Color(0xFFBFE6E0),
        record = Color(0xFFF0825F),
        onRecord = Color(0xFF181613),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF3A0905),
    )

    fun of(style: ResolvedStyle, dark: Boolean): VocaPalette = when (style) {
        ResolvedStyle.STUDIO -> if (dark) StudioDark else StudioLight
        ResolvedStyle.PAPER -> if (dark) PaperDark else PaperLight
    }

    val all: List<Pair<String, VocaPalette>> = listOf(
        "Studio gelap" to StudioDark,
        "Studio terang" to StudioLight,
        "Paper terang" to PaperLight,
        "Paper gelap" to PaperDark,
    )
}

// Warna semantik marker tervalidasi pada waveform Review
object VocaMarkerColors {
    fun longPause(dark: Boolean): Color = if (dark) Color(0xFF9A94FF) else Color(0xFF4F46E5)
    fun userNote(dark: Boolean): Color = if (dark) Color(0xFF16A34A) else Color(0xFF0F7A35)
}
