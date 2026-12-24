package id.voca.audio.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Satu skema warna lengkap untuk Pensl. Ada dua tema sesuai D-091:
 * - Kertas & Pensil (mode terang): kertas hangat, goresan grafit, aksen warna pensil lembut.
 * - Papan Tulis & Kapur (mode gelap): papan tulis abu arang, goresan kapur, aksen kapur lembut.
 * Pasangan teks dijaga minimal 4,5:1 oleh `PaletteContrastTest`, dan garis tepi minimal 3:1.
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
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val record: Color,
    val onRecord: Color,
    val error: Color,
    val onError: Color,
)

object VocaPalettes {
    val PaperPencil = VocaPalette(
        dark = false,
        background = Color(0xFFF7F3EA),
        onBackground = Color(0xFF1E1D1A),
        surface = Color(0xFFFCF9F2),
        surfaceHigh = Color(0xFFEBE4D5),
        surfaceHighest = Color(0xFFDFD6C4),
        onSurfaceMuted = Color(0xFF59554D),
        outline = Color(0xFF7A7469),
        outlineVariant = Color(0xFFD8D0C0),
        primary = Color(0xFF23211E),
        onPrimary = Color(0xFFFAF7F0),
        primaryContainer = Color(0xFFDCE7F0),
        onPrimaryContainer = Color(0xFF162C3D),
        secondary = Color(0xFF2B547E),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE4E8DF),
        onSecondaryContainer = Color(0xFF1F2D21),
        tertiary = Color(0xFF7A4E10),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFF2E4C8),
        onTertiaryContainer = Color(0xFF3B2608),
        record = Color(0xFFAE2D22),
        onRecord = Color(0xFFFFFFFF),
        error = Color(0xFFAE2D22),
        onError = Color(0xFFFFFFFF),
    )

    val Chalkboard = VocaPalette(
        dark = true,
        background = Color(0xFF1D1F21),
        onBackground = Color(0xFFF0EDE6),
        surface = Color(0xFF25282B),
        surfaceHigh = Color(0xFF2F3337),
        surfaceHighest = Color(0xFF3A3F44),
        onSurfaceMuted = Color(0xFFB5B2A8),
        outline = Color(0xFF84888C),
        outlineVariant = Color(0xFF3D4147),
        primary = Color(0xFFF0EDE6),
        onPrimary = Color(0xFF1D1F21),
        primaryContainer = Color(0xFF2D3D4A),
        onPrimaryContainer = Color(0xFFD6EAF8),
        secondary = Color(0xFF8EC5E8),
        onSecondary = Color(0xFF122330),
        secondaryContainer = Color(0xFF2E3A34),
        onSecondaryContainer = Color(0xFFD6E8DC),
        tertiary = Color(0xFFE8C574),
        onTertiary = Color(0xFF291F08),
        tertiaryContainer = Color(0xFF3E3626),
        onTertiaryContainer = Color(0xFFF5E1B0),
        record = Color(0xFFF78C83),
        onRecord = Color(0xFF2B0D0B),
        error = Color(0xFFFFA49C),
        onError = Color(0xFF320A07),
    )

    fun of(dark: Boolean): VocaPalette = if (dark) Chalkboard else PaperPencil

    val all: List<Pair<String, VocaPalette>> = listOf(
        "Kertas & Pensil (terang)" to PaperPencil,
        "Papan Tulis & Kapur (gelap)" to Chalkboard,
    )
}

// Warna semantik marker tervalidasi pada waveform Review
object VocaMarkerColors {
    fun longPause(dark: Boolean): Color = if (dark) Color(0xFF9A94FF) else Color(0xFF4F46E5)
    fun userNote(dark: Boolean): Color = if (dark) Color(0xFF16A34A) else Color(0xFF0F7A35)
}
