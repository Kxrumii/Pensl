package id.voca.engine

/**
 * Encoder MP3 (LAME 3.100) per blok. Sampel float berselang-seling per channel. Dipakai dari satu thread: panggil
 * [encode] per blok, lalu [finish] sekali, lalu [headerFrame] untuk ditulis ulang di awal aliran, lalu [close].
 *
 * @param vbrQuality `null` = CBR pada [bitrateKbps]; selain itu VBR 0 (terbaik) sampai 9
 */
class Mp3Encoder(sampleRate: Int, private val channels: Int, bitrateKbps: Int, vbrQuality: Int? = null) : AutoCloseable {

    private var handle: Long

    init {
        handle = NativeEngine.mp3Create(sampleRate, channels, bitrateKbps, vbrQuality ?: -1)
        require(handle != 0L) { "Setelan MP3 tidak didukung: $sampleRate Hz, $channels channel, $bitrateKbps kbps" }
    }

    fun encode(interleaved: FloatArray, frames: Int): ByteArray {
        check(handle != 0L) { "Encoder sudah ditutup" }
        require(frames >= 0 && frames.toLong() * channels <= interleaved.size) { "Jumlah frame melebihi array" }
        return checkNotNull(NativeEngine.mp3Encode(handle, interleaved, frames)) { "Encode MP3 gagal" }
    }

    /** Byte sisa di ujung aliran. */
    fun finish(): ByteArray {
        check(handle != 0L) { "Encoder sudah ditutup" }
        return checkNotNull(NativeEngine.mp3Finish(handle)) { "Encode MP3 gagal" }
    }

    /** Frame Info/Xing (jeda encoder dan tabel seek) yang menimpa frame pertama aliran. Bisa kosong. */
    fun headerFrame(): ByteArray {
        check(handle != 0L) { "Encoder sudah ditutup" }
        return checkNotNull(NativeEngine.mp3Header(handle)) { "Encode MP3 gagal" }
    }

    override fun close() {
        if (handle != 0L) NativeEngine.mp3Destroy(handle)
        handle = 0L
    }
}
