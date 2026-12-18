package id.voca.audio.domain.model

/**
 * Status pemrosesan analisis pascarekam untuk sebuah sesi latihan.
 * Sesi dan playback tetap harus dapat dibuka meski analisis gagal.
 */
enum class AnalysisStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED,
}
