package id.voca.audio.core.audio

import androidx.annotation.StringRes
import id.voca.audio.R

/** Tahap pemrosesan Studio yang ditampilkan ke pengguna (layar Studio dan notifikasi). */
enum class ProcessingStage {
    ANALYZING,
    NOISE_REDUCTION,
    DSP,
}

@StringRes
fun ProcessingStage.labelRes(): Int = when (this) {
    ProcessingStage.ANALYZING -> R.string.proc_stage_analyzing
    ProcessingStage.NOISE_REDUCTION -> R.string.proc_stage_noise_reduction
    ProcessingStage.DSP -> R.string.proc_stage_dsp
}

/**
 * Kemajuan pemrosesan keseluruhan. [fraction] bernilai 0..1, atau null bila tahap saat ini
 * tidak bisa diukur (mis. jalur MossFormer2 yang memuat seluruh rekaman sekaligus).
 */
data class ProcessingProgress(
    val stage: ProcessingStage,
    val fraction: Float?,
) {
    val percent: Int? get() = fraction?.let { (it * 100f).toInt().coerceIn(0, 100) }

    /** Kemajuan dalam per mil (0..1000), untuk bar notifikasi yang lebih halus. */
    val permille: Int? get() = fraction?.let { (it * 1000f).toInt().coerceIn(0, 1000) }
}

/**
 * Memetakan kemajuan tiap segmen (analisis masukan, pengurangan noise, analisis keluaran, DSP)
 * ke satu angka keseluruhan yang tidak pernah turun. Bobot kasar mengikuti waktu relatif tiap
 * segmen; ketepatannya tidak penting selama angkanya terus maju.
 */
internal class ProgressPlan(
    withNoiseReduction: Boolean,
    private val sink: (ProcessingProgress) -> Unit,
) {
    private val weights = if (withNoiseReduction) {
        floatArrayOf(0.04f, 0.46f, 0.04f, 0.46f)
    } else {
        floatArrayOf(0.08f, 0f, 0f, 0.92f)
    }
    private val stages = arrayOf(
        ProcessingStage.ANALYZING,
        ProcessingStage.NOISE_REDUCTION,
        ProcessingStage.ANALYZING,
        ProcessingStage.DSP,
    )
    private var highest = 0f

    fun report(segment: Int, fractionInSegment: Float) {
        var start = 0f
        for (i in 0 until segment) start += weights[i]
        val overall = (start + weights[segment] * fractionInSegment.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        if (overall < highest) return
        highest = overall
        sink(ProcessingProgress(stages[segment], overall))
    }

    /** Menandai segmen yang dilewati (mis. hasil denoise dari cache) sebagai selesai. */
    fun skip(segment: Int) = report(segment, 1f)
}
