package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.ToolSize
import id.voca.audio.core.data.local.ToolType

/** Cara sebuah alat mendapat isinya. */
enum class ToolContent {
    /** Tanpa isi dari pengguna (Monitoring). */
    NONE,

    /** Teks yang diketik pengguna (Text). */
    TEXT,

    /** Angka target dan mode (Timer). */
    TIMER,

    /** Berkas dari picker yang disalin ke penyimpanan aplikasi (PDF, Gambar, Audio). */
    MEDIA,
}

/**
 * Deskripsi satu jenis alat di Tool Registry v1. Tidak memuat teks tampilan: label dan ikon
 * dirender di lapisan UI dari [type] supaya mengikuti bahasa perangkat.
 */
data class ToolSpec(
    val type: ToolType,
    val content: ToolContent,
    val defaultSize: ToolSize,
    val allowedSizes: List<ToolSize>,
    /** Ekstensi bawaan salinan media, dipakai bila nama berkas dari picker tidak punya ekstensi. */
    val mediaExtension: String? = null,
    /** Tipe MIME untuk picker; kosong bila alat tidak memakai media. */
    val mediaMimeTypes: List<String> = emptyList(),
)

object ToolRegistry {
    private val allSizes = listOf(ToolSize.S, ToolSize.M, ToolSize.L, ToolSize.FULL)

    /** Urutan daftar dipakai sebagai urutan menu "tambah alat". */
    val all: List<ToolSpec> = listOf(
        ToolSpec(ToolType.TIMER, ToolContent.TIMER, ToolSize.M, listOf(ToolSize.S, ToolSize.M, ToolSize.L)),
        ToolSpec(ToolType.TEXT, ToolContent.TEXT, ToolSize.L, allSizes),
        ToolSpec(
            ToolType.PDF, ToolContent.MEDIA, ToolSize.L, allSizes,
            mediaExtension = "pdf", mediaMimeTypes = listOf("application/pdf"),
        ),
        ToolSpec(
            ToolType.IMAGE, ToolContent.MEDIA, ToolSize.L, allSizes,
            mediaExtension = "jpg", mediaMimeTypes = listOf("image/*"),
        ),
        ToolSpec(
            ToolType.AUDIO, ToolContent.MEDIA, ToolSize.M, listOf(ToolSize.S, ToolSize.M, ToolSize.L),
            mediaExtension = "m4a", mediaMimeTypes = listOf("audio/*"),
        ),
        ToolSpec(ToolType.MONITORING, ToolContent.NONE, ToolSize.S, listOf(ToolSize.S, ToolSize.M, ToolSize.L)),
    )

    fun spec(type: ToolType): ToolSpec = all.first { it.type == type }

    fun spec(typeName: String): ToolSpec? =
        ToolType.entries.firstOrNull { it.name == typeName }?.let(::spec)

    /** Ukuran yang dipakai bila [size] tidak dikenal atau tidak diizinkan untuk [type]. */
    fun sanitizeSize(type: ToolType, size: String): ToolSize {
        val spec = spec(type)
        val parsed = ToolSize.entries.firstOrNull { it.name == size }
        return if (parsed != null && parsed in spec.allowedSizes) parsed else spec.defaultSize
    }
}
