package id.voca.audio.core.audio.importer

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** [PcmDecoder] memakai `MediaExtractor` dan `MediaCodec`. Dari berkas video hanya trek audio pertama yang dibaca. */
class MediaCodecDecoder : PcmDecoder {

    override fun open(source: File): DecodeStream = open { it.setDataSource(source.path) }

    /** Sama seperti [open] berkas, dengan sumber yang diatur pemanggil (mis. URI dari aplikasi lain). */
    fun open(setSource: (MediaExtractor) -> Unit): DecodeStream {
        val extractor = MediaExtractor()
        try {
            setSource(extractor)
            val tracks = (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
            val track = tracks.indexOfFirst { it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
            if (track < 0) throw DecodeException(DecodeException.Reason.NO_AUDIO)
            val video = tracks.any { it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
            extractor.selectTrack(track)
            val format = tracks[track]
            val stream = if (format.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_RAW) {
                RawStream(extractor, format)
            } else {
                CodecStream(extractor, format).also { it.prime() }
            }
            return object : DecodeStream by stream {
                override val hasVideo = video
            }
        } catch (e: DecodeException) {
            extractor.release()
            throw e
        } catch (e: Exception) {
            extractor.release()
            throw DecodeException(DecodeException.Reason.UNREADABLE, e)
        }
    }

    private abstract class BaseStream(protected val extractor: MediaExtractor, format: MediaFormat) : DecodeStream {
        override var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        override var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        override val durationMs =
            if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1_000L else 0L
        protected var encoding = encodingOf(format)

        override val exact16
            get() = encoding == AudioFormat.ENCODING_PCM_16BIT || encoding == AudioFormat.ENCODING_PCM_8BIT

        override fun close() = extractor.release()

        protected fun encodingOf(format: MediaFormat): Int =
            if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

        protected fun toFloats(buffer: ByteBuffer): FloatArray {
            val data = buffer.order(ByteOrder.LITTLE_ENDIAN)
            return when (encoding) {
                AudioFormat.ENCODING_PCM_16BIT -> FloatArray(data.remaining() / 2) { data.short / 32768f }
                AudioFormat.ENCODING_PCM_FLOAT -> FloatArray(data.remaining() / 4) { data.float }
                AudioFormat.ENCODING_PCM_8BIT -> FloatArray(data.remaining()) { ((data.get().toInt() and 0xFF) - 128) / 128f }
                AudioFormat.ENCODING_PCM_32BIT -> FloatArray(data.remaining() / 4) { data.int / 2147483648f }
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> FloatArray(data.remaining() / 3) {
                    val low = data.get().toInt() and 0xFF
                    val mid = data.get().toInt() and 0xFF
                    val high = data.get().toInt()
                    ((high shl 16) or (mid shl 8) or low) / 8388608f
                }
                else -> throw DecodeException(DecodeException.Reason.UNREADABLE)
            }
        }
    }

    /** WAV PCM: sampel dari extractor sudah berupa PCM, tanpa codec. */
    private class RawStream(extractor: MediaExtractor, format: MediaFormat) : BaseStream(extractor, format) {
        private val buffer = ByteBuffer.allocateDirect(
            if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                maxOf(format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE), 1 shl 16)
            } else {
                1 shl 18
            },
        )

        override fun read(): FloatArray? {
            buffer.clear()
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) return null
            buffer.position(0).limit(size)
            extractor.advance()
            return toFloats(buffer)
        }
    }

    private class CodecStream(extractor: MediaExtractor, format: MediaFormat) : BaseStream(extractor, format) {
        private val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        private val info = MediaCodec.BufferInfo()
        private var inputDone = false
        private var outputDone = false
        private var first: FloatArray? = null

        init {
            try {
                codec.configure(format, null, null, 0)
                codec.start()
            } catch (e: Exception) {
                codec.release()
                throw e
            }
        }

        /** Decode sampai potongan pertama, karena sample rate dan kanal keluaran bisa beda dari metadata (HE-AAC). */
        fun prime() {
            try {
                first = decodeNext()
            } catch (e: Exception) {
                codec.release()
                throw e
            }
        }

        override fun read(): FloatArray? {
            first?.let {
                first = null
                return it
            }
            return decodeNext()
        }

        private fun decodeNext(): FloatArray? {
            var stalls = 0
            while (!outputDone) {
                if (!inputDone) feed()
                when (val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val output = codec.outputFormat
                        sampleRate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        encoding = encodingOf(output)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        // Codec yang macet tidak boleh menggantung impor selamanya.
                        if (++stalls > MAX_STALLS) throw DecodeException(DecodeException.Reason.UNREADABLE)
                    }
                    else -> if (index >= 0) {
                        val chunk = if (info.size > 0) {
                            val buffer = codec.getOutputBuffer(index)!!
                            buffer.position(info.offset).limit(info.offset + info.size)
                            toFloats(buffer)
                        } else {
                            null
                        }
                        codec.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                        if (chunk != null) return chunk
                        stalls = 0
                    }
                }
            }
            return null
        }

        private fun feed() {
            val index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index < 0) return
            val buffer = codec.getInputBuffer(index)!!
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) {
                codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
            } else {
                codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                extractor.advance()
            }
        }

        override fun close() {
            codec.release()
            super.close()
        }

        private companion object {
            const val TIMEOUT_US = 10_000L
            const val MAX_STALLS = 500
        }
    }
}
