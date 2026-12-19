package id.voca.audio.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class MicPermissionTest {
    @Test
    fun izinDiberikanSelaluGranted() {
        assertEquals(MicAccess.GRANTED, micAccessOf(granted = true, askedBefore = true, canShowRationale = false))
        assertEquals(MicAccess.GRANTED, micAccessOf(granted = true, askedBefore = false, canShowRationale = false))
    }

    @Test
    fun belumPernahDimintaMasihBisaDiminta() {
        assertEquals(MicAccess.ASKABLE, micAccessOf(granted = false, askedBefore = false, canShowRationale = false))
    }

    @Test
    fun ditolakSekaliMasihBisaDimintaLagi() {
        assertEquals(MicAccess.ASKABLE, micAccessOf(granted = false, askedBefore = true, canShowRationale = true))
    }

    @Test
    fun ditolakPermanenDiblokir() {
        assertEquals(MicAccess.BLOCKED, micAccessOf(granted = false, askedBefore = true, canShowRationale = false))
    }
}
