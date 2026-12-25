package id.voca.audio

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.core.audio.importer.ImportResult
import id.voca.audio.core.audio.importer.sampleMelody
import id.voca.audio.core.project.ProjectDocument
import id.voca.engine.NodeType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/** Hanya paket pengujian yang boleh membuat project sementara di Library. */
class EditorJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun sampleToCanvasAndListRetainsPresetAndHistoryAcrossRecreation() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as VocaApplication
        assumeTrue(app.packageName.endsWith(".v2test"))
        val title = "Canvas " + System.nanoTime()
        val source = sampleMelody(title) { app.resources.openRawResource(R.raw.sketsa_terakhir) }
        val repository = app.container.projectRepository
        val imported = runBlocking { app.container.audioImporter.import(source) {} } as ImportResult.Success
        val id = imported.projectId

        fun visibleText(resId: Int): SemanticsNodeInteraction {
            val text = app.getString(resId)
            compose.waitUntil(15_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
            return compose.onAllNodesWithText(text).onFirst().assertIsDisplayed()
        }

        fun visibleRaw(text: String): SemanticsNodeInteraction {
            compose.waitUntil(15_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
            return compose.onAllNodesWithText(text).onFirst().assertIsDisplayed()
        }

        fun enabledDesc(resId: Int): SemanticsNodeInteraction {
            val matcher = hasContentDescription(app.getString(resId)) and isEnabled()
            compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
            return compose.onAllNodes(matcher).onFirst().assertIsDisplayed()
        }

        fun waitForPreset(expected: String) {
            compose.waitUntil(10_000) { runBlocking { repository.get(id)?.presetId } == expected }
        }

        fun waitForShimmer(value: Float) {
            compose.waitUntil(10_000) {
                val text = runBlocking { repository.get(id)?.document } ?: return@waitUntil false
                ProjectDocument.decode(text).graph.nodes.single { it.type == NodeType.SHIMMER }.params[3] == value
            }
        }

        fun ensureCanvasMode() {
            val toCanvas = hasContentDescription(app.getString(R.string.mode_switch_to_canvas)) and isEnabled()
            val more = hasContentDescription(app.getString(R.string.editor_menu_more)) and isEnabled()
            compose.waitUntil(15_000) {
                compose.onAllNodes(toCanvas).fetchSemanticsNodes().isNotEmpty() ||
                    compose.onAllNodes(more).fetchSemanticsNodes().isNotEmpty()
            }
            if (compose.onAllNodes(toCanvas).fetchSemanticsNodes().isNotEmpty()) {
                compose.onAllNodes(toCanvas).onFirst().performClick()
            }
            enabledDesc(R.string.editor_menu_more)
        }

        fun openMoreMenuItem(itemRes: Int) {
            enabledDesc(R.string.editor_menu_more).performClick()
            visibleText(itemRes).performClick()
        }

        fun selectPresetInEditor(presetRes: Int) {
            val moreDesc = app.getString(R.string.editor_menu_more)
            if (compose.onAllNodesWithContentDescription(moreDesc).fetchSemanticsNodes().isNotEmpty()) {
                openMoreMenuItem(R.string.editor_menu_presets)
            }
            visibleText(presetRes).performClick()
        }

        fun ensureResultModeOrToggleAb(targetRes: Int) {
            val original = app.getString(R.string.editor_original)
            val result = app.getString(R.string.editor_result)
            val isOriginalTarget = targetRes == R.string.editor_original
            if (isOriginalTarget && compose.onAllNodesWithText(result).fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithText(result).performClick()
                visibleText(R.string.editor_original).assertIsSelected()
            } else if (!isOriginalTarget && compose.onAllNodesWithText(original).fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithText(original).performClick()
                visibleText(R.string.editor_result).assertIsNotSelected()
            } else {
                visibleText(targetRes)
            }
        }

        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                visibleRaw(title).performClick()
                enabledDesc(R.string.export_action)
                ensureCanvasMode()
                selectPresetInEditor(R.string.effect_preset_glow)
                waitForPreset("pendar")

                // Switch to List mode, recreate Activity, verify List mode persists.
                openMoreMenuItem(R.string.editor_list)
                compose.waitUntil(10_000) {
                    val text = runBlocking { repository.get(id)?.document } ?: return@waitUntil false
                    ProjectDocument.decode(text).listMode
                }
                scenario.recreate()
                enabledDesc(R.string.editor_menu_more).performClick()
                visibleText(R.string.editor_canvas).assertIsDisplayed()
                // Dismiss dropdown menu by tapping Canvas? Wait: we want to stay in List first to test Undo/Redo.
                EspressoPressBack()
                enabledDesc(R.string.editor_undo).performClick()
                waitForPreset("asli")
                enabledDesc(R.string.editor_redo).performClick()
                waitForPreset("pendar")

                // Return to Canvas mode, tweak Shimmer Amount, verify A/B, Undo/Redo, and preview cancel.
                openMoreMenuItem(R.string.editor_canvas)
                val card = hasContentDescription("Shimmer") and hasClickAction()
                compose.waitUntil(15_000) { compose.onAllNodes(card).fetchSemanticsNodes().isNotEmpty() }
                compose.onNode(card).performClick()

                val knob = hasContentDescription(app.getString(R.string.param_amount)) and
                    SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
                compose.waitUntil(15_000) { compose.onAllNodes(knob).fetchSemanticsNodes().isNotEmpty() }
                compose.onNode(knob).performSemanticsAction(SemanticsActions.SetProgress) { it(.34f) }
                waitForShimmer(.34f)

                ensureResultModeOrToggleAb(R.string.editor_original)
                ensureResultModeOrToggleAb(R.string.editor_result)

                enabledDesc(R.string.editor_undo).performClick()
                waitForShimmer(.88f)
                enabledDesc(R.string.editor_redo).performClick()
                waitForShimmer(.34f)

                visibleText(R.string.editor_close).performClick()
                selectPresetInEditor(R.string.effect_preset_natural)
                visibleText(R.string.editor_cancel).performClick()
                waitForShimmer(.34f)
                enabledDesc(R.string.export_action).assertIsEnabled()
            }
            assertEquals("pendar", runBlocking { repository.get(id)?.presetId })
        } finally {
            runBlocking { repository.delete(id) }
        }
    }

    private fun EspressoPressBack() {
        androidx.test.espresso.Espresso.pressBack()
    }
}
