package id.voca.audio.core.audio.importer

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SampleMelodyTest {
    @Test fun bundledSampleCanBeOpenedMoreThanOnce() {
        val sample = sampleMelody("Last Sketch") { File("src/main/res/raw/sketsa_terakhir.flac").inputStream() }
        assertEquals("Last Sketch.flac", sample.displayName)
        val bytes = sample.open().use { it.readBytes() }
        assertEquals("fLaC", String(bytes, 0, 4, Charsets.US_ASCII))
        assertArrayEquals(bytes, sample.open().use { it.readBytes() })
    }
}
