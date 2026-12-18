package id.voca.audio.core.data.local

/**
 * Mode utama aplikasi VOCA yang membagi pipeline capture & review/studio.
 */
enum class SessionMode {
    PRACTICE,
    STUDIO_RECORD,
}

/**
 * Jenis materi referensi yang dilampirkan pada proyek Mode Latihan.
 */
enum class ReferenceType {
    NONE,
    PDF,
    IMAGE,
    AUDIO,
    VIDEO,
}

/**
 * Asal marker pada linimasa waveform sesi.
 */
enum class MarkerSource {
    SYSTEM,
    USER,
}

/**
 * Tipe marker linimasa tervalidasi untuk v1.0 (tanpa metrik kandidat eksperimental/palsu).
 */
enum class ValidatedMarkerType {
    LONG_PAUSE,
    USER_NOTE,
    SECTION_MARKER,
}

/**
 * Status unduhan lokal untuk masing-masing model AI Denoiser on-demand.
 */
enum class ModelDownloadStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    READY,
    FAILED,
}

/**
 * Jenis alat di halaman canvas. Daftar ini sekaligus Tool Registry v1: urutannya dipakai
 * pada menu tambah alat, dan tiap jenis punya ukuran awal sendiri (lihat [ToolRegistry]).
 */
enum class ToolType {
    TIMER,
    TEXT,
    PDF,
    IMAGE,
    AUDIO,
    MONITORING,
}

/** Ukuran alat di grid halaman. Arti tiap ukuran ada di [id.voca.audio.core.canvas.CanvasGridLayout]. */
enum class ToolSize {
    S,
    M,
    L,
    FULL,
}

/** Mode alat Timer. */
enum class TimerMode {
    COUNTDOWN,
    STOPWATCH,
}
