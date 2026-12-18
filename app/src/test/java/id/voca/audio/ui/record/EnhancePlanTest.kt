package id.voca.audio.ui.record

import id.voca.audio.core.audio.DenoiserModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancePlanTest {
    private val default = DenoiserModel.DPDFNET8_16K

    @Test
    fun autoUsesDefaultModelWithDsp() {
        val plan = planFor(EnhanceMode.AUTO, null, default)
        assertEquals(default, plan.model)
        assertTrue(plan.applyDsp)
    }

    @Test
    fun overrideWinsOverDefaultInModelModes() {
        val auto = planFor(EnhanceMode.AUTO, DenoiserModel.GTCRN_SIMPLE, default)
        val nrOnly = planFor(EnhanceMode.NR_ONLY, DenoiserModel.GTCRN_SIMPLE, default)
        assertEquals(DenoiserModel.GTCRN_SIMPLE, auto.model)
        assertEquals(DenoiserModel.GTCRN_SIMPLE, nrOnly.model)
    }

    @Test
    fun polishOnlyHasNoModelEvenWithOverride() {
        val plan = planFor(EnhanceMode.POLISH_ONLY, DenoiserModel.GTCRN_SIMPLE, default)
        assertNull(plan.model)
        assertTrue(plan.applyDsp)
    }

    @Test
    fun nrOnlySkipsDsp() {
        val plan = planFor(EnhanceMode.NR_ONLY, null, default)
        assertEquals(default, plan.model)
        assertEquals(false, plan.applyDsp)
    }

    @Test
    fun modeIsRestoredFromSavedRecord() {
        assertEquals(EnhanceMode.NR_ONLY, modeOf("DPDFNET8_16K", "NONE", "NONE"))
        assertEquals(EnhanceMode.POLISH_ONLY, modeOf(null, "NATURAL_CLEAN", "NONE"))
        assertEquals(EnhanceMode.AUTO, modeOf("DPDFNET8_16K", "NATURAL_CLEAN", "NONE"))
        // Rekaman lama tanpa catatan DSP dan tanpa model dianggap hanya diproses DSP.
        assertEquals(EnhanceMode.POLISH_ONLY, modeOf(null, null, "NONE"))
    }
}
