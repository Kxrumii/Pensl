package id.voca.audio.core.text

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Menjaga `values/` (English, bahasa default) dan `values-in/` (Indonesia) tetap sejajar: nama sama,
 * argumen format sama. Indonesia sengaja eksplisit di `values-in/` karena resource tanpa qualifier kalah
 * oleh `values-en` bila bahasa sistem perangkat English, sehingga locale aplikasi "id" tidak pernah terpakai.
 * Berjalan di JVM tanpa perangkat; direktori kerja unit test Gradle adalah modul `app`.
 */
class StringResourcesParityTest {

    private val argPattern = Regex("%(\\d+)\\$[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z]")

    private fun load(path: String): Map<String, String> {
        val file = File(path)
        assertTrue("Berkas tidak ditemukan: ${file.absolutePath}", file.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val result = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            val translatable = node.attributes.getNamedItem("translatable")?.nodeValue
            if (translatable == "false") continue
            result[node.attributes.getNamedItem("name").nodeValue] = node.textContent
        }
        return result
    }

    /** Nama plurals ke daftar argumen format dari item `other` (bentuk yang selalu ada di semua bahasa). */
    private fun loadPluralArgs(path: String): Map<String, List<String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
        val plurals = doc.getElementsByTagName("plurals")
        val result = linkedMapOf<String, List<String>>()
        for (i in 0 until plurals.length) {
            val node = plurals.item(i)
            val items = node.childNodes
            for (j in 0 until items.length) {
                val item = items.item(j)
                if (item.nodeName == "item" && item.attributes.getNamedItem("quantity")?.nodeValue == "other") {
                    result[node.attributes.getNamedItem("name").nodeValue] = args(item.textContent)
                }
            }
        }
        return result
    }

    private fun args(text: String): List<String> =
        argPattern.findAll(text).map { it.groupValues[1] + it.value.last() }.sorted().toList()

    @Test
    fun englishHasSameKeysAsIndonesian() {
        val id = load("src/main/res/values-in/strings.xml")
        val en = load("src/main/res/values/strings.xml")
        assertEquals("Key hilang di values (English, default)", emptyList<String>(), (id.keys - en.keys).sorted())
        assertEquals("Key berlebih di values (English, default)", emptyList<String>(), (en.keys - id.keys).sorted())
    }

    @Test
    fun englishKeepsSameFormatArguments() {
        val id = load("src/main/res/values-in/strings.xml")
        val en = load("src/main/res/values/strings.xml")
        val mismatches = id.keys
            .filter { it in en && args(id.getValue(it)) != args(en.getValue(it)) }
            .map { "$it: id=${args(id.getValue(it))} en=${args(en.getValue(it))}" }
        assertEquals("Argumen format tidak sama", emptyList<String>(), mismatches)
    }

    @Test
    fun pluralsExistInBothLanguagesWithSameFormatArguments() {
        val id = loadPluralArgs("src/main/res/values-in/strings.xml")
        val en = loadPluralArgs("src/main/res/values/strings.xml")
        assertEquals("Plurals tidak sama antara bahasa", id.keys.sorted(), en.keys.sorted())
        val mismatches = id.keys.filter { id.getValue(it) != en.getValue(it) }
            .map { "$it: id=${id.getValue(it)} en=${en.getValue(it)}" }
        assertEquals("Argumen plurals tidak sama", emptyList<String>(), mismatches)
    }

    @Test
    fun no_text_points_at_the_removed_history_screen() {
        val stale = listOf("src/main/res/values/strings.xml", "src/main/res/values-in/strings.xml")
            .flatMap { load(it).entries }
            .filter { "History" in it.value || "Riwayat" in it.value }
            .map { it.key }

        assertEquals(emptyList<String>(), stale)
    }

    @Test
    fun no_text_points_at_the_removed_automatic_cleanup() {
        val stale = listOf("src/main/res/values/strings.xml", "src/main/res/values-in/strings.xml")
            .flatMap { load(it).entries }
            .filter { "Clean up automatically" in it.value || "Bersihkan otomatis" in it.value }
            .map { it.key }

        assertEquals(emptyList<String>(), stale)
    }
}
