package id.voca.audio.ui.theme

/**
 * Mode tampilan yang dipilih pengguna:
 * - SYSTEM: Kertas & Pensil saat terang, Papan Tulis & Kapur saat gelap.
 * - LIGHT: selalu Kertas & Pensil.
 * - DARK: selalu Papan Tulis & Kapur.
 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Appearance(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val reduceMotion: Boolean = false,
) {
    fun resolveDark(systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
}
