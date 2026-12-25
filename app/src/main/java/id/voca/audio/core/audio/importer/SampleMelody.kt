package id.voca.audio.core.audio.importer

import java.io.InputStream

/** Sampel piano delapan detik di res/raw. Setiap impor membaca stream baru. */
internal fun sampleMelody(title: String, open: () -> InputStream): ImportSource =
    ImportSource("$title.flac", null, open)
