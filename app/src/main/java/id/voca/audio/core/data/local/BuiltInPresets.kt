package id.voca.audio.core.data.local

/**
 * Konfigurasi 3 preset bawaan Mode Latihan (Presentasi, Voice Acting, Menyanyi).
 * Fitur Clue disiapkan sebagai saklar (enableClue = false) untuk iterasi berikutnya.
 */
object BuiltInPresets {
    const val CODE_PRESENTATION = "PRESENTATION"
    const val CODE_VOICE_ACTING = "VOICE_ACTING"
    const val CODE_SINGING = "SINGING"

    fun createDefaults(nowMs: Long): List<PracticePresetEntity> = listOf(
        PracticePresetEntity(
            code = CODE_PRESENTATION,
            name = "Presentasi",
            description = "Latihan presentasi/sidang dengan timer target, skrip, materi referensi, dan rekaman.",
            isBuiltIn = true,
            enableTimer = true,
            enableText = true,
            enableClue = false,
            enableReference = true,
            enableRecordWhilePractice = true,
            defaultTargetDurationSec = 300,
            createdAt = nowMs,
            updatedAt = nowMs,
        ),
        PracticePresetEntity(
            code = CODE_VOICE_ACTING,
            name = "Voice Acting",
            description = "Latihan naskah voice acting dengan timer, teks naskah, referensi audio/gambar, dan rekaman.",
            isBuiltIn = true,
            enableTimer = true,
            enableText = true,
            enableClue = false,
            enableReference = true,
            enableRecordWhilePractice = true,
            defaultTargetDurationSec = 120,
            createdAt = nowMs,
            updatedAt = nowMs,
        ),
        PracticePresetEntity(
            code = CODE_SINGING,
            name = "Menyanyi",
            description = "Latihan vokal/menyanyi dengan lirik, referensi musik/partitur, dan opsi rekam untuk Studio.",
            isBuiltIn = true,
            enableTimer = false,
            enableText = true,
            enableClue = false,
            enableReference = true,
            enableRecordWhilePractice = true,
            defaultTargetDurationSec = 210,
            createdAt = nowMs,
            updatedAt = nowMs,
        ),
    )
}
