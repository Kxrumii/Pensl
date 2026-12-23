package id.voca.audio.core.audio.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FileNamePatternTest {
    private val date = LocalDate.of(2026, 3, 7)

    private fun apply(pattern: String, title: String = "Lagu", preset: String = "Pendar") =
        FileNamePattern.apply(pattern, title, preset, date)

    @Test
    fun tokens_are_filled() {
        assertEquals("Lagu - Pendar 2026-03-07", apply("{judul} - {preset} {tanggal}"))
    }

    @Test
    fun characters_that_are_not_allowed_become_dashes() {
        assertEquals("a-b-c-d-e-f-g-h-i-j", apply("{judul}", title = "a/b\\c:d*e?f\"g<h>i|j"))
        assertEquals("a b", apply("{judul}", title = "a\nb"))
    }

    @Test
    fun a_very_long_title_is_cut_without_splitting_an_emoji() {
        val name = apply("{judul}", title = "a".repeat(119) + "🌅" + "b".repeat(400))

        assertEquals("a".repeat(119), name)
        assertTrue(apply("{judul}", title = "ß".repeat(500)).length <= 120)
    }

    @Test
    fun long_names_also_fit_the_file_system_byte_limit() {
        for (title in listOf("音".repeat(500), "🌅".repeat(500))) {
            val name = apply("{judul}", title = title)
            assertTrue(name.toByteArray(Charsets.UTF_8).size <= 200)
            assertTrue(!name.last().isHighSurrogate())
        }
    }

    @Test
    fun an_empty_result_becomes_audio() {
        assertEquals("audio", apply("", title = ""))
        assertEquals("audio", apply("{judul} - {preset}", title = " ", preset = ""))
        assertEquals("audio", apply("..", title = ""))
    }

    @Test
    fun separators_left_over_by_an_empty_token_are_removed() {
        assertEquals("Lagu", apply("{judul} - {preset}", preset = ""))
        assertEquals("Lagu", apply("{preset}_{judul}", preset = ""))
        assertEquals("tersembunyi", apply(".{judul}", title = "tersembunyi"))
    }
}
