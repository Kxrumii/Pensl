package id.voca.audio.ui.record

import id.voca.audio.core.audio.DenoiserModel

/**
 * Cara memperbaiki suara yang ditawarkan ke pengguna. Tiap cara menentukan apakah Noise Reduction
 * dan rantai DSP dipakai, jadi layar tidak perlu menampilkan dua pengaturan terpisah.
 */
enum class EnhanceMode {
    /** Noise Reduction lalu DSP. Bawaan. */
    AUTO,

    /** DSP saja, tanpa model. Tidak butuh unduhan. */
    POLISH_ONLY,

    /** Noise Reduction saja, tanpa EQ, kompresor, dan normalisasi. */
    NR_ONLY,
}

/** Hasil pemetaan mode ke pengaturan pemrosesan. [model] kosong berarti tanpa Noise Reduction. */
data class EnhancePlan(val model: DenoiserModel?, val applyDsp: Boolean)

/**
 * Memetakan [mode] ke pengaturan pemrosesan. [override] adalah model pilihan pengguna di bagian
 * Lanjutan, dan [defaultModel] model bawaan dari Settings.
 */
fun planFor(mode: EnhanceMode, override: DenoiserModel?, defaultModel: DenoiserModel): EnhancePlan = when (mode) {
    EnhanceMode.AUTO -> EnhancePlan(override ?: defaultModel, applyDsp = true)
    EnhanceMode.POLISH_ONLY -> EnhancePlan(null, applyDsp = true)
    EnhanceMode.NR_ONLY -> EnhancePlan(override ?: defaultModel, applyDsp = false)
}

/**
 * Mode untuk rekaman yang dibuka kembali, dari catatan yang tersimpan: [dspPreset] bernilai
 * `NONE` berarti tanpa DSP, dan [modelId] kosong berarti tanpa model. Rekaman yang belum punya hasil
 * ([hasResult] false) memakai mode bawaan [EnhanceMode.AUTO], bukan menebak dari catatan yang kosong.
 */
fun modeOf(hasResult: Boolean, modelId: String?, dspPreset: String?, noDspMarker: String): EnhanceMode = when {
    !hasResult -> EnhanceMode.AUTO
    dspPreset == noDspMarker -> EnhanceMode.NR_ONLY
    modelId == null -> EnhanceMode.POLISH_ONLY
    else -> EnhanceMode.AUTO
}
