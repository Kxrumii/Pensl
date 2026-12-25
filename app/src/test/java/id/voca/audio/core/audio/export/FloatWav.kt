package id.voca.audio.core.audio.export

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** WAV float 32-bit stereo 48 kHz, sama bentuknya dengan keluaran render offline. [samples] interleaved. */
fun writeFloatWav(file: File, samples: FloatArray) {
    val dataBytes = samples.size * 4
    val buffer = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put("RIFF".toByteArray()).putInt(36 + dataBytes).put("WAVE".toByteArray())
    buffer.put("fmt ".toByteArray()).putInt(16).putShort(3).putShort(2)
    buffer.putInt(48_000).putInt(48_000 * 8).putShort(8).putShort(32)
    buffer.put("data".toByteArray()).putInt(dataBytes)
    samples.forEach { buffer.putFloat(it) }
    file.writeBytes(buffer.array())
}
