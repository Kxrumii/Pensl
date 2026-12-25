package id.voca.audio.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Teks lisensi dan versi yang ditampilkan harus sama dengan LAME yang benar-benar dibangun. */
class LameLicenseTest {
    private val lame = File("../engine/src/main/cpp/third_party/lame")

    @Test
    fun the_bundled_licence_is_the_one_shipped_with_lame() {
        assertEquals(File(lame, "COPYING").readText(), File("src/main/res/raw/lame_license.txt").readText())
    }

    @Test
    fun the_shown_version_is_the_one_built() {
        val header = File(lame, "libmp3lame/version.h").readText()
        fun number(name: String) = Regex("""#\s*define\s+$name\s+(\d+)""").find(header)!!.groupValues[1]

        assertEquals("${number("LAME_MAJOR_VERSION")}.${number("LAME_MINOR_VERSION")}", LAME_VERSION)
    }
}
