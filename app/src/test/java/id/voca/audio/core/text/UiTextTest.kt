package id.voca.audio.core.text

import org.junit.Assert.assertEquals
import org.junit.Test

class UiTextTest {
    private val strings = mapOf(
        1 to "Rekaman %1\$s berdurasi %2\$s",
        2 to "Studio",
        3 to "%1\$d menit",
    )

    private fun resolve(text: UiText): String = text.resolve(
        getString = { id, args -> String.format(strings.getValue(id), *args) },
        getQuantityString = { id, count, args -> String.format(strings.getValue(id), count, *args) },
    )

    @Test
    fun plainReturnsTheValueUnchanged() {
        assertEquals("Judul buatan pengguna", resolve(UiText.plain("Judul buatan pengguna")))
    }

    @Test
    fun resourceFillsArguments() {
        assertEquals("Rekaman Studio berdurasi 3", resolve(UiText.of(1, "Studio", 3)))
    }

    @Test
    fun nestedUiTextArgumentsAreResolvedFirst() {
        val text = UiText.of(1, UiText.of(2), UiText.Quantity(3, count = 5))
        assertEquals("Rekaman Studio berdurasi 5 menit", resolve(text))
    }

    @Test
    fun plainArgumentsKeepUserTextAsIs() {
        val text = UiText.of(1, UiText.plain("Sidang %s"), "10")
        assertEquals("Rekaman Sidang %s berdurasi 10", resolve(text))
    }
}
