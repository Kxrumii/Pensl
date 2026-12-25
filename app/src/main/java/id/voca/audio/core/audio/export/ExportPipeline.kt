package id.voca.audio.core.audio.export

import id.voca.audio.R
import id.voca.audio.core.audio.importer.DecodeException
import id.voca.audio.core.audio.importer.DecodeStream
import id.voca.audio.core.audio.importer.RateConverter
import id.voca.audio.core.text.UiText
import id.voca.engine.GraphSpec
import id.voca.engine.RenderOutcome
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/**
 * Menghasilkan satu berkas jadi dari satu [ExportJob]. Project dirender dari grafnya; berkas luar didekode apa
 * adanya. Sesudah itu: langkah master bila diminta, pengubahan rate dan channel, lalu encode.
 *
 * Berkas luar yang tidak diolah sama sekali tidak lewat float 48 kHz dan tidak diberi dither, sehingga WAV dan
 * FLAC 16-bit keluar persis sama.
 */
class ExportPipeline(
    private val plan: suspend (JobSource.Project, (Float) -> Unit) -> RenderPlan,
    private val render: suspend (GraphSpec, File, File, (Float) -> Unit) -> RenderOutcome,
    /** Membuka berkas luar. @throws DecodeException */
    private val open: (uri: String) -> DecodeStream,
    private val encoder: AudioEncoder,
    private val master: suspend (input: File, output: File, mono: Boolean, targetLufs: Double?, ceilingDbtp: Double?, onProgress: (Float) -> Unit) -> Unit,
    private val resampler: (inRate: Int, outRate: Int, channels: Int) -> RateConverter = ::engineResampler,
    private val freeBytes: () -> Long,
) {
    /** Mengembalikan berkas hasil di [workDir]. Berkas sementara lain juga ditulis di sana. */
    suspend fun produce(job: ExportJob, workDir: File, onProgress: (Float) -> Unit): File {
        val settings = ExportOptions.normalize(job.settings)
        val out = File(workDir, "hasil.${settings.codec.extension}")
        when (val source = job.source) {
            is JobSource.Project -> fromProject(source, job, settings, workDir, out, onProgress)
            is JobSource.External -> fromFile(source.uri, job, settings, workDir, out, onProgress)
        }
        return out
    }

    private suspend fun fromProject(
        project: JobSource.Project,
        job: ExportJob,
        settings: ExportSettings,
        workDir: File,
        out: File,
        onProgress: (Float) -> Unit,
    ) {
        val planned = plan(project) { onProgress(it * PLAN_END) }
        requireSpace(planned.durationMs, settings, temporaries = if (settings.needsMaster) MASTER_COPIES else 1)

        val rendered = File(workDir, "render.wav")
        val renderEnd = if (settings.needsMaster) MASTERED_RENDER_END else RENDER_END
        val outcome = id.voca.audio.core.audio.AudioLeases.acquire(planned.source).use {
            render(planned.graph, planned.source, rendered) {
                onProgress(PLAN_END + it * (renderEnd - PLAN_END))
            }
        }
        if (outcome !is RenderOutcome.Success) {
            if (outcome is RenderOutcome.Cancelled) throw CancellationException("render dibatalkan")
            throw ExportException(UiText.of(R.string.export_failed))
        }
        val audio = if (settings.needsMaster) {
            mastered(rendered, settings, workDir, planned.durationMs) {
                onProgress(renderEnd + it * (MASTER_END - renderEnd))
            }
        } else {
            rendered
        }
        val encodeStart = if (settings.needsMaster) MASTER_END else RENDER_END
        WavPcmSource(audio).prepared(settings).use {
            encoder.encode(it, out, settings, job.metadata, dither = true) { progress ->
                onProgress(encodeStart + progress * (1f - encodeStart))
            }
        }
        audio.delete()
    }

    private suspend fun fromFile(
        uri: String,
        job: ExportJob,
        settings: ExportSettings,
        workDir: File,
        out: File,
        onProgress: (Float) -> Unit,
    ) {
        try {
            val stream = open(uri)
            val decoded = DecoderPcmSource(stream)
            // Menutup ujung rantai ikut menutup sumber di dalamnya, termasuk resampler native.
            var audio: PcmSource = decoded
            try {
                if (settings.needsMaster && stream.durationMs > MAX_MASTER_MS) throw tooLongForLoudness()
                val rate = outputRate(settings, decoded.sampleRate)
                val outputSettings = settings.copy(sampleRateHz = rate)
                val outputChannels = when (settings.channels) {
                    ChannelMode.MONO -> 1
                    ChannelMode.STEREO -> 2
                    ChannelMode.SOURCE -> decoded.channels
                }
                requireSpace(
                    stream.durationMs, outputSettings,
                    temporaries = if (settings.needsMaster) MASTER_COPIES else 0,
                    outputChannels = outputChannels,
                    temporaryChannels = decoded.channels,
                )
                if (!settings.needsMaster) {
                    val untouched = stream.exact16 && rate == decoded.sampleRate && stream.channels <= 2 &&
                        !(settings.mono && decoded.channels > 1) &&
                        !(settings.channels == ChannelMode.STEREO && decoded.channels == 1)
                    audio = decoded.prepared(outputSettings).guardedReads()
                    encoder.encode(audio, out, settings, job.metadata, dither = !untouched, onProgress = onProgress)
                    requireReserve()
                    return
                }
                // Langkah master bekerja pada WAV float 48 kHz.
                val context = currentCoroutineContext()
                val copy = File(workDir, "sumber.wav")
                audio = decoded.guardedReads(limitDuration = true).resampled(ENGINE_RATE, resampler)
                WavWriter.write(
                    audio, copy, BitDepth.FLOAT32,
                    dither = false,
                    metadata = null,
                    onProgress = { onProgress(it * DECODE_END) },
                    checkCancelled = { context.ensureActive() },
                )
                val durationMs = WavPcmSource(copy).use { it.totalFrames * 1_000 / it.sampleRate }
                requireSpace(
                    durationMs, outputSettings,
                    temporaries = MASTER_COPIES - 1,
                    outputChannels = outputChannels,
                    temporaryChannels = decoded.channels,
                )
                var nextSpaceCheck = System.nanoTime()
                val mastered = mastered(copy, settings, workDir, durationMs) {
                    val now = System.nanoTime()
                    if (now - nextSpaceCheck >= 0) {
                        requireReserve()
                        nextSpaceCheck = now + SPACE_CHECK_NS
                    }
                    onProgress(DECODE_END + it * (MASTER_FILE_END - DECODE_END))
                }
                WavPcmSource(mastered).prepared(outputSettings).guardedReads().use { source ->
                    encoder.encode(source, out, settings, job.metadata, dither = true) {
                        onProgress(MASTER_FILE_END + it * (1f - MASTER_FILE_END))
                    }
                }
                requireReserve()
                mastered.delete()
            } finally {
                audio.close()
            }
        } catch (e: DecodeException) {
            val message = if (e.reason == DecodeException.Reason.NO_AUDIO) R.string.import_no_audio else R.string.import_unreadable
            throw ExportException(UiText.of(message))
        }
    }

    private suspend fun mastered(
        input: File,
        settings: ExportSettings,
        workDir: File,
        durationMs: Long,
        onProgress: (Float) -> Unit,
    ): File {
        if (durationMs > MAX_MASTER_MS) throw tooLongForLoudness()
        val output = File(workDir, "master.wav")
        master(input, output, settings.mono, settings.loudness.lufs, settings.ceilingDbtp, onProgress)
        input.delete()
        return output
    }

    /** Penyesuaian kanal dan rate tujuan. Rate 0 berarti dibiarkan. */
    private fun PcmSource.prepared(settings: ExportSettings): PcmSource {
        val shaped = when (settings.channels) {
            ChannelMode.MONO -> downmixed()
            ChannelMode.STEREO -> upmixedToStereo()
            ChannelMode.SOURCE -> this
        }
        val rate = if (settings.sampleRateHz == 0) shaped.sampleRate else settings.sampleRateHz
        return shaped.resampled(rate, resampler)
    }

    /** "Sama dengan sumber" hanya bila formatnya bisa menyimpan rate itu; WAV dan FLAC menerima rate apa pun. */
    private fun outputRate(settings: ExportSettings, sourceRate: Int): Int = when {
        settings.sampleRateHz != 0 -> settings.sampleRateHz
        settings.codec == ExportCodec.WAV || settings.codec == ExportCodec.FLAC -> sourceRate
        sourceRate in ExportOptions.sampleRates(settings.codec) -> sourceRate
        else -> ENGINE_RATE
    }

    /** [temporaries] adalah jumlah salinan float 48 kHz yang masih harus dibuat. */
    private fun requireSpace(
        durationMs: Long,
        settings: ExportSettings,
        temporaries: Int,
        outputChannels: Int = if (settings.mono) 1 else 2,
        temporaryChannels: Int = 2,
    ) {
        val rate = if (settings.sampleRateHz == 0) ENGINE_RATE else settings.sampleRateHz
        val outputBytesPerSecond = when (settings.codec) {
            ExportCodec.WAV -> rate.toLong() * outputChannels * when (settings.bitDepth) {
                BitDepth.PCM16 -> 2
                BitDepth.PCM24 -> 3
                BitDepth.FLOAT32 -> 4
            }
            ExportCodec.FLAC -> rate.toLong() * outputChannels * 2
            ExportCodec.AAC, ExportCodec.OPUS, ExportCodec.MP3 -> settings.bitrateKbps * 125L
        }
        val temporaryBytesPerSecond = temporaries * ENGINE_RATE.toLong() * temporaryChannels * Float.SIZE_BYTES
        val needed = durationMs.coerceAtLeast(0) / 1_000.0 * (temporaryBytesPerSecond + outputBytesPerSecond) + SPARE_BYTES
        if (freeBytes() < needed) throw noSpace()
    }

    private fun PcmSource.guardedReads(limitDuration: Boolean = false): PcmSource {
        val source = this
        return object : PcmSource by source {
            private var totalRead = 0L
            private var nextSpaceCheck = 0L
            private val maxFrames = MAX_MASTER_MS * sampleRate / 1_000

            override fun read(buffer: FloatArray): Int {
                val frames = source.read(buffer)
                totalRead += frames
                if (limitDuration && totalRead > maxFrames) throw tooLongForLoudness()
                if (frames == 0 || totalRead >= nextSpaceCheck) {
                    requireReserve()
                    nextSpaceCheck = totalRead + sampleRate
                }
                return frames
            }
        }
    }

    private fun requireReserve() {
        if (freeBytes() < SPARE_BYTES) throw noSpace()
    }

    private fun noSpace() = ExportException(UiText.of(R.string.export_no_space))

    private fun tooLongForLoudness() = ExportException(UiText.of(R.string.export_loudness_too_long))

    private val ExportSettings.needsMaster: Boolean get() = loudness.lufs != null || ceilingDbtp != null

    private companion object {
        const val ENGINE_RATE = 48_000
        const val SPARE_BYTES = 50L shl 20
        const val SPACE_CHECK_NS = 500_000_000L

        /** Masukan master, hasil putaran pertama, dan hasil putaran koreksi ada bersamaan. */
        const val MASTER_COPIES = 3

        /** Batas analisis loudness di mesin. */
        const val MAX_MASTER_MS = 3L * 3_600_000L

        const val PLAN_END = 0.3f
        const val RENDER_END = 0.85f
        const val MASTERED_RENDER_END = 0.7f
        const val MASTER_END = 0.85f
        const val DECODE_END = 0.3f
        const val MASTER_FILE_END = 0.65f
    }
}
