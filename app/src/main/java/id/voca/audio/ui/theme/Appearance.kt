package id.voca.audio.ui.theme

/** Mode terang/gelap yang dipilih pengguna. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Gaya tema. AUTO memakai Paper untuk mode terang dan Studio untuk mode gelap.
 * STUDIO dan PAPER bisa dipasangkan dengan mode terang atau gelap mana pun.
 */
enum class ThemeStyle { AUTO, STUDIO, PAPER }

/** Gaya yang benar-benar dipakai setelah AUTO diselesaikan. */
enum class ResolvedStyle { STUDIO, PAPER }

data class Appearance(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val style: ThemeStyle = ThemeStyle.AUTO,
) {
    fun resolveDark(systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    fun resolveStyle(dark: Boolean): ResolvedStyle = when (style) {
        ThemeStyle.STUDIO -> ResolvedStyle.STUDIO
        ThemeStyle.PAPER -> ResolvedStyle.PAPER
        ThemeStyle.AUTO -> if (dark) ResolvedStyle.STUDIO else ResolvedStyle.PAPER
    }
}
