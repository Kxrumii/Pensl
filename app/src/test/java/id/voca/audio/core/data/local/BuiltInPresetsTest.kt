package id.voca.audio.core.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInPresetsTest {

    @Test
    fun defaultsIncludeAllThreeBuiltInPresetsWithClueDisabled() {
        val defaults = BuiltInPresets.createDefaults(nowMs = 1_000L)
        assertEquals(3, defaults.size)
        assertEquals(
            listOf(
                BuiltInPresets.CODE_PRESENTATION,
                BuiltInPresets.CODE_VOICE_ACTING,
                BuiltInPresets.CODE_SINGING,
            ),
            defaults.map { it.code },
        )

        for (preset in defaults) {
            assertTrue(preset.isBuiltIn)
            assertFalse("Clue stays deferred per plan", preset.enableClue)
            assertTrue(preset.enableText)
            assertTrue(preset.enableReference)
            assertTrue(preset.enableRecordWhilePractice)
            assertTrue(preset.defaultTargetDurationSec > 0)
        }
    }
}
