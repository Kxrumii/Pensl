package id.voca.audio.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Menjaga keterbacaan di keempat skema warna (WCAG 2.1: teks 4,5:1, garis tepi 3:1). */
class PaletteContrastTest {

    private fun ratio(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun check(failures: MutableList<String>, name: String, label: String, fg: Color, bg: Color, min: Double) {
        val r = ratio(fg, bg)
        if (r < min) failures += "$name: $label = ${"%.2f".format(r)} (minimal $min)"
    }

    @Test
    fun teks_memenuhi_rasio_minimal_4_5() {
        val failures = mutableListOf<String>()
        for ((name, p) in VocaPalettes.all) {
            val surfaces = listOf("background" to p.background, "surface" to p.surface, "surfaceHigh" to p.surfaceHigh)
            for ((sn, s) in surfaces) {
                check(failures, name, "onBackground/$sn", p.onBackground, s, 4.5)
                check(failures, name, "muted/$sn", p.onSurfaceMuted, s, 4.5)
                check(failures, name, "secondary/$sn", p.secondary, s, 4.5)
                check(failures, name, "tertiary/$sn", p.tertiary, s, 4.5)
                check(failures, name, "record/$sn", p.record, s, 4.5)
                check(failures, name, "error/$sn", p.error, s, 4.5)
            }
            check(failures, name, "onPrimary/primary", p.onPrimary, p.primary, 4.5)
            check(failures, name, "onPrimaryContainer/primaryContainer", p.onPrimaryContainer, p.primaryContainer, 4.5)
            check(failures, name, "onSecondary/secondary", p.onSecondary, p.secondary, 4.5)
            check(failures, name, "onSecondaryContainer/secondaryContainer", p.onSecondaryContainer, p.secondaryContainer, 4.5)
            check(failures, name, "onTertiary/tertiary", p.onTertiary, p.tertiary, 4.5)
            check(failures, name, "onTertiaryContainer/tertiaryContainer", p.onTertiaryContainer, p.tertiaryContainer, 4.5)
            check(failures, name, "onRecord/record", p.onRecord, p.record, 4.5)
            check(failures, name, "onError/error", p.onError, p.error, 4.5)
            check(failures, name, "primary/background", p.primary, p.background, 4.5)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun garis_tepi_memenuhi_rasio_minimal_3() {
        val failures = mutableListOf<String>()
        for ((name, p) in VocaPalettes.all) {
            check(failures, name, "outline/background", p.outline, p.background, 3.0)
            check(failures, name, "outline/surface", p.outline, p.surface, 3.0)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun warna_marker_terbaca_di_latar_waveform() {
        val failures = mutableListOf<String>()
        for ((name, p) in VocaPalettes.all) {
            check(failures, name, "LongPause/surface", VocaMarkerColors.longPause(p.dark), p.surface, 3.0)
            check(failures, name, "UserNote/surface", VocaMarkerColors.userNote(p.dark), p.surface, 3.0)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
