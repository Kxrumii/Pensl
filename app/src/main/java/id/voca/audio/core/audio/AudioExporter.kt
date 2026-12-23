package id.voca.audio.core.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.provider.DocumentsContract
import id.voca.audio.core.audio.export.ExportTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Encoder M4A (AAC-LC) dan penulisan ke dokumen pilihan pengguna lewat Storage Access Framework.
 */
class AudioExporter(private val context: Context) : ExportTarget {

    override suspend fun write(file: File, uri: String) = withContext(Dispatchers.IO) {
        val output = context.contentResolver.openOutputStream(Uri.parse(uri), "wt")
            ?: throw IOException("Tidak bisa membuka dokumen tujuan")
        output.use { out ->
            FileInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
            }
        }
    }

    /** Ukuran yang tidak diketahui dianggap tidak kosong, supaya berkas lama tidak terhapus. */
    override fun isEmpty(uri: String): Boolean = runCatching {
        context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { it.statSize == 0L } ?: false
    }.getOrDefault(false)

    override fun delete(uri: String) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(uri)) }
    }

    /** WAV PCM 16-bit (mono atau stereo) menjadi M4A di [out]. */
    suspend fun encodeM4a(sourceWav: File, out: File) = withContext(Dispatchers.IO) {
        val wavStreamInfo = locatePcmData(sourceWav)
        val channels = wavStreamInfo.channels
        val bytesPerFrame = channels * 2

        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            wavStreamInfo.sampleRate,
            channels,
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var totalFramesFed = 0L
            var lastMuxedPtsUs = -1L
            var remainingPcmBytes = wavStreamInfo.dataSizeBytes
            val readChunk = ByteArray(4096)

            RandomAccessFile(sourceWav, "r").use { raf ->
                raf.seek(wavStreamInfo.dataOffsetBytes)

                while (!outputDone) {
                    ensureActive()
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            inBuf.clear()

                            if (remainingPcmBytes <= 0L) {
                                val ptsUs = (totalFramesFed * 1_000_000L) / wavStreamInfo.sampleRate
                                codec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    ptsUs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                val maxRead = minOf(inBuf.remaining().toLong(), readChunk.size.toLong(), remainingPcmBytes).toInt()
                                val alignedRead = maxRead - (maxRead % bytesPerFrame)
                                if (alignedRead > 0) {
                                    raf.readFully(readChunk, 0, alignedRead)
                                    inBuf.put(readChunk, 0, alignedRead)
                                    val ptsUs = (totalFramesFed * 1_000_000L) / wavStreamInfo.sampleRate
                                    totalFramesFed += alignedRead / bytesPerFrame
                                    remainingPcmBytes -= alignedRead.toLong()
                                    codec.queueInputBuffer(inIdx, 0, alignedRead, ptsUs, 0)
                                } else {
                                    remainingPcmBytes = 0L
                                }
                            }
                        }
                    }

                    when (val outIdx = codec.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)) {
                        MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            require(!muxerStarted) { "Muxer format changed after start" }
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        else -> {
                            if (outIdx >= 0) {
                                val outBuf = codec.getOutputBuffer(outIdx)!!
                                val isCodecConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                                if (!isCodecConfig && bufferInfo.size > 0 && muxerStarted) {
                                    if (bufferInfo.presentationTimeUs <= lastMuxedPtsUs) {
                                        bufferInfo.presentationTimeUs = lastMuxedPtsUs + 1L
                                    }
                                    lastMuxedPtsUs = bufferInfo.presentationTimeUs
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                                }
                                codec.releaseOutputBuffer(outIdx, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    outputDone = true
                                }
                            }
                        }
                    }
                }
            }

            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                muxer.stop()
                muxerStarted = false
            }
            muxer.release()
            muxer = null

            require(out.exists() && out.length() > 0L) {
                "File M4A hasil encoding kosong."
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private data class WavPcmStreamInfo(
        val sampleRate: Int,
        val channels: Int,
        val dataOffsetBytes: Long,
        val dataSizeBytes: Long,
    )

    private fun locatePcmData(file: File): WavPcmStreamInfo {
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            raf.readFully(header)
            var sampleRate = 48_000
            var channels = 1
            val chunkHeader = ByteArray(8)
            while (raf.filePointer + 8 <= raf.length()) {
                raf.readFully(chunkHeader)
                val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val size = ByteBuffer.wrap(chunkHeader, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                when (id) {
                    "fmt " -> {
                        val fmt = ByteArray(size.toInt())
                        raf.readFully(fmt)
                        sampleRate = ByteBuffer.wrap(fmt, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                        channels = ByteBuffer.wrap(fmt, 2, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
                    }
                    "data" -> {
                        return WavPcmStreamInfo(
                            sampleRate = sampleRate,
                            channels = channels,
                            dataOffsetBytes = raf.filePointer,
                            dataSizeBytes = size,
                        )
                    }
                    else -> raf.seek(raf.filePointer + size)
                }
                if (size % 2L == 1L && raf.filePointer < raf.length()) {
                    raf.seek(raf.filePointer + 1L)
                }
            }
            error("WAV data chunk tidak ditemukan di ${file.name}")
        }
    }

    companion object {
        private const val CODEC_TIMEOUT_US = 10_000L
    }
}
