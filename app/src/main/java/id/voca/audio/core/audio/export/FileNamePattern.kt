package id.voca.audio.core.audio.export

import java.time.LocalDate

/** Nama berkas hasil ekspor dari pola berisi `{judul}`, `{preset}`, dan `{tanggal}`, tanpa ekstensi. */
object FileNamePattern {
    const val DEFAULT = "{judul}"

    private const val MAX_CHARS = 120

    /** Batas nama berkas 255 byte; sisanya untuk ekstensi dan angka bila namanya bentrok. */
    private const val MAX_BYTES = 200
    private const val FALLBACK = "audio"

    private val control = Regex("""\p{Cntrl}""")
    private val forbidden = Regex("""[/\\:*?"<>|]""")
    private val spaces = Regex("""\s+""")
    private val edges = charArrayOf(' ', '-', '_', '.', '\u200D')

    fun apply(pattern: String, title: String, preset: String, date: LocalDate): String {
        val filled = pattern
            .replace("{judul}", title)
            .replace("{preset}", preset)
            .replace("{tanggal}", date.toString())
        val clean = filled.replace(control, " ").replace(forbidden, "-").replace(spaces, " ").trim(*edges)
        return cut(clean).trim(*edges).ifEmpty { FALLBACK }
    }

    /** Memotong di batas karakter utuh, supaya emoji tidak terbelah. */
    private fun cut(name: String): String {
        var end = 0
        var bytes = 0
        while (end < name.length) {
            val code = name.codePointAt(end)
            val next = end + Character.charCount(code)
            bytes += when {
                code < 0x80 -> 1
                code < 0x800 -> 2
                code < 0x10000 -> 3
                else -> 4
            }
            if (next > MAX_CHARS || bytes > MAX_BYTES) break
            end = next
        }
        return name.substring(0, end)
    }
}
