package id.voca.audio.core.audio.model

import id.voca.audio.core.audio.DenoiserModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCapabilityCheckerTest {

    private val checker = DeviceCapabilityChecker()

    @Test
    fun lightweightModelOnModernDeviceReturnsNoWarning() {
        val spec = AiModelCatalog.specFor(DenoiserModel.GTCRN_SIMPLE)
        val device = DeviceSpec(
            totalRamBytes = 8L * 1024L * 1024L * 1024L,
            cpuCores = 8,
            is64Bit = true,
        )
        assertNull(checker.evaluateWarning(spec, device))
    }

    @Test
    fun mossFormer2AlwaysWarnsEvenOnHighRamDevice() {
        val spec = AiModelCatalog.specFor(DenoiserModel.MF2_48K_INT8)
        val device = DeviceSpec(
            totalRamBytes = 12L * 1024L * 1024L * 1024L,
            cpuCores = 8,
            is64Bit = true,
        )
        val warning = checker.evaluateWarning(spec, device)
        assertNotNull(warning)
        assertFalse(warning!!.isHardRecommendedLimit)
    }

    @Test
    fun lowRamOr32BitFlagsHardRecommendedLimit() {
        val spec = AiModelCatalog.specFor(DenoiserModel.MF2_48K_INT8)
        val lowRamDevice = DeviceSpec(
            totalRamBytes = 4L * 1024L * 1024L * 1024L,
            cpuCores = 8,
            is64Bit = true,
        )
        val warningLowRam = checker.evaluateWarning(spec, lowRamDevice)
        assertNotNull(warningLowRam)
        assertTrue(warningLowRam!!.isHardRecommendedLimit)

        val bit32Device = DeviceSpec(
            totalRamBytes = 8L * 1024L * 1024L * 1024L,
            cpuCores = 4,
            is64Bit = false,
        )
        val warning32Bit = checker.evaluateWarning(AiModelCatalog.specFor(DenoiserModel.GTCRN_SIMPLE), bit32Device)
        assertNotNull(warning32Bit)
        assertTrue(warning32Bit!!.isHardRecommendedLimit)
    }
}
