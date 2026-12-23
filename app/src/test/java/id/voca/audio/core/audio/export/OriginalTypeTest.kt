package id.voca.audio.core.audio.export

import org.junit.Assert.assertEquals
import org.junit.Test

class OriginalTypeTest {
    private fun extensionOf(head: String) = originalType(head.toByteArray(Charsets.ISO_8859_1)).extension

    @Test
    fun known_containers_are_recognised_by_their_first_bytes() {
        assertEquals("wav", extensionOf("RIFF\u0010\u0000\u0000\u0000WAVE"))
        assertEquals("mp3", extensionOf("ID3\u0004\u0000"))
        assertEquals("mp3", extensionOf("\u00FF\u00FB\u0090\u0000"))
        assertEquals("aac", extensionOf("\u00FF\u00F1\u0050\u0080"))
        assertEquals("flac", extensionOf("fLaC\u0000"))
        assertEquals("ogg", extensionOf("OggS\u0000"))
        assertEquals("m4a", extensionOf("\u0000\u0000\u0000\u0020ftypM4A "))
        assertEquals("mp4", extensionOf("\u0000\u0000\u0000\u0018ftypisom"))
        assertEquals("3gp", extensionOf("\u0000\u0000\u0000\u0018ftyp3gp4"))
        assertEquals("mkv", extensionOf("\u001A\u0045\u00DF\u00A3"))
        assertEquals("amr", extensionOf("#!AMR\n"))
    }

    @Test
    fun anything_else_stays_generic() {
        assertEquals("bin", extensionOf(""))
        assertEquals("bin", extensionOf("RIFF\u0000\u0000\u0000\u0000AVI "))
        assertEquals("bin", extensionOf("halo dunia"))
        assertEquals("application/octet-stream", originalType(ByteArray(0)).mimeType)
    }
}
