package id.voca.engine

/** Definisi satu parameter node. Nilai harus sama persis dengan tabel di mesin C++ (graph/nodes). */
data class ParamDef(val name: String, val default: Float, val min: Float, val max: Float)

/**
 * Tipe node graf. [id] dikirim ke mesin native sebagai angka, jadi tidak boleh berubah.
 * [maxInputs] adalah jumlah port masukan; SOURCE tidak punya masukan. [kotlinOnly] = tipe yang tidak dikenal mesin
 * native (tidak boleh dikirim lewat [GraphCodec]); [EnginePlanner] mengubahnya menjadi graf yang bisa dijalankan mesin.
 */
enum class NodeType(val id: Int, val params: List<ParamDef>, val maxInputs: Int, val kotlinOnly: Boolean = false) {
    SOURCE(0, emptyList(), 0),
    OUTPUT(1, emptyList(), 1),
    GAIN(10, listOf(ParamDef("gainDb", 0f, -60f, 24f)), 1),
    PAN(11, listOf(ParamDef("pan", 0f, -1f, 1f)), 1),
    MIX(
        12,
        List(4) { ParamDef("gain$it", 1f, 0f, 2f) },
        4,
    ),
    DELAY(
        13,
        listOf(
            ParamDef("timeMs", 300f, 1f, 2000f),
            ParamDef("feedback", 0.35f, 0f, 0.95f),
            ParamDef("mix", 0.3f, 0f, 1f),
            ParamDef("pingPong", 0f, 0f, 1f),
            ParamDef("lowCutHz", 20f, 20f, 2000f),
            ParamDef("highCutHz", 20000f, 500f, 20000f),
            ParamDef("duck", 0f, 0f, 1f),
        ),
        1,
    ),
    HPF(14, listOf(ParamDef("cutoffHz", 85f, 20f, 400f)), 1),
    EQ3(
        15,
        listOf(
            ParamDef("lowFreq", 150f, 40f, 1000f),
            ParamDef("lowGainDb", 0f, -18f, 18f),
            ParamDef("midFreq", 320f, 100f, 8000f),
            ParamDef("midGainDb", 0f, -18f, 18f),
            ParamDef("midQ", 1.2f, 0.2f, 8f),
            ParamDef("highFreq", 6000f, 1000f, 16000f),
            ParamDef("highGainDb", 0f, -18f, 18f),
        ),
        1,
    ),
    EXPANDER(
        16,
        listOf(
            ParamDef("thresholdDb", -44f, -80f, 0f),
            ParamDef("ratio", 2.2f, 1f, 10f),
            ParamDef("maxRangeDb", 14f, 0f, 40f),
            ParamDef("kneeDb", 6f, 0f, 24f),
            ParamDef("attackMs", 5f, 0.1f, 100f),
            ParamDef("releaseMs", 140f, 5f, 2000f),
        ),
        1,
    ),
    DEESSER(
        17,
        listOf(
            ParamDef("centerFreqHz", 6500f, 2000f, 12000f),
            ParamDef("q", 1.6f, 0.3f, 8f),
            ParamDef("thresholdDb", -22f, -60f, 0f),
            ParamDef("maxReductionDb", 6f, 0f, 24f),
            ParamDef("attackMs", 2f, 0.1f, 50f),
            ParamDef("releaseMs", 45f, 5f, 500f),
        ),
        1,
    ),
    COMPRESSOR(
        18,
        listOf(
            ParamDef("thresholdDb", -18f, -60f, 0f),
            ParamDef("ratio", 2.2f, 1f, 20f),
            ParamDef("kneeDb", 6f, 0f, 24f),
            ParamDef("attackMs", 10f, 0.1f, 200f),
            ParamDef("releaseMs", 120f, 5f, 2000f),
            ParamDef("makeupDb", 0f, -12f, 24f),
        ),
        1,
    ),
    LIMITER(
        19,
        listOf(
            ParamDef("ceilingDb", -1f, -24f, 0f),
            ParamDef("releaseMs", 50f, 5f, 500f),
        ),
        1,
    ),

    SATURATION(
        20,
        listOf(
            ParamDef("driveDb", 6f, 0f, 36f),
            ParamDef("toneHz", 12000f, 1000f, 20000f),
            ParamDef("outputDb", 0f, -24f, 12f),
            ParamDef("mix", 1f, 0f, 1f),
            /** 0 = lembut, 1 = overdrive asimetris, 2 = fuzz. */
            ParamDef("type", 0f, 0f, 2f),
        ),
        1,
    ),
    TREMOLO(
        21,
        listOf(
            ParamDef("rateHz", 4f, 0.1f, 20f),
            ParamDef("depth", 0.5f, 0f, 1f),
            ParamDef("shape", 0f, 0f, 1f),
            ParamDef("stereoPhase", 0f, 0f, 1f),
        ),
        1,
    ),
    FILTER(
        22,
        listOf(
            ParamDef("mode", 0f, 0f, 2f),
            ParamDef("cutoffHz", 1200f, 20f, 20000f),
            ParamDef("q", 0.707f, 0.3f, 12f),
            ParamDef("lfoRateHz", 0.5f, 0.01f, 20f),
            ParamDef("lfoDepthOct", 0f, 0f, 4f),
        ),
        1,
    ),
    CHORUS(
        23,
        listOf(
            ParamDef("rateHz", 0.8f, 0.05f, 8f),
            ParamDef("depthMs", 4f, 0f, 12f),
            ParamDef("mix", 0.5f, 0f, 1f),
            ParamDef("width", 1f, 0f, 1f),
            ParamDef("voices", 2f, 2f, 5f),
            ParamDef("lowCutHz", 20f, 20f, 2000f),
            ParamDef("highCutHz", 20000f, 500f, 20000f),
        ),
        1,
    ),
    DOUBLER(
        24,
        listOf(
            ParamDef("delayMs", 25f, 5f, 60f),
            ParamDef("detuneCents", 8f, 0f, 30f),
            ParamDef("mix", 0.5f, 0f, 1f),
            ParamDef("width", 1f, 0f, 1f),
        ),
        1,
    ),
    REVERB(
        25,
        listOf(
            ParamDef("size", 0.5f, 0f, 1f),
            ParamDef("decayS", 2f, 0.2f, 12f),
            ParamDef("damping", 0.5f, 0f, 1f),
            ParamDef("preDelayMs", 20f, 0f, 250f),
            ParamDef("width", 1f, 0f, 1f),
            ParamDef("mix", 0.25f, 0f, 1f),
            ParamDef("lowCutHz", 20f, 20f, 2000f),
            ParamDef("highCutHz", 20000f, 500f, 20000f),
            ParamDef("duck", 0f, 0f, 1f),
            /** Ekor diumpankan lagi ke reverb lewat jalur bergoyang. */
            ParamDef("feed", 0f, 0f, 1f),
        ),
        1,
    ),
    /** Pitch granular: ringan, tanpa latensi, suaranya lebih kasar. */
    PITCH(
        26,
        listOf(
            ParamDef("semitones", 0f, -12f, 12f),
            ParamDef("cents", 0f, -100f, 100f),
            ParamDef("mix", 1f, 0f, 1f),
        ),
        1,
    ),
    /** Pitch Signalsmith Stretch: lebih halus, berlatensi, dan berat (dibatasi validator). */
    PITCH_HQ(
        27,
        listOf(
            ParamDef("semitones", 0f, -12f, 12f),
            ParamDef("cents", 0f, -100f, 100f),
            ParamDef("mix", 1f, 0f, 1f),
        ),
        1,
    ),
    SHIMMER(
        28,
        listOf(
            ParamDef("size", 0.7f, 0f, 1f),
            ParamDef("decayS", 4f, 0.5f, 12f),
            ParamDef("damping", 0.4f, 0f, 1f),
            ParamDef("amount", 0.4f, 0f, 1f),
            ParamDef("direction", 0f, 0f, 2f),
            ParamDef("mix", 0.35f, 0f, 1f),
            ParamDef("algorithm", 0f, 0f, 1f),
            ParamDef("duck", 0f, 0f, 1f),
            ParamDef("lowCutHz", 20f, 20f, 2000f),
            ParamDef("highCutHz", 20000f, 500f, 20000f),
            /** 0 = 5 semitone, 1 = 7, 2 = 12 (satu oktaf). */
            ParamDef("interval", 2f, 0f, 2f),
            /** 1 = shimmer hanya muncul pada nada yang ditahan. */
            ParamDef("holdOnly", 0f, 0f, 1f),
            ParamDef("feed", 0f, 0f, 1f),
        ),
        1,
    ),

    PHASER(
        29,
        listOf(
            ParamDef("rateHz", 0.5f, 0.05f, 8f),
            ParamDef("depth", 0.7f, 0f, 1f),
            ParamDef("feedback", 0.4f, 0f, 0.9f),
            ParamDef("stages", 6f, 2f, 12f),
            ParamDef("mix", 0.5f, 0f, 1f),
            ParamDef("stereoPhase", 0.5f, 0f, 1f),
        ),
        1,
    ),

    FLANGER(
        30,
        listOf(
            ParamDef("rateHz", 0.25f, 0.05f, 8f),
            ParamDef("depthMs", 2f, 0f, 8f),
            ParamDef("delayMs", 1f, 0.2f, 10f),
            ParamDef("feedback", 0.5f, -0.9f, 0.9f),
            ParamDef("mix", 0.5f, 0f, 1f),
            ParamDef("stereoPhase", 0.5f, 0f, 1f),
        ),
        1,
    ),

    VIBRATO(
        31,
        listOf(
            ParamDef("rateHz", 5f, 0.1f, 12f),
            ParamDef("depthCents", 20f, 0f, 100f),
        ),
        1,
    ),

    WIDTH(
        33,
        listOf(
            ParamDef("width", 1f, 0f, 2f),
            ParamDef("bassMonoHz", 20f, 20f, 500f),
        ),
        1,
    ),

    PENDAR(
        35,
        listOf(
            ParamDef("drift", 0.45f, 0f, 1f),
            ParamDef("width", 0.7f, 0f, 1f),
            ParamDef("tail", 8f, 1f, 20f),
            ParamDef("bright", 0.7f, 0f, 1f),
            ParamDef("blend", 0.5f, 0f, 1f),
            ParamDef("mix", 0.5f, 0f, 1f),
            ParamDef("shimmer", 0.88f, 0f, 1f),
            ParamDef("direction", 0f, 0f, 2f),
            ParamDef("interval", 2f, 0f, 2f),
            ParamDef("feed", 0.5f, 0f, 1f),
        ),
        1,
    ),

    BITCRUSHER(
        34,
        listOf(
            ParamDef("bits", 8f, 2f, 16f),
            ParamDef("rateHz", 12000f, 500f, 48000f),
            ParamDef("mix", 1f, 0f, 1f),
        ),
        1,
    ),

    EQ5(
        32,
        listOf(
            ParamDef("lowFreq", 100f, 20f, 20000f),
            ParamDef("lowGainDb", 0f, -18f, 18f),
            ParamDef("peak1Freq", 300f, 20f, 20000f),
            ParamDef("peak1GainDb", 0f, -18f, 18f),
            ParamDef("peak1Q", 1f, 0.2f, 8f),
            ParamDef("peak2Freq", 1000f, 20f, 20000f),
            ParamDef("peak2GainDb", 0f, -18f, 18f),
            ParamDef("peak2Q", 1f, 0.2f, 8f),
            ParamDef("peak3Freq", 3500f, 20f, 20000f),
            ParamDef("peak3GainDb", 0f, -18f, 18f),
            ParamDef("peak3Q", 1f, 0.2f, 8f),
            ParamDef("highFreq", 8000f, 20f, 20000f),
            ParamDef("highGainDb", 0f, -18f, 18f),
        ),
        1,
    ),

    /**
     * Noise Reduction offline: hanya boleh mengambil masukan dari SOURCE dan harus satu-satunya konsumen SOURCE.
     * Dirender di luar mesin (model sherpa-onnx/MossFormer di :app) lalu hasilnya dibaca graf lewat cache PCM.
     * [modelIndex] = urutan `DenoiserModel` di :app: GTCRN_SIMPLE, DPDFNET_BASELINE, DPDFNET2_48K, DPDFNET8_16K, MF2_48K_INT8.
     */
    NOISE_REDUCTION(
        40,
        listOf(
            ParamDef("modelIndex", 1f, 0f, 4f),
            ParamDef("attenuationLimitDb", 30f, 0f, 60f),
            ParamDef("wetMix", 1f, 0f, 1f),
        ),
        1,
        kotlinOnly = true,
    );

    /** Salinan baru nilai bawaan parameter, aman diubah pemanggil. */
    fun defaults(): FloatArray = FloatArray(params.size) { params[it].default }

    companion object {
        private val byId = entries.associateBy { it.id }

        fun fromId(id: Int): NodeType? = byId[id]
    }
}
