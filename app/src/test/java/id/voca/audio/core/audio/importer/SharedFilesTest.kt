package id.voca.audio.core.audio.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedFilesTest {
    private val own = setOf("app.project.kel2.fileprovider", "app.project.kel2.androidx-startup")

    private fun accept(vararg uris: String) = SharedFiles.accept(uris.toList(), own)

    @Test
    fun content_uris_from_other_apps_are_accepted_once_each() {
        val music = "content://media/external/audio/media/12"
        val chat = "content://com.chat.provider/voice/a%20b.ogg?x=1"

        assertEquals(listOf(music, chat), accept(music, chat, music))
    }

    @Test
    fun other_schemes_are_refused() {
        assertTrue(
            accept(
                "file:///data/data/app.project.kel2/databases/voca.db",
                "file:///sdcard/a.wav",
                "http://contoh.test/a.mp3",
                "android.resource://app.project.kel2/raw/a",
                "CONTENT://media/1",
                "content:/media/1",
                "/sdcard/a.wav",
                "",
            ).isEmpty(),
        )
    }

    @Test
    fun the_apps_own_provider_is_refused_however_it_is_written() {
        assertTrue(
            accept(
                "content://app.project.kel2.fileprovider/recordings/rec_1_raw.wav",
                // Android membuang "userId@" dan menerjemahkan %xx di authority sebelum mencari provider.
                "content://0@app.project.kel2.fileprovider/recordings/a.wav",
                "content://app.project.kel2%2Efileprovider/recordings/a.wav",
                "content://10%40app.project.kel2.fileprovider/a",
                "content://app.project.kel2.androidx-startup",
                // Android menganggap "\\" akhir authority, jadi ini tetap menuju provider sendiri.
                "content://app.project.kel2.fileprovider\\exports_cache/a.wav",
                "content://app.project.kel2.fileprovider\\@evil/a",
                "content://app.project.kel2.androidx-startup\\a",
                "content://media lain/1",
                "content://a@b@media/1",
                "content:///tanpa-authority",
                "content://@/a",
            ).isEmpty(),
        )
    }

    @Test
    fun a_share_is_capped() {
        val many = List(SharedFiles.MAX_FILES + 5) { "content://media/$it" }

        val accepted = SharedFiles.accept(many, own)

        assertEquals(many.take(SharedFiles.MAX_FILES), accepted)
    }
}
