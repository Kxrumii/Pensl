package id.voca.audio.core.audio.export.tags

import id.voca.audio.core.audio.export.AudioMetadata
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TagsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val metadata = AudioMetadata("Senja 🌅", artist = "Ani", album = "Demo")

    private fun file(bytes: ByteArray): File = tmp.newFile().also { it.writeBytes(bytes) }

    private fun bytes(vararg parts: Any): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach {
            when (it) {
                is ByteArray -> out.write(it)
                is String -> out.write(it.toByteArray(Charsets.ISO_8859_1))
                is Int -> out.write(it)
                else -> error("tidak dikenal")
            }
        }
        return out.toByteArray()
    }

    private fun be32(value: Int) = ByteBuffer.allocate(4).putInt(value).array()
    private fun le32(value: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    private fun ByteArray.indexOf(text: String): Int = String(this, Charsets.ISO_8859_1).indexOf(text)

    // ID3

    @Test
    fun id3_has_a_syncsafe_size_and_utf16_frames() {
        val tag = Id3Tag.bytes(metadata)

        assertEquals("ID3", String(tag, 0, 3, Charsets.US_ASCII))
        assertEquals(3, tag[3].toInt())
        val size = (6..9).fold(0) { sum, i -> (sum shl 7) or tag[i].toInt() }
        assertEquals(tag.size - 10, size)

        val at = tag.indexOf("TIT2")
        val length = ByteBuffer.wrap(tag, at + 4, 4).int
        assertEquals(1, tag[at + 10].toInt())
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0xFE.toByte()), tag.copyOfRange(at + 11, at + 13))
        assertEquals("Senja 🌅", String(tag, at + 13, length - 5, Charsets.UTF_16LE))
        assertTrue(tag.indexOf("TPE1") > 0 && tag.indexOf("TALB") > 0)
    }

    @Test
    fun id3_without_any_text_is_empty() {
        assertEquals(0, Id3Tag.bytes(AudioMetadata("")).size)
    }

    // FLAC

    private fun streamInfo(last: Boolean): ByteArray {
        val data = ByteArray(34)
        // 48 kHz, 2 channel, 16 bit, total sampel belum diisi.
        ByteBuffer.wrap(data, 10, 8).putLong((48_000L shl 44) or (1L shl 41) or (15L shl 36))
        return bytes(if (last) 0x80 else 0, 0, 0, 34, data)
    }

    private val frames = byteArrayOf(0xFF.toByte(), 0xF8.toByte(), 1, 2, 3, 4)

    @Test
    fun flac_gets_a_comment_block_after_streaminfo_and_the_total_samples() {
        val target = file(bytes("fLaC", streamInfo(last = true), frames))

        FlacTags.write(target, metadata, totalFrames = 96_000)

        val out = target.readBytes()
        assertEquals("fLaC", String(out, 0, 4, Charsets.US_ASCII))
        assertEquals(0, out[4].toInt() and 0xFF)
        assertEquals(96_000L, ByteBuffer.wrap(out, 18, 8).long and 0xFFFFFFFFFL)
        assertEquals(48_000L, ByteBuffer.wrap(out, 18, 8).long ushr 44)
        val comment = 8 + 34
        assertEquals(0x84, out[comment].toInt() and 0xFF)
        val length = ByteBuffer.wrap(out, comment, 4).int and 0xFFFFFF
        assertArrayEquals(frames, out.copyOfRange(comment + 4 + length, out.size))
        val text = String(out, comment + 4, length, Charsets.UTF_8)
        assertTrue("TITLE=Senja 🌅" in text && "ARTIST=Ani" in text && "ALBUM=Demo" in text)
    }

    @Test
    fun flac_without_metadata_only_fills_the_total_samples() {
        val original = bytes("fLaC", streamInfo(last = true), frames)
        val target = file(original)

        FlacTags.write(target, null, totalFrames = 7)

        assertEquals(original.size, target.readBytes().size)
        assertEquals(7L, ByteBuffer.wrap(target.readBytes(), 18, 8).long and 0xFFFFFFFFFL)
    }

    @Test
    fun something_that_is_not_flac_is_left_alone() {
        val original = bytes("OggS", ByteArray(40))
        val target = file(original)

        FlacTags.write(target, metadata, 10)

        assertArrayEquals(original, target.readBytes())
    }

    // MP4

    private fun box(type: String, vararg parts: Any): ByteArray {
        val body = bytes(*parts)
        return bytes(be32(body.size + 8), type, body)
    }

    private fun moov(chunkOffset: Int) =
        box("moov", box("trak", box("mdia", box("minf", box("stbl", box("stco", be32(0), be32(1), be32(chunkOffset)))))))

    private fun chunkOffset(mp4: ByteArray) = ByteBuffer.wrap(mp4, mp4.indexOf("stco") + 12, 4).int

    private fun sizeAt(mp4: ByteArray, type: String) = ByteBuffer.wrap(mp4, mp4.indexOf(type) - 4, 4).int

    private val ftyp = box("ftyp", "M4A ", be32(0))
    private val audio = byteArrayOf(9, 8, 7, 6, 5)

    @Test
    fun mp4_gets_ilst_at_the_end_of_moov_and_offsets_stay_when_mdat_comes_first() {
        val mdat = box("mdat", audio)
        val offset = ftyp.size + 8
        val target = file(bytes(ftyp, mdat, moov(offset)))

        Mp4Tags.write(target, metadata)

        val out = target.readBytes()
        assertEquals(offset, chunkOffset(out))
        assertArrayEquals(bytes(ftyp, mdat), out.copyOfRange(0, ftyp.size + mdat.size))
        assertEquals(out.size - ftyp.size - mdat.size, sizeAt(out, "moov"))
        assertTrue(out.indexOf("udta") > 0 && out.indexOf("meta") > 0 && out.indexOf("mdir") > 0)
        val name = out.indexOf("\u00A9nam")
        val data = name + 4
        val size = ByteBuffer.wrap(out, data, 4).int
        assertEquals("data", String(out, data + 4, 4, Charsets.US_ASCII))
        assertEquals("Senja 🌅", String(out, data + 16, size - 16, Charsets.UTF_8))
        assertTrue(out.indexOf("\u00A9ART") > 0 && out.indexOf("\u00A9alb") > 0)
    }

    @Test
    fun mp4_offsets_move_when_moov_comes_before_mdat() {
        val before = moov(0).size
        val offset = ftyp.size + before + 8
        val target = file(bytes(ftyp, moov(offset), box("mdat", audio)))

        Mp4Tags.write(target, metadata)

        val out = target.readBytes()
        val moved = chunkOffset(out)
        assertEquals(offset + sizeAt(out, "moov") - before, moved)
        assertArrayEquals(audio, out.copyOfRange(moved, moved + audio.size))
    }

    @Test
    fun mp4_without_moov_is_left_alone() {
        val original = bytes(ftyp, box("mdat", audio))
        val target = file(original)

        Mp4Tags.write(target, metadata)

        assertArrayEquals(original, target.readBytes())
    }

    // Ogg Opus

    /** Ditulis terpisah dari kode produksi: CRC-32 bit per bit, polinomial 0x04C11DB7 tanpa pembalikan. */
    private fun oggCrc(data: ByteArray): Int {
        var crc = 0
        for (byte in data) {
            crc = crc xor ((byte.toInt() and 0xFF) shl 24)
            repeat(8) { crc = if (crc < 0) (crc shl 1) xor 0x04C11DB7 else crc shl 1 }
        }
        return crc
    }

    private fun page(sequence: Int, type: Int, packet: ByteArray): ByteArray {
        val lacing = ByteArray(packet.size / 255 + 1) { 255.toByte() }.also { it[it.lastIndex] = (packet.size % 255).toByte() }
        val page = bytes("OggS", 0, type, ByteArray(8), le32(0x1234), le32(sequence), le32(0), lacing.size, lacing, packet)
        le32(oggCrc(page)).copyInto(page, 22)
        return page
    }

    private fun pages(ogg: ByteArray): List<ByteArray> {
        val out = mutableListOf<ByteArray>()
        var at = 0
        while (at < ogg.size) {
            assertEquals("OggS", String(ogg, at, 4, Charsets.US_ASCII))
            val segments = ogg[at + 26].toInt() and 0xFF
            val body = (0 until segments).sumOf { ogg[at + 27 + it].toInt() and 0xFF }
            out += ogg.copyOfRange(at, at + 27 + segments + body)
            at += 27 + segments + body
        }
        return out
    }

    private val head = page(0, 2, bytes("OpusHead", ByteArray(11)))
    private val oldTags = page(1, 0, bytes("OpusTags", le32(6), "libogg", le32(0)))
    private val sound = page(2, 4, ByteArray(600) { it.toByte() })

    @Test
    fun opus_tags_page_is_replaced_with_a_valid_crc() {
        val target = file(bytes(head, oldTags, sound))

        OpusTags.write(target, AudioMetadata("Senja 🌅", artist = "A".repeat(300)))

        val out = pages(target.readBytes())
        assertEquals(3, out.size)
        assertArrayEquals(head, out[0])
        assertArrayEquals(sound, out[2])
        val tags = out[1]
        val stored = ByteBuffer.wrap(tags, 22, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(oggCrc(tags.copyOf().also { ByteArray(4).copyInto(it, 22) }), stored)
        val text = String(tags, Charsets.UTF_8)
        assertTrue("libogg" in text && "TITLE=Senja 🌅" in text && "ARTIST=" + "A".repeat(300) in text)
        assertEquals(1, ByteBuffer.wrap(tags, 18, 4).order(ByteOrder.LITTLE_ENDIAN).int)
    }

    @Test
    fun opus_with_an_unexpected_second_page_is_left_alone() {
        val original = bytes(head, sound)
        val target = file(original)

        OpusTags.write(target, metadata)

        assertArrayEquals(original, target.readBytes())
    }
}
