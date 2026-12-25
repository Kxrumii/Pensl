package id.voca.audio.core.audio.importer

import id.voca.engine.AudioResampler
import java.io.Closeable
import java.io.File
import java.io.IOException

class DecodeException(val reason: Reason, cause: Throwable? = null) : IOException(reason.name, cause) {
    enum class Reason { UNREADABLE, NO_AUDIO }
}

/** Membuka berkas audio atau video dan membaca trek audionya sebagai PCM float. */
interface PcmDecoder {
    /** @throws DecodeException bila berkas tidak bisa dibaca atau tidak punya trek audio */
    fun open(source: File): DecodeStream
}

interface DecodeStream : Closeable {
    val sampleRate: Int
    val channels: Int
    val hasVideo: Boolean get() = false

    /** Menurut metadata berkas; 0 bila tidak diketahui. */
    val durationMs: Long

    /** `false` bila sampelnya lebih halus dari 16-bit, sehingga keluaran 16-bit perlu dither. */
    val exact16: Boolean get() = true

    /** Potongan berikutnya, berselang-seling per kanal, atau `null` bila sudah habis. */
    fun read(): FloatArray?
}

/** Pengubah sample rate ke 48 kHz. Dipisah dari [AudioResampler] (native) supaya bisa diganti di tes JVM. */
interface RateConverter : AutoCloseable {
    fun process(interleaved: FloatArray, frames: Int): FloatArray
    fun finish(): FloatArray
}

fun nativeRateConverter(inRate: Int, channels: Int): RateConverter {
    val resampler = AudioResampler(inRate, 48_000, channels)
    return object : RateConverter {
        override fun process(interleaved: FloatArray, frames: Int) = resampler.process(interleaved, frames)
        override fun finish() = resampler.finish()
        override fun close() = resampler.close()
    }
}
