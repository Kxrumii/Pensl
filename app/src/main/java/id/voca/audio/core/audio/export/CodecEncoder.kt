package id.voca.audio.core.audio.export

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import id.voca.audio.core.audio.export.tags.FlacTags
import id.voca.audio.core.audio.export.tags.Id3Tag
import id.voca.audio.core.audio.export.tags.Mp4Tags
import id.voca.audio.core.audio.export.tags.OpusTags
import id.voca.engine.Mp3Encoder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Satu cara menulis [PcmSource] menjadi berkas. Sumber sudah pada rate dan channel yang diminta. */
fun interface EncodePath {
    fun encode(
        source: PcmSource,
        out: File,
        settings: ExportSettings,
        metadata: AudioMetadata?,
        dither: Boolean,
        onProgress: (Float) -> Unit,
        checkCancelled: () -> Unit,
    )
}

/** Menulis audio sesuai [ExportSettings]. Gagal atau batal tidak meninggalkan berkas. */
class AudioEncoder(
    private val wav: EncodePath = WavPath,
    private val mp3: EncodePath = Mp3Path,
    private val mediaCodec: EncodePath = MediaCodecPath,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * [dither] berlaku saat hasilnya 16-bit. Matikan hanya untuk audio yang tidak diolah sama sekali, supaya
     * sumber 16-bit keluar persis sama.
     */
    suspend fun encode(
        source: PcmSource,
        out: File,
        settings: ExportSettings,
        metadata: AudioMetadata?,
        dither: Boolean = true,
        onProgress: (Float) -> Unit,
    ) = withContext(dispatcher) {
        val path = when (settings.codec) {
            ExportCodec.WAV -> wav
            ExportCodec.MP3 -> mp3
            ExportCodec.FLAC, ExportCodec.AAC, ExportCodec.OPUS -> mediaCodec
        }
        var finished = false
        try {
            path.encode(source, out, settings, metadata, dither, onProgress) { ensureActive() }
            finished = true
        } finally {
            if (!finished) out.delete()
        }
    }
}

/** Apakah perangkat punya encoder untuk [mime]. */
fun hasEncoder(mime: String): Boolean =
    MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
        info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
    }

private val WavPath = EncodePath { source, out, settings, metadata, dither, onProgress, checkCancelled ->
    WavWriter.write(
        source, out, settings.bitDepth,
        dither = dither && settings.bitDepth == BitDepth.PCM16,
        metadata = metadata,
        onProgress = onProgress,
        checkCancelled = checkCancelled,
    )
}

private const val MP3_BLOCK_FRAMES = 4_096

private val Mp3Path = EncodePath { source, out, settings, metadata, _, onProgress, checkCancelled ->
    val tag = metadata?.let(Id3Tag::bytes) ?: ByteArray(0)
    Mp3Encoder(source.sampleRate, source.channels, settings.bitrateKbps, settings.vbrQuality).use { encoder ->
        out.outputStream().buffered().use { output ->
            output.write(tag)
            val block = FloatArray(MP3_BLOCK_FRAMES * source.channels)
            var done = 0L
            while (true) {
                checkCancelled()
                val frames = source.read(block)
                if (frames == 0) break
                output.write(encoder.encode(block, frames))
                done += frames
                if (source.totalFrames > 0) onProgress(minOf(1f, done.toFloat() / source.totalFrames))
            }
            output.write(encoder.finish())
        }
        // Panjang dan tabel seek baru diketahui sesudah semua frame tertulis.
        val header = encoder.headerFrame()
        if (header.isNotEmpty()) {
            RandomAccessFile(out, "rw").use {
                it.seek(tag.size.toLong())
                it.write(header)
            }
        }
    }
    onProgress(1f)
}

private const val CODEC_TIMEOUT_US = 10_000L

/** Codec yang tidak menerima maupun mengeluarkan apa pun selama ini dianggap macet. */
private const val MAX_STALLS = 1_000

private val MediaCodecPath = EncodePath { source, out, settings, metadata, dither, onProgress, checkCancelled ->
    val codec = MediaCodec.createEncoderByType(checkNotNull(settings.codec.encoderMime))
    var sink: EncodedSink? = null
    var frames = 0L
    try {
        codec.configure(formatFor(source, settings), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        sink = sinkFor(out, settings.codec)
        frames = pump(codec, sink, source, dither, onProgress, checkCancelled)
        sink.finish()
    } finally {
        // Disk penuh bisa membuat close melempar; codec tetap harus dilepas.
        runCatching { sink?.close() }
        runCatching { codec.stop() }
        codec.release()
    }
    if (out.length() == 0L) throw IOException("hasil encoding kosong")
    // Tag ditambahkan sesudah berkasnya ditutup; encoder dan muxer Android tidak menulisnya.
    when (settings.codec) {
        ExportCodec.FLAC -> FlacTags.write(out, metadata, frames)
        ExportCodec.AAC -> metadata?.let { Mp4Tags.write(out, it) }
        ExportCodec.OPUS -> metadata?.let { OpusTags.write(out, it) }
        ExportCodec.WAV, ExportCodec.MP3 -> Unit
    }
    onProgress(1f)
}

private fun formatFor(source: PcmSource, settings: ExportSettings): MediaFormat =
    MediaFormat.createAudioFormat(settings.codec.encoderMime!!, source.sampleRate, source.channels).apply {
        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        when (settings.codec) {
            ExportCodec.AAC -> {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, settings.bitrateKbps * 1_000)
            }
            ExportCodec.OPUS -> setInteger(MediaFormat.KEY_BIT_RATE, settings.bitrateKbps * 1_000)
            ExportCodec.FLAC -> setInteger(MediaFormat.KEY_FLAC_COMPRESSION_LEVEL, 5)
            ExportCodec.WAV, ExportCodec.MP3 -> error("bukan codec MediaCodec")
        }
    }

/** Memberi PCM 16-bit ke [codec] dan menyalurkan keluarannya ke [sink] sampai selesai. Mengembalikan jumlah frame. */
private fun pump(
    codec: MediaCodec,
    sink: EncodedSink,
    source: PcmSource,
    dither: Boolean,
    onProgress: (Float) -> Unit,
    checkCancelled: () -> Unit,
): Long {
    val info = MediaCodec.BufferInfo()
    var samples = FloatArray(0)
    var framesFed = 0L
    var inputDone = false
    var stalls = 0
    while (true) {
        checkCancelled()
        var moved = false
        if (!inputDone) {
            val index = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
            if (index >= 0) {
                val buffer = codec.getInputBuffer(index)!!.order(ByteOrder.LITTLE_ENDIAN)
                buffer.clear()
                val size = buffer.remaining() / (source.channels * 2) * source.channels
                if (samples.size != size) samples = FloatArray(size)
                val frames = source.read(samples)
                val timeUs = framesFed * 1_000_000L / source.sampleRate
                if (frames == 0) {
                    codec.queueInputBuffer(index, 0, 0, timeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    for (i in 0 until frames * source.channels) {
                        val sample = if (samples[i].isNaN()) 0f else samples[i]
                        buffer.putShort(WavWriter.quantize(sample, 32_768, dither).toShort())
                    }
                    codec.queueInputBuffer(index, 0, buffer.position(), timeUs, 0)
                    framesFed += frames
                    if (source.totalFrames > 0) onProgress(minOf(1f, framesFed.toFloat() / source.totalFrames))
                }
                moved = true
            }
        }
        val index = codec.dequeueOutputBuffer(info, CODEC_TIMEOUT_US)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            sink.format(codec.outputFormat)
            moved = true
        } else if (index >= 0) {
            if (info.size > 0) {
                val buffer = codec.getOutputBuffer(index)!!
                buffer.position(info.offset).limit(info.offset + info.size)
                sink.write(buffer, info)
            }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return framesFed
            moved = true
        }
        stalls = if (moved) 0 else stalls + 1
        if (stalls > MAX_STALLS) throw IOException("encoder tidak merespons")
    }
}

/** Tujuan keluaran encoder. */
private interface EncodedSink {
    fun format(format: MediaFormat)
    fun write(buffer: ByteBuffer, info: MediaCodec.BufferInfo)
    fun finish()

    /** Aman dipanggil sesudah [finish] maupun saat gagal di tengah. */
    fun close()
}

private fun sinkFor(out: File, codec: ExportCodec): EncodedSink = when (codec) {
    ExportCodec.FLAC -> FlacSink(out)
    ExportCodec.AAC -> MuxerSink(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    ExportCodec.OPUS -> {
        // Pilihan Opus hanya muncul mulai Android 10 (ExportOptions.codecs).
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) throw IOException("Opus butuh Android 10")
        MuxerSink(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
    }
    ExportCodec.WAV, ExportCodec.MP3 -> error("bukan codec MediaCodec")
}

private class MuxerSink(out: File, container: Int) : EncodedSink {
    private val muxer = MediaMuxer(out.absolutePath, container)
    private var track = -1
    private var started = false
    private var lastTimeUs = -1L

    override fun format(format: MediaFormat) {
        track = muxer.addTrack(format)
        muxer.start()
        started = true
    }

    override fun write(buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0 || !started) return
        // Muxer menolak waktu yang tidak naik.
        if (info.presentationTimeUs <= lastTimeUs) info.presentationTimeUs = lastTimeUs + 1
        lastTimeUs = info.presentationTimeUs
        muxer.writeSampleData(track, buffer, info)
    }

    override fun finish() {
        started = false
        muxer.stop()
    }

    override fun close() {
        if (started) runCatching { muxer.stop() }
        muxer.release()
    }
}

/** FLAC tidak butuh wadah: header `fLaC` dari encoder, lalu frame-framenya. */
private class FlacSink(out: File) : EncodedSink {
    private val output = out.outputStream().buffered()
    private var header: ByteArray? = null
    private var headerWritten = false

    override fun format(format: MediaFormat) {
        if (header == null) format.getByteBuffer("csd-0")?.let { header = bytes(it.duplicate()) }
    }

    override fun write(buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
            if (!headerWritten) header = bytes(buffer)
            return
        }
        writeHeader()
        output.write(bytes(buffer))
    }

    private fun writeHeader() {
        if (headerWritten) return
        val data = header ?: throw IOException("header FLAC tidak ada")
        val magic = "fLaC".toByteArray(Charsets.US_ASCII)
        if (data.size < magic.size || !data.copyOf(magic.size).contentEquals(magic)) output.write(magic)
        output.write(data)
        headerWritten = true
    }

    private fun bytes(buffer: ByteBuffer) = ByteArray(buffer.remaining()).also { buffer.get(it) }

    override fun finish() = output.flush()

    override fun close() = output.close()
}
