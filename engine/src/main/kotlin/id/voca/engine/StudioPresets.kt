package id.voca.engine

/** Tiga preset rantai studio v1. Nilainya sama persis dengan `id.voca.dsp.StudioPreset`. */
enum class StudioPresetId { NATURAL_CLEAN, PODCAST_WARM, VOICEOVER_CRISP }

/** Semua angka satu preset (dalam satuan v1: Hz, dB, ms). Dikonversi ke `Float` hanya saat membangun graf. */
data class StudioPresetSpec(
    val hpfCutoffHz: Double,
    val lowFreqHz: Double,
    val lowGainDb: Double,
    val midFreqHz: Double,
    val midGainDb: Double,
    val midQ: Double,
    val highFreqHz: Double,
    val highGainDb: Double,
    val expanderThresholdDb: Double,
    val expanderRatio: Double,
    val expanderMaxRangeDb: Double,
    val expanderKneeDb: Double = 6.0,
    val expanderAttackMs: Double = 5.0,
    val expanderReleaseMs: Double = 140.0,
    val deEsserCenterHz: Double,
    val deEsserQ: Double = 1.6,
    val deEsserThresholdDb: Double,
    val deEsserMaxReductionDb: Double,
    val deEsserAttackMs: Double = 2.0,
    val deEsserReleaseMs: Double = 45.0,
    val compressorThresholdDb: Double,
    val compressorRatio: Double,
    val compressorKneeDb: Double = 6.0,
    val compressorAttackMs: Double,
    val compressorReleaseMs: Double,
    val compressorMakeupDb: Double = 0.0,
    val targetLufs: Double = -16.0,
    val limiterCeilingDb: Double = -1.0,
    val limiterReleaseMs: Double = 50.0,
)

/** Titik berhenti rantai: prefiks yang dirender AutoLevel untuk mengukur level antartahap. */
internal enum class ChainStop { HPF, PRE_GAIN, COMPRESSOR, FULL }

/**
 * Preset rantai studio sebagai graf: `SOURCE(0) → HPF(1) → GAIN pre(2) → EXPANDER(3) → EQ3(4) → DEESSER(5) →
 * COMPRESSOR(6) → GAIN normalisasi(7) → LIMITER(8) → OUTPUT(9)`. Urutan dan id node tetap supaya preset yang
 * disimpan bisa dibandingkan dan diperbarui per parameter.
 */
object StudioPresets {
    const val SOURCE_ID = 0
    const val HPF_ID = 1
    const val PRE_GAIN_ID = 2
    const val EXPANDER_ID = 3
    const val EQ_ID = 4
    const val DEESSER_ID = 5
    const val COMPRESSOR_ID = 6
    const val NORMALIZE_GAIN_ID = 7
    const val LIMITER_ID = 8
    const val OUTPUT_ID = 9

    fun spec(id: StudioPresetId): StudioPresetSpec = when (id) {
        StudioPresetId.NATURAL_CLEAN -> StudioPresetSpec(
            hpfCutoffHz = 85.0,
            lowFreqHz = 150.0, lowGainDb = 0.0,
            midFreqHz = 320.0, midGainDb = -1.5, midQ = 1.2,
            highFreqHz = 6000.0, highGainDb = 1.0,
            expanderThresholdDb = -46.0, expanderRatio = 2.0, expanderMaxRangeDb = 12.0,
            deEsserCenterHz = 6500.0, deEsserThresholdDb = -21.0, deEsserMaxReductionDb = 4.5,
            compressorThresholdDb = -18.0, compressorRatio = 2.2, compressorAttackMs = 12.0, compressorReleaseMs = 120.0,
        )
        StudioPresetId.PODCAST_WARM -> StudioPresetSpec(
            hpfCutoffHz = 80.0,
            lowFreqHz = 160.0, lowGainDb = 3.0,
            midFreqHz = 400.0, midGainDb = -2.5, midQ = 1.4,
            highFreqHz = 5500.0, highGainDb = 1.5,
            expanderThresholdDb = -44.0, expanderRatio = 2.4, expanderMaxRangeDb = 14.0,
            deEsserCenterHz = 6500.0, deEsserThresholdDb = -22.0, deEsserMaxReductionDb = 5.5,
            compressorThresholdDb = -20.0, compressorRatio = 3.0, compressorAttackMs = 10.0, compressorReleaseMs = 140.0,
        )
        StudioPresetId.VOICEOVER_CRISP -> StudioPresetSpec(
            hpfCutoffHz = 100.0,
            lowFreqHz = 180.0, lowGainDb = 1.0,
            midFreqHz = 350.0, midGainDb = -3.0, midQ = 1.5,
            highFreqHz = 4500.0, highGainDb = 3.5,
            expanderThresholdDb = -42.0, expanderRatio = 2.6, expanderMaxRangeDb = 16.0,
            deEsserCenterHz = 6800.0, deEsserThresholdDb = -23.0, deEsserMaxReductionDb = 7.0,
            compressorThresholdDb = -22.0, compressorRatio = 3.5, compressorAttackMs = 6.0, compressorReleaseMs = 100.0,
        )
    }

    /**
     * Graf lengkap preset [id]. Tanpa [auto], kedua Gain 0 dB dan ambang expander mengikuti preset. Dengan [auto],
     * Gain pra-penguatan, ambang expander, dan Gain normalisasi diisi dari hasil [AutoLevel.compute] (yang sudah
     * memakai target loudness dari [AutoLevelOptions]).
     */
    fun graph(id: StudioPresetId, auto: AutoLevelResult? = null): GraphSpec =
        chain(spec(id), auto?.preGainDb ?: 0.0, auto?.expanderThresholdDb ?: spec(id).expanderThresholdDb,
            auto?.normalizeGainDb ?: 0.0, ChainStop.FULL)

    /** Prefiks rantai sampai [stop] lalu OUTPUT. HPF: hanya HPF; PRE_GAIN: HPF lalu pre-gain; COMPRESSOR: sampai sebelum normalisasi. */
    internal fun chain(
        s: StudioPresetSpec,
        preGainDb: Double,
        expanderThresholdDb: Double,
        normalizeGainDb: Double,
        stop: ChainStop,
    ): GraphSpec {
        fun node(id: Int, type: NodeType, vararg p: Double) = NodeSpec(id, type, false, FloatArray(p.size) { p[it].toFloat() })
        val all = listOf(
            node(HPF_ID, NodeType.HPF, s.hpfCutoffHz),
            node(PRE_GAIN_ID, NodeType.GAIN, preGainDb),
            node(
                EXPANDER_ID, NodeType.EXPANDER, expanderThresholdDb, s.expanderRatio, s.expanderMaxRangeDb,
                s.expanderKneeDb, s.expanderAttackMs, s.expanderReleaseMs,
            ),
            node(
                EQ_ID, NodeType.EQ3, s.lowFreqHz, s.lowGainDb, s.midFreqHz, s.midGainDb, s.midQ, s.highFreqHz, s.highGainDb,
            ),
            node(
                DEESSER_ID, NodeType.DEESSER, s.deEsserCenterHz, s.deEsserQ, s.deEsserThresholdDb, s.deEsserMaxReductionDb,
                s.deEsserAttackMs, s.deEsserReleaseMs,
            ),
            node(
                COMPRESSOR_ID, NodeType.COMPRESSOR, s.compressorThresholdDb, s.compressorRatio, s.compressorKneeDb,
                s.compressorAttackMs, s.compressorReleaseMs, s.compressorMakeupDb,
            ),
            node(NORMALIZE_GAIN_ID, NodeType.GAIN, normalizeGainDb),
            node(LIMITER_ID, NodeType.LIMITER, s.limiterCeilingDb, s.limiterReleaseMs),
        )
        val kept = when (stop) {
            ChainStop.HPF -> all.take(1)
            ChainStop.PRE_GAIN -> all.take(2)
            ChainStop.COMPRESSOR -> all.take(6)
            ChainStop.FULL -> all
        }
        val nodes = listOf(NodeSpec(SOURCE_ID, NodeType.SOURCE, false, NodeType.SOURCE.defaults())) + kept +
            NodeSpec(OUTPUT_ID, NodeType.OUTPUT, false, NodeType.OUTPUT.defaults())
        val edges = nodes.zipWithNext { a, b -> EdgeSpec(a.id, b.id) }
        return GraphSpec(nodes, edges)
    }
}
