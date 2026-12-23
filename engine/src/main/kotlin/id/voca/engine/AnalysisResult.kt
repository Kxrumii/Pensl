package id.voca.engine

/**
 * Hasil analisis seluruh-sinyal dari mesin native. Nilai `-Infinity` dipertahankan: [lufs] untuk sinyal senyap atau
 * di bawah gerbang, [peakDb] untuk sinyal senyap digital. Pemanggil harus memeriksa `isFinite()` sebelum menghitung gain.
 *
 * @property lufs loudness terintegrasi (BS.1770-4)
 * @property peakDb puncak sampel terbesar kedua kanal, dBFS
 * @property noiseFloorDb persentil 10 RMS jendela 200 ms setelah HPF 85 Hz; -120 bila sinyal kosong
 * @property roomToneDb persentil 50 dari jendela yang sama
 * @property frames jumlah frame yang dianalisis
 * @property truePeakDb puncak 4x oversampling kedua kanal, dBTP
 */
data class AnalysisResult(
    val lufs: Double,
    val peakDb: Double,
    val noiseFloorDb: Double,
    val roomToneDb: Double,
    val frames: Long,
    val truePeakDb: Double = peakDb,
)
