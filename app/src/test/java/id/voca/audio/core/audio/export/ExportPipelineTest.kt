package id.voca.audio.core.audio.export

import id.voca.audio.R
import id.voca.audio.core.audio.importer.DecodeException
import id.voca.audio.core.audio.importer.DecodeStream
import id.voca.audio.core.audio.importer.RateConverter
import id.voca.audio.core.text.UiText
import id.voca.engine.GraphSpec
import id.voca.engine.RenderOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@OptIn(ExperimentalCoroutinesApi::class)
class ExportPipelineTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private class Encoded(val rate: Int, val channels: Int, val frames: Long, val dither: Boolean)

    private class Mastered(val mono: Boolean, val target: Double?, val ceiling: Double?, val format: Int, val rate: Int)

    private val encoded = mutableListOf<Encoded>()
    private val mastered = mutableListOf<Mastered>()
    private val resampled = mutableListOf<Pair<Int, Int>>()
    private var resamplersClosed = 0
    private var streamsClosed = 0
    private val dir by lazy { tmp.newFolder("job") }

    private var sourceRate = 48_000
    private var sourceExact16 = true
    private var sourceDurationMs = 1_000L
    private var openError: DecodeException.Reason? = null
    private var free = Long.MAX_VALUE
    private var spaceLostDuringRead = false
    private var decodedFrames = 100
    private var chunks = 3

    private fun TestScope.pipeline(): ExportPipeline {
        val path = EncodePath { source, out, _, _, dither, _, _ ->
            val buffer = FloatArray(1_024)
            var frames = 0L
            while (true) {
                val n = source.read(buffer)
                if (n == 0) break
                frames += n
            }
            encoded += Encoded(source.sampleRate, source.channels, frames, dither)
            out.writeText("hasil")
        }
        return ExportPipeline(
            plan = { _, onProgress ->
                onProgress(1f)
                RenderPlan(File("sumber"), GraphSpec(emptyList(), emptyList()), durationMs = 1_000)
            },
            render = { _, _, out, _ ->
                writeFloatWav(out, FloatArray(96_000) { 0.25f })
                RenderOutcome.Success(48_000)
            },
            open = {
                openError?.let { reason -> throw DecodeException(reason) }
                FakeStream()
            },
            encoder = AudioEncoder(wav = path, mp3 = path, mediaCodec = path, dispatcher = UnconfinedTestDispatcher(testScheduler)),
            master = { input, output, mono, target, ceiling, _ ->
                val header = ByteBuffer.wrap(input.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
                mastered += Mastered(mono, target, ceiling, header.getShort(20).toInt(), header.getInt(24))
                writeFloatWav(output, FloatArray(200))
            },
            resampler = { inRate, outRate, channels ->
                resampled += inRate to outRate
                PassThrough(channels)
            },
            freeBytes = { free },
        )
    }

    private inner class FakeStream : DecodeStream {
        override val sampleRate = sourceRate
        override val channels = 2
        override val durationMs = sourceDurationMs
        override val exact16 = sourceExact16
        private var left = chunks

        override fun read(): FloatArray? {
            if (spaceLostDuringRead) free = 0
            return if (left-- > 0) FloatArray(decodedFrames * channels) { 0.5f } else null
        }

        override fun close() {
            streamsClosed++
        }
    }

    private inner class PassThrough(private val channels: Int) : RateConverter {
        override fun process(interleaved: FloatArray, frames: Int) = interleaved.copyOf(frames * channels)
        override fun finish() = FloatArray(0)
        override fun close() {
            resamplersClosed++
        }
    }

    private fun external(settings: ExportSettings) = ExportJob(
        JobSource.External("content://luar/1", "lagu.wav"),
        settings,
        JobTarget.Folder("content://folder", "lagu.${settings.codec.extension}"),
        AudioMetadata("lagu"),
    )

    private fun project(settings: ExportSettings) =
        ExportJob(JobSource.Project(1), settings, JobTarget.Document("doc://a"), AudioMetadata("Lagu"))

    private suspend fun ExportPipeline.run(job: ExportJob): File = produce(job, dir) {}

    @Test
    fun an_untouched_external_file_skips_the_master_step_and_dither() = runTest {
        val out = pipeline().run(external(ExportSettings(ExportCodec.WAV, sampleRateHz = 0)))

        assertEquals("hasil", out.readText())
        assertTrue(mastered.isEmpty())
        assertTrue(resampled.isEmpty())
        assertEquals(false, encoded.single().dither)
        assertEquals(300L, encoded.single().frames)
    }

    @Test
    fun loudness_goes_through_the_master_step_on_a_48k_float_copy() = runTest {
        sourceRate = 44_100

        pipeline().run(external(ExportSettings(ExportCodec.MP3, channels = ChannelMode.MONO, loudness = LoudnessTarget.PODCAST)))

        val step = mastered.single()
        assertEquals(true, step.mono)
        assertEquals(-16.0, step.target!!, 0.0)
        assertEquals(-1.0, step.ceiling!!, 0.0)
        assertEquals(3, step.format)
        assertEquals(48_000, step.rate)
        assertEquals(listOf(44_100 to 48_000), resampled)
        assertEquals(true, encoded.single().dither)
        assertEquals(listOf("hasil"), dir.listFiles()!!.map { it.readText() })
    }

    @Test
    fun every_resampler_is_closed_and_the_stream_only_once() = runTest {
        sourceRate = 44_100

        pipeline().run(external(ExportSettings(ExportCodec.WAV)))
        pipeline().run(external(ExportSettings(ExportCodec.WAV, sampleRateHz = 0, loudness = LoudnessTarget.PODCAST)))

        // Satu untuk konversi langsung; dua untuk jalur master (ke 48 kHz lalu kembali ke 44,1 kHz).
        assertEquals(3, resampled.size)
        assertEquals(3, resamplersClosed)
        assertEquals(2, streamsClosed)
    }

    @Test
    fun source_rate_is_kept_when_the_format_can_hold_it() = runTest {
        sourceRate = 32_000
        pipeline().run(external(ExportSettings(ExportCodec.FLAC, sampleRateHz = 0)))
        sourceRate = 44_100
        pipeline().run(external(ExportSettings(ExportCodec.AAC, sampleRateHz = 0)))

        assertEquals(listOf(32_000, 44_100), encoded.map { it.rate })
        assertTrue(resampled.isEmpty())
    }

    @Test
    fun source_rate_the_format_cannot_hold_becomes_48k() = runTest {
        sourceRate = 44_100

        pipeline().run(external(ExportSettings(ExportCodec.OPUS, sampleRateHz = 0)))

        assertEquals(48_000, encoded.single().rate)
        assertEquals(listOf(44_100 to 48_000), resampled)
        assertEquals(true, encoded.single().dither)
    }

    @Test
    fun a_source_deeper_than_16_bits_is_dithered() = runTest {
        sourceExact16 = false

        pipeline().run(external(ExportSettings(ExportCodec.FLAC)))

        assertEquals(true, encoded.single().dither)
    }

    @Test
    fun a_project_is_rendered_then_folded_to_mono() = runTest {
        pipeline().run(project(ExportSettings(ExportCodec.WAV, channels = ChannelMode.MONO)))

        val result = encoded.single()
        assertEquals(1, result.channels)
        assertEquals(48_000L, result.frames)
        assertEquals(true, result.dither)
        assertTrue(mastered.isEmpty())
    }

    @Test
    fun an_unreadable_file_says_why() = runTest {
        for ((reason, message) in listOf(
            DecodeException.Reason.UNREADABLE to R.string.import_unreadable,
            DecodeException.Reason.NO_AUDIO to R.string.import_no_audio,
        )) {
            openError = reason
            val error = assertThrows(ExportException::class.java) {
                kotlinx.coroutines.runBlocking { pipeline().run(external(ExportSettings(ExportCodec.WAV))) }
            }
            assertEquals(UiText.of(message), error.reason)
        }
    }

    @Test
    fun loudness_is_refused_for_audio_over_three_hours() = runTest {
        sourceDurationMs = 3 * 3_600_000L + 1
        val pipeline = pipeline()

        val error = assertThrows(ExportException::class.java) {
            kotlinx.coroutines.runBlocking {
                pipeline.run(external(ExportSettings(ExportCodec.MP3, loudness = LoudnessTarget.STREAMING)))
            }
        }

        assertEquals(UiText.of(R.string.export_loudness_too_long), error.reason)
    }

    @Test
    fun ongoing_conversion_stops_when_space_drops_during_an_unknown_length_stream() = runTest {
        sourceDurationMs = 0
        spaceLostDuringRead = true
        val pipeline = pipeline()

        val error = assertThrows(ExportException::class.java) {
            kotlinx.coroutines.runBlocking { pipeline.run(external(ExportSettings(ExportCodec.WAV))) }
        }

        assertEquals(UiText.of(R.string.export_no_space), error.reason)
        assertEquals(1, streamsClosed)
        assertTrue(encoded.isEmpty())
    }

    @Test
    fun duration_guard_counts_frames_when_duration_is_unavailable() = runTest {
        sourceDurationMs = 0
        sourceRate = 1
        decodedFrames = 10_801
        chunks = 1
        val pipeline = pipeline()

        val error = assertThrows(ExportException::class.java) {
            kotlinx.coroutines.runBlocking {
                pipeline.run(external(ExportSettings(ExportCodec.WAV, loudness = LoudnessTarget.STREAMING)))
            }
        }

        assertEquals(UiText.of(R.string.export_loudness_too_long), error.reason)
        assertTrue(mastered.isEmpty())
    }

    @Test
    fun too_little_space_fails_before_working() = runTest {
        free = 1_000
        val pipeline = pipeline()

        val error = assertThrows(ExportException::class.java) {
            kotlinx.coroutines.runBlocking { pipeline.run(external(ExportSettings(ExportCodec.WAV))) }
        }

        assertEquals(UiText.of(R.string.export_no_space), error.reason)
        assertTrue(encoded.isEmpty())
    }
}
