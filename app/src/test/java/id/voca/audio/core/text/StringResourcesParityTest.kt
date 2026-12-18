package id.voca.audio.core.text

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Menjaga terjemahan English tetap sejajar dengan string Indonesia: nama sama, argumen format sama.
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

    private fun args(text: String): List<String> =
        argPattern.findAll(text).map { it.groupValues[1] + it.value.last() }.sorted().toList()

    @Test
    fun englishHasSameKeysAsIndonesian() {
        val id = load("src/main/res/values/strings.xml")
        val en = load("src/main/res/values-en/strings.xml")
        assertEquals("Key hilang di values-en", emptyList<String>(), (id.keys - en.keys).sorted())
        assertEquals("Key berlebih di values-en", emptyList<String>(), (en.keys - id.keys).sorted())
    }

    @Test
    fun englishKeepsSameFormatArguments() {
        val id = load("src/main/res/values/strings.xml")
        val en = load("src/main/res/values-en/strings.xml")
        val mismatches = id.keys
            .filter { it in en && args(id.getValue(it)) != args(en.getValue(it)) }
            .map { "$it: id=${args(id.getValue(it))} en=${args(en.getValue(it))}" }
        assertEquals("Argumen format tidak sama", emptyList<String>(), mismatches)
    }
}
