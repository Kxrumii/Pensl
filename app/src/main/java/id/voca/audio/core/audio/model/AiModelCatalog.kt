package id.voca.audio.core.audio.model

import id.voca.audio.R
import androidx.annotation.StringRes
import id.voca.audio.core.audio.DenoiserModel

/**
 * Lisensi dan sumber asli sebuah model, ditampilkan di layar model Noise Reduction.
 * Teks lengkap lisensi ikut terlampir di GitHub Release tempat model diunduh.
 */
data class ModelLicense(
    val projectName: String,
    val licenseName: String,
    val licenseUrl: String,
    val sourceUrl: String,
)

data class AiModelSpec(
    val model: DenoiserModel,
    val downloadUrl: String,
    val license: ModelLicense,
    val expectedSizeBytes: Long,
    val sha256: String,
    val sampleRateHz: Int,
    val minRecommendedRamGb: Int,
    val requiresHeavyDeviceWarning: Boolean,
    @StringRes val estimatedRtfNoteRes: Int,
)

/**
 * Katalog 5 model Noise Reduction offline. Semua berkas diunduh dari salinan di GitHub Release
 * proyek ini (tag `models-v1`) dan diperiksa SHA-256-nya sebelum dipakai.
 */
object AiModelCatalog {
    private const val MODELS_BASE_URL = "https://github.com/Kxrumii/VOCA/releases/download/models-v1"

    private val GTCRN_LICENSE = ModelLicense(
        projectName = "GTCRN (Rong Xiaobin)",
        licenseName = "MIT",
        licenseUrl = "https://github.com/Xiaobin-Rong/gtcrn/blob/main/LICENSE",
        sourceUrl = "https://github.com/Xiaobin-Rong/gtcrn",
    )
    private val DPDFNET_LICENSE = ModelLicense(
        projectName = "DPDFNet (CEVA)",
        licenseName = "Apache-2.0",
        licenseUrl = "https://github.com/ceva-ip/DPDFNet/blob/main/LICENSE",
        sourceUrl = "https://github.com/ceva-ip/DPDFNet",
    )
    private val MOSSFORMER2_LICENSE = ModelLicense(
        projectName = "MossFormer2 SE 48K (Alibaba, ClearerVoice-Studio)",
        licenseName = "Apache-2.0",
        licenseUrl = "https://github.com/modelscope/ClearerVoice-Studio/blob/main/LICENSE",
        sourceUrl = "https://github.com/modelscope/ClearerVoice-Studio",
    )

    val specs: List<AiModelSpec> = listOf(
        AiModelSpec(
            model = DenoiserModel.GTCRN_SIMPLE,
            downloadUrl = "$MODELS_BASE_URL/gtcrn_simple.onnx",
            license = GTCRN_LICENSE,
            expectedSizeBytes = 535_638L,
            sha256 = "e77603ac0c23dac3227dd2d7135b3a585cbee2679048aecfa886657d3ae1b534",
            sampleRateHz = 16_000,
            minRecommendedRamGb = 2,
            requiresHeavyDeviceWarning = false,
            estimatedRtfNoteRes = R.string.model_gtcrn_rtf,
        ),
        AiModelSpec(
            model = DenoiserModel.DPDFNET_BASELINE,
            downloadUrl = "$MODELS_BASE_URL/dpdfnet_baseline.onnx",
            license = DPDFNET_LICENSE,
            expectedSizeBytes = 8_791_035L,
            sha256 = "debaf0e8893479fca91b8b4c1eae8db195aa8980ccc9012f5809fde2b738151a",
            sampleRateHz = 16_000,
            minRecommendedRamGb = 2,
            requiresHeavyDeviceWarning = false,
            estimatedRtfNoteRes = R.string.model_dpdfnet_base_rtf,
        ),
        AiModelSpec(
            model = DenoiserModel.DPDFNET2_48K,
            downloadUrl = "$MODELS_BASE_URL/dpdfnet2_48khz_hr.onnx",
            license = DPDFNET_LICENSE,
            expectedSizeBytes = 10_596_848L,
            sha256 = "0b399f8a58dc4d70d8cd97541f5c39869406145193b957d00a03b66070944928",
            sampleRateHz = 48_000,
            minRecommendedRamGb = 4,
            requiresHeavyDeviceWarning = false,
            estimatedRtfNoteRes = R.string.model_dpdfnet2_48k_rtf,
        ),
        AiModelSpec(
            model = DenoiserModel.DPDFNET8_16K,
            downloadUrl = "$MODELS_BASE_URL/dpdfnet8.onnx",
            license = DPDFNET_LICENSE,
            expectedSizeBytes = 14_623_619L,
            sha256 = "2751c1f5a4e849d23a07c675b4c838158b249b42152f10cc318522dd339134f0",
            sampleRateHz = 16_000,
            minRecommendedRamGb = 4,
            requiresHeavyDeviceWarning = false,
            estimatedRtfNoteRes = R.string.model_dpdfnet8_rtf,
        ),
        AiModelSpec(
            model = DenoiserModel.MF2_48K_INT8,
            downloadUrl = "$MODELS_BASE_URL/mossformer2_se_48k_int8.onnx",
            license = MOSSFORMER2_LICENSE,
            expectedSizeBytes = 94_268_636L,
            sha256 = "2f98c2b3d16cd30f9367181a4328a813a5455121267138836f25218467957b54",
            sampleRateHz = 48_000,
            minRecommendedRamGb = 6,
            requiresHeavyDeviceWarning = true,
            estimatedRtfNoteRes = R.string.model_mossformer2_int8_rtf,
        ),
    )

    private val byModel: Map<DenoiserModel, AiModelSpec> = specs.associateBy { it.model }

    fun specFor(model: DenoiserModel): AiModelSpec =
        byModel[model] ?: error("Spesifikasi model tidak ditemukan untuk $model")
}
