package id.voca.audio.core.audio.model

import id.voca.audio.core.audio.DenoiserModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiModelCatalogTest {

    @Test
    fun catalogCoversAllFiveDenoiserModelsWithValidHashesAndUrls() {
        val specs = AiModelCatalog.specs
        assertEquals(DenoiserModel.entries.size, specs.size)
        assertEquals(DenoiserModel.entries.toSet(), specs.map { it.model }.toSet())

        val hexSha256Regex = Regex("^[0-9a-f]{64}$")
        for (spec in specs) {
            assertTrue("URL must be HTTPS: ${spec.downloadUrl}", spec.downloadUrl.startsWith("https://"))
            assertTrue("Expected size must be positive", spec.expectedSizeBytes > 0L)
            assertTrue("SHA-256 must be 64 lowercase hex chars", hexSha256Regex.matches(spec.sha256))
            assertEquals(spec, AiModelCatalog.specFor(spec.model))
        }
    }

    @Test
    fun onlyMossFormer2RequiresHeavyDeviceWarning() {
        for (spec in AiModelCatalog.specs) {
            if (spec.model == DenoiserModel.MF2_48K_INT8) {
                assertTrue(spec.requiresHeavyDeviceWarning)
                assertEquals(6, spec.minRecommendedRamGb)
                assertEquals(48_000, spec.sampleRateHz)
            } else {
                assertFalse(spec.requiresHeavyDeviceWarning)
            }
        }
    }

    @Test
    fun allModelsAreDownloadedFromProjectReleaseMirrorWithUniqueFiles() {
        val prefix = "https://github.com/Kxrumii/Pensl/releases/download/models-v1/"
        for (spec in AiModelCatalog.specs) {
            assertTrue("URL harus mengarah ke mirror proyek: ${spec.downloadUrl}", spec.downloadUrl.startsWith(prefix))
            assertTrue("URL harus berakhir .onnx: ${spec.downloadUrl}", spec.downloadUrl.endsWith(".onnx"))
        }
        assertEquals(
            AiModelCatalog.specs.size,
            AiModelCatalog.specs.map { it.downloadUrl }.toSet().size,
        )
    }

    @Test
    fun everyModelHasPermissiveLicenseWithHttpsLinks() {
        val allowed = setOf("MIT", "Apache-2.0")
        for (spec in AiModelCatalog.specs) {
            val license = spec.license
            assertTrue("Lisensi tidak diizinkan: ${license.licenseName}", license.licenseName in allowed)
            assertTrue(license.projectName.isNotBlank())
            assertTrue(license.licenseUrl.startsWith("https://"))
            assertTrue(license.sourceUrl.startsWith("https://"))
        }
    }
}
