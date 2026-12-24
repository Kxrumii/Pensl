package id.voca.audio.ui.project.editor

import id.voca.audio.R
import id.voca.audio.core.project.ProjectDocument
import id.voca.engine.NodeType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Memeriksa apakah [id] bisa ditukar dengan node di atas/bawahnya tanpa melempar exception di composition. */
internal fun canShiftNode(doc: ProjectDocument, id: Int, up: Boolean): Boolean {
    val link = doc.graph.edges.singleOrNull { if (up) it.to == id else it.from == id } ?: return false
    val a = link.from
    val b = link.to
    val ends = doc.graph.nodes.filter { it.id == a || it.id == b }
    if (ends.size != 2) return false
    if (ends.any { it.type.maxInputs != 1 || it.type == NodeType.OUTPUT }) return false
    return doc.graph.edges.count { it.from == a } == 1 && doc.graph.edges.count { it.from == b } == 1
}

internal fun paramLabelRes(name: String): Int? = when (name) {
    "gainDb" -> R.string.param_gain_db
    "pan" -> R.string.param_pan
    "gain0" -> R.string.param_gain_slot1
    "gain1" -> R.string.param_gain_slot2
    "gain2" -> R.string.param_gain_slot3
    "gain3" -> R.string.param_gain_slot4
    "timeMs" -> R.string.param_time_ms
    "feedback" -> R.string.param_feedback
    "mix" -> R.string.editor_mix
    "pingPong" -> R.string.param_ping_pong
    "lowCutHz" -> R.string.param_low_cut
    "highCutHz" -> R.string.param_high_cut
    "duck" -> R.string.param_duck
    "cutoffHz" -> R.string.param_cutoff
    "lowFreq" -> R.string.param_low_freq
    "lowGainDb" -> R.string.param_low_gain
    "midFreq" -> R.string.param_mid_freq
    "midGainDb" -> R.string.param_mid_gain
    "midQ" -> R.string.param_mid_q
    "highFreq" -> R.string.param_high_freq
    "highGainDb" -> R.string.param_high_gain
    "peak1Freq" -> R.string.param_peak1_freq
    "peak1GainDb" -> R.string.param_peak1_gain
    "peak1Q" -> R.string.param_peak1_q
    "peak2Freq" -> R.string.param_peak2_freq
    "peak2GainDb" -> R.string.param_peak2_gain
    "peak2Q" -> R.string.param_peak2_q
    "peak3Freq" -> R.string.param_peak3_freq
    "peak3GainDb" -> R.string.param_peak3_gain
    "peak3Q" -> R.string.param_peak3_q
    "thresholdDb" -> R.string.param_threshold
    "ratio" -> R.string.param_ratio
    "maxRangeDb" -> R.string.param_max_range
    "kneeDb" -> R.string.param_knee
    "attackMs" -> R.string.param_attack
    "releaseMs" -> R.string.param_release
    "centerFreqHz" -> R.string.param_center_freq
    "q" -> R.string.param_q
    "maxReductionDb" -> R.string.param_max_reduction
    "makeupDb" -> R.string.param_makeup
    "ceilingDb" -> R.string.param_ceiling
    "driveDb" -> R.string.param_drive
    "toneHz" -> R.string.param_tone
    "outputDb" -> R.string.param_output_db
    "type" -> R.string.param_type
    "rateHz" -> R.string.param_rate
    "depth" -> R.string.param_depth
    "shape" -> R.string.param_shape
    "stereoPhase" -> R.string.param_stereo_phase
    "mode" -> R.string.param_mode
    "lfoRateHz" -> R.string.param_lfo_rate
    "lfoDepthOct" -> R.string.param_lfo_depth
    "depthMs" -> R.string.param_depth_ms
    "width" -> R.string.param_width
    "voices" -> R.string.param_voices
    "delayMs" -> R.string.param_delay_ms
    "detuneCents" -> R.string.param_detune_cents
    "size" -> R.string.param_size
    "decayS" -> R.string.param_decay
    "damping" -> R.string.param_damping
    "preDelayMs" -> R.string.param_predelay
    "semitones" -> R.string.param_semitones
    "cents" -> R.string.param_cents
    "amount" -> R.string.param_amount
    "direction" -> R.string.param_direction
    "algorithm" -> R.string.param_algorithm
    "interval" -> R.string.param_interval
    "holdOnly" -> R.string.param_hold_only
    "feed" -> R.string.param_feed
    "stages" -> R.string.param_stages
    "depthCents" -> R.string.param_depth_cents
    "bassMonoHz" -> R.string.param_bass_mono
    "bits" -> R.string.param_bits
    "shimmer" -> R.string.editor_shimmer
    "tail" -> R.string.editor_tail
    else -> null
}

internal fun paramOptionLabelsRes(paramName: String): List<Int>? = when (paramName) {
    "direction" -> listOf(R.string.param_opt_dir_up, R.string.param_opt_dir_down, R.string.param_opt_dir_both)
    "algorithm" -> listOf(R.string.param_opt_algo_granular, R.string.param_opt_algo_hq)
    "interval" -> listOf(R.string.param_opt_interval_5, R.string.param_opt_interval_7, R.string.param_opt_interval_12)
    "type" -> listOf(R.string.param_opt_sat_soft, R.string.param_opt_sat_overdrive, R.string.param_opt_sat_fuzz)
    "mode" -> listOf(R.string.param_opt_filter_lp, R.string.param_opt_filter_hp, R.string.param_opt_filter_bp)
    "shape" -> listOf(R.string.param_opt_shape_sine, R.string.param_opt_shape_square)
    "pingPong", "holdOnly" -> listOf(R.string.param_opt_off, R.string.param_opt_on)
    else -> null
}

private val PercentParams = setOf(
    "mix", "depth", "width", "feedback", "damping", "amount", "duck", "feed",
    "stereoPhase", "gain0", "gain1", "gain2", "gain3", "size", "wetMix",
)

internal fun formatParamValue(
    paramName: String,
    value: Float,
    secondUnit: String = "s",
    centerLabel: String = "C",
    leftPrefix: String = "L",
    rightPrefix: String = "R",
): String = when {
    paramName in PercentParams -> "${(value * 100f).roundToInt()}%"
    paramName == "pan" -> when {
        abs(value) < 0.02f -> centerLabel
        value < 0f -> "$leftPrefix ${(-value * 100f).roundToInt()}%"
        else -> "$rightPrefix ${(value * 100f).roundToInt()}%"
    }
    paramName.endsWith("Db") -> when {
        abs(value) < 0.05f -> "0 dB"
        value > 0f -> String.format(Locale.ROOT, "+%.1f dB", value).replace(".0 ", " ")
        else -> String.format(Locale.ROOT, "%.1f dB", value).replace(".0 ", " ")
    }
    paramName == "decayS" -> String.format(Locale.ROOT, "%.1f %s", value, secondUnit).replace(".0 ", " ")
    paramName.endsWith("Ms") -> if (value < 10f && abs(value - value.roundToInt()) >= 0.05f) {
        String.format(Locale.ROOT, "%.1f ms", value)
    } else "${value.roundToInt()} ms"
    paramName.endsWith("Hz") || paramName.endsWith("Freq") -> if (value >= 1000f) {
        String.format(Locale.ROOT, "%.1f kHz", value / 1000f).replace(".0 ", " ")
    } else if (value < 10f && abs(value - value.roundToInt()) >= 0.05f) {
        String.format(Locale.ROOT, "%.2f Hz", value).trimEnd('0').trimEnd('.')
    } else "${value.roundToInt()} Hz"
    paramName == "semitones" -> {
        val st = value.roundToInt()
        if (st > 0) "+$st st" else "$st st"
    }
    paramName == "cents" || paramName == "depthCents" -> "${value.roundToInt()} ct"
    paramName == "ratio" -> String.format(Locale.ROOT, "%.1f:1", value).replace(".0:", ":")
    paramName == "lfoDepthOct" -> String.format(Locale.ROOT, "%.1f oct", value).replace(".0 ", " ")
    paramName == "bits" -> "${value.roundToInt()} bit"
    paramName == "voices" || paramName == "stages" -> "${value.roundToInt()}"
    else -> String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')
}
