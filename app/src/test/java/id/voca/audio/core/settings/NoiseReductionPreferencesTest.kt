package id.voca.audio.core.settings

import id.voca.audio.core.audio.DenoiserModel
import org.junit.Assert.assertEquals
import org.junit.Test

class NoiseReductionPreferencesTest {
    @Test
    fun defaultIsDpdfnet8() {
        assertEquals(DenoiserModel.DPDFNET8_16K, DefaultNoiseReductionModel)
    }

    @Test
    fun unknownOrMissingValueFallsBackToDefault() {
        assertEquals(DefaultNoiseReductionModel, parseDefaultModel(null))
        assertEquals(DefaultNoiseReductionModel, parseDefaultModel("MODEL_YANG_SUDAH_DIHAPUS"))
    }

    @Test
    fun knownValueIsParsed() {
        assertEquals(DenoiserModel.GTCRN_SIMPLE, parseDefaultModel("GTCRN_SIMPLE"))
        assertEquals(DenoiserModel.MF2_48K_INT8, parseDefaultModel(DenoiserModel.MF2_48K_INT8.name))
    }
}
