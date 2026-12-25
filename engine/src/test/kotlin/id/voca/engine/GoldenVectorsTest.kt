package id.voca.engine

import id.voca.dsp.BiquadFilter
import id.voca.dsp.CompressorConfig
import id.voca.dsp.DeEsser
import id.voca.dsp.DeEsserConfig
import id.voca.dsp.DynamicRangeCompressor
import id.voca.dsp.EqBandConfig
import id.voca.dsp.EqBandType
import id.voca.dsp.ExpanderConfig
import id.voca.dsp.HighPassFilter
import id.voca.dsp.LoudnessNormalizer
import id.voca.dsp.NoiseFloorAnalyzer
import id.voca.dsp.ParametricEq3Band
import id.voca.dsp.PeakLimiter
import id.voca.dsp.SoftExpander
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pembangkit vektor emas untuk tes paritas C++ terhadap `:dsp`. Tes host C++ membaca berkas yang sama
 * dari `engine/src/main/cpp/tests/golden/`.
 *
 * Mode pembaruan: `UPDATE_GOLDEN=1 ./gradlew --no-daemon :engine:testDebugUnitTest --tests '*GoldenVectorsTest*'`
 * menimpa semua berkas. Tanpa variabel itu tes hanya memeriksa bahwa berkas yang di-commit sama dengan keluaran
 * generator, sehingga perubahan tidak sengaja pada `:dsp` atau generator ketahuan.
 */
class GoldenVectorsTest {
    @Test
    fun committed_input_matches_generator() {
        val expected = speechIn()
        assertEquals(36_000, expected.size)
        val file = goldenFile("speech_in.f32")
        if (updating()) writeFloats(file, expected)
        assertTrue(
            "speech_in.f32 belum ada. Jalankan dengan UPDATE_GOLDEN=1 untuk membuatnya: ${file.path}",
            file.exists(),
        )
        val actual = readFloats(file)
        assertEquals("jumlah sampel speech_in.f32", expected.size, actual.size)
        for (i in expected.indices) {
            assertEquals("sampel $i", expected[i].toDouble(), actual[i].toDouble(), 1e-7)
        }
    }

    @Test
    fun committed_hpf_output_matches_dsp() = checkCommitted("hpf_out") {
        HighPassFilter(SAMPLE_RATE, 85.0).process(speechIn())
    }

    @Test
    fun committed_eq3_output_matches_dsp() = checkCommitted("eq3_out") {
        // PODCAST_WARM
        ParametricEq3Band(
            SAMPLE_RATE,
            EqBandConfig(EqBandType.LOW_SHELF, 160.0, 3.0),
            EqBandConfig(EqBandType.PEAKING, 400.0, -2.5, 1.4),
            EqBandConfig(EqBandType.HIGH_SHELF, 5_500.0, 1.5),
        ).process(speechIn())
    }

    @Test
    fun committed_expander_output_matches_dsp() = checkCommitted("expander_out") {
        // NATURAL_CLEAN: -46 dB, rasio 2,0, rentang 12 dB (knee 6, attack 5, release 140 = bawaan).
        SoftExpander(SAMPLE_RATE, ExpanderConfig(enabled = true, thresholdDb = -46.0, ratio = 2.0, maxRangeDb = 12.0))
            .process(speechIn())
    }

    @Test
    fun committed_deesser_output_matches_dsp() = checkCommitted("deesser_out") {
        // VOICEOVER_CRISP: 6800 Hz, -23 dB, reduksi maksimum 7 dB (Q 1,6, attack 2, release 45 = bawaan).
        DeEsser(
            SAMPLE_RATE,
            DeEsserConfig(enabled = true, centerFreqHz = 6_800.0, thresholdDb = -23.0, maxReductionDb = 7.0),
        ).process(speechIn())
    }

    @Test
    fun committed_compressor_output_matches_dsp() = checkCommitted("compressor_out") {
        // PODCAST_WARM: -20 dB, rasio 3, knee 6, attack 10 ms, release 140 ms, tanpa makeup.
        DynamicRangeCompressor(
            SAMPLE_RATE,
            CompressorConfig(thresholdDb = -20.0, ratio = 3.0, kneeDb = 6.0, attackMs = 10.0, releaseMs = 140.0),
        ).process(speechIn())
    }

    @Test
    fun committed_limiter_output_matches_dsp() = checkCommitted("limiter_out") {
        // speech_in x4 supaya melewati ceiling; PeakLimiter.process tidak menunda keluaran (tanpa latensi).
        val loud = speechIn().map { it * 4f }.toFloatArray()
        PeakLimiter(SAMPLE_RATE, ceilingDb = -1.0, lookaheadMs = 5.0, releaseMs = 50.0).process(loud)
    }

    @Test
    fun committed_coefficients_match_biquad_filter() {
        val lines = coefficientLines()
        val file = goldenFile("coeffs.txt")
        if (updating()) file.writeText(lines.joinToString("\n", postfix = "\n"))
        assertTrue("coeffs.txt belum ada. Jalankan dengan UPDATE_GOLDEN=1: ${file.path}", file.exists())
        val committed = file.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertEquals(lines.filter { !it.startsWith("#") }, committed)
    }

    @Test
    fun committed_analysis_matches_dsp() {
        val lines = analysisLines()
        val file = goldenFile("analysis_cases.txt")
        if (updating()) file.writeText(lines.joinToString("\n", postfix = "\n"))
        assertTrue("analysis_cases.txt belum ada. Jalankan dengan UPDATE_GOLDEN=1: ${file.path}", file.exists())
        val committed = file.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertEquals(lines.filter { !it.startsWith("#") }, committed)
    }

    /** Bandingkan `<name>.f32` yang di-commit dengan keluaran `:dsp` baru; `UPDATE_GOLDEN=1` menimpanya. */
    private fun checkCommitted(name: String, generate: () -> FloatArray) {
        val expected = generate()
        val file = goldenFile("$name.f32")
        if (updating()) writeFloats(file, expected)
        assertTrue("$name.f32 belum ada. Jalankan dengan UPDATE_GOLDEN=1: ${file.path}", file.exists())
        val actual = readFloats(file)
        assertEquals("jumlah sampel $name.f32", expected.size, actual.size)
        for (i in expected.indices) {
            assertEquals("$name sampel $i", expected[i].toDouble(), actual[i].toDouble(), 1e-7)
        }
    }

    companion object {
        private const val SAMPLE_RATE = 48_000
        private const val BUTTERWORTH_Q = 0.7071067811865476

        private fun updating(): Boolean = System.getenv("UPDATE_GOLDEN") == "1"

        // Gradle menjalankan tes unit dengan direktori kerja = direktori modul (engine/).
        fun goldenFile(name: String): File = File("src/main/cpp/tests/golden/$name")

        fun readFloats(file: File): FloatArray {
            val bb = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            return FloatArray(bb.remaining() / 4) { bb.getFloat() }
        }

        fun writeFloats(file: File, data: FloatArray) {
            file.parentFile.mkdirs()
            val bb = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            data.forEach { bb.putFloat(it) }
            file.writeBytes(bb.array())
        }

        /**
         * Sinyal ucapan sintetis, mono, 36 000 sampel (0,75 detik), deterministik. Lima segmen 7 200 sampel pada
         * −50, −30, −12, −3, dan −40 dBFS (puncak sinus). Tiap segmen: sinus 220 Hz, derau LCG, dan semburan
         * 6,5 kHz di sepertiga tengah segmen (memicu de-esser). StrictMath dipakai supaya hasilnya sama di semua JVM.
         */
        fun speechIn(): FloatArray {
            val levelsDb = doubleArrayOf(-50.0, -30.0, -12.0, -3.0, -40.0)
            val segment = 7_200
            val out = FloatArray(segment * levelsDb.size)
            var seed = 20_241_223L
            for (k in levelsDb.indices) {
                val amp = StrictMath.pow(10.0, levelsDb[k] / 20.0)
                for (j in 0 until segment) {
                    val n = k * segment + j
                    seed = (seed * 1_664_525L + 1_013_904_223L) and 0xFFFF_FFFFL
                    val noise = (seed ushr 8).toDouble() / 8_388_608.0 - 1.0  // [-1, 1)
                    val tone = StrictMath.sin(2.0 * StrictMath.PI * 220.0 * n / SAMPLE_RATE)
                    val burst = if (j in segment / 3 until 2 * segment / 3) {
                        0.5 * StrictMath.sin(2.0 * StrictMath.PI * 6_500.0 * n / SAMPLE_RATE)
                    } else {
                        0.0
                    }
                    out[n] = (amp * (0.7 * tone + 0.08 * noise + burst)).toFloat()
                }
            }
            return out
        }

        /** Satu baris per kasus: jenis fs f gainDb q b0 b1 b2 a1 a2 (nilai double persis, Double.toString). */
        fun coefficientLines(): List<String> {
            val out = mutableListOf("# jenis fs f gainDb q b0 b1 b2 a1 a2 (dari BiquadFilter v1; dibuat GoldenVectorsTest)")
            fun add(kind: String, fs: Int, f: Double, gain: Double, q: Double, filter: BiquadFilter) {
                val c = coefficientsOf(filter)
                out += listOf(kind, fs, f, gain, q, c[0], c[1], c[2], c[3], c[4]).joinToString(" ") { "$it" }
            }
            for ((f, q) in listOf(85.0 to 0.541196100146197, 85.0 to 1.3065629648763766, 120.0 to BUTTERWORTH_Q)) {
                add("highpass", SAMPLE_RATE, f, 0.0, q, BiquadFilter.highPass(SAMPLE_RATE, f, q))
            }
            add("highpass", 44_100, 85.0, 0.0, 0.541196100146197, BiquadFilter.highPass(44_100, 85.0, 0.541196100146197))
            for ((f, g) in listOf(150.0 to 3.0, 160.0 to -4.5, 200.0 to 0.0, 300.0 to 12.0)) {
                add("lowshelf", SAMPLE_RATE, f, g, BUTTERWORTH_Q, BiquadFilter.lowShelf(SAMPLE_RATE, f, g, BUTTERWORTH_Q))
            }
            for ((f, g, q) in listOf(Triple(400.0, -2.5, 1.4), Triple(320.0, 4.0, 1.2), Triple(1000.0, 0.0, 1.0), Triple(8000.0, 9.0, 4.0))) {
                add("peaking", SAMPLE_RATE, f, g, q, BiquadFilter.peakingEq(SAMPLE_RATE, f, g, q))
            }
            for ((f, g) in listOf(5_500.0 to 1.5, 6_000.0 to -6.0, 4_000.0 to 0.0, 9_000.0 to 12.0)) {
                add("highshelf", SAMPLE_RATE, f, g, BUTTERWORTH_Q, BiquadFilter.highShelf(SAMPLE_RATE, f, g, BUTTERWORTH_Q))
            }
            for ((f, q) in listOf(6_500.0 to 1.6, 6_800.0 to 1.6, 3_000.0 to 0.5)) {
                add("bandpass", SAMPLE_RATE, f, 0.0, q, BiquadFilter.bandPass(SAMPLE_RATE, f, q))
            }
            return out
        }

        /**
         * Kasus analisis (sinyal mono 48 kHz) yang dibangun ulang persis di tes C++ (analyzer_test.cpp).
         * speech = speech_in; speech_x8 = speech_in diulang 8 kali (6 detik); speech_quiet = speech_in dikali -75 dB
         * (di bawah gerbang absolut, LUFS = -inf); short_* = potongan awal speech_in.
         */
        fun analysisCases(): List<Pair<String, FloatArray>> {
            val s = speechIn()
            val quiet = (StrictMath.pow(10.0, -75.0 / 20.0)).toFloat()
            return listOf(
                "speech" to s,
                "speech_x8" to FloatArray(s.size * 8) { s[it % s.size] },
                "speech_quiet" to FloatArray(s.size) { s[it] * quiet },
                "short_100" to s.copyOf(100),
                "short_19000" to s.copyOf(19_000),
                "edge_19200" to s.copyOf(19_200),
            )
        }

        /** Satu baris per kasus: nama lufs peakDb noiseFloorDb roomToneDb (Double.toString; -Infinity dipertahankan). */
        fun analysisLines(): List<String> {
            val out = mutableListOf("# nama lufs peakDb noiseFloorDb roomToneDb (dari :dsp v1; dibuat GoldenVectorsTest)")
            for ((name, x) in analysisCases()) {
                val lufs = LoudnessNormalizer.measureIntegratedLufs(x, SAMPLE_RATE)
                val peak = x.maxOf { kotlin.math.abs(it.toDouble()) }
                val peakDb = if (peak > 1e-12) 20.0 * kotlin.math.log10(peak) else Double.NEGATIVE_INFINITY
                val floor = NoiseFloorAnalyzer.measureNoiseFloorDb(x, SAMPLE_RATE)
                val tone = NoiseFloorAnalyzer.measureRoomToneDb(x, SAMPLE_RATE)
                out += listOf(name, lufs, peakDb, floor, tone).joinToString(" ") { "$it" }
            }
            return out
        }

        /** `BiquadFilter` menyimpan koefisien ternormalisasi di field privat; dibaca lewat refleksi (hanya di tes). */
        private fun coefficientsOf(filter: BiquadFilter): DoubleArray =
            listOf("b0", "b1", "b2", "a1", "a2").map { name ->
                val field = BiquadFilter::class.java.getDeclaredField(name)
                field.isAccessible = true
                field.getDouble(filter)
            }.toDoubleArray()
    }
}
