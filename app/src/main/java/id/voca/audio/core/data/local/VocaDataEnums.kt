package id.voca.audio.core.data.local

/** Asal berkas audio di Library. */
enum class AssetOrigin {
    RECORDING,
    IMPORT,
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
