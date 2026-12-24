package id.voca.audio

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import id.voca.audio.core.project.ProjectDocument
import id.voca.engine.NodeType
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.core.audio.importer.ImportResult
import id.voca.audio.core.audio.importer.sampleMelody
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
        val source = sampleMelody(title) { app.resources.openRawResource(R.raw.after_rain) }
        val repository = app.container.projectRepository
        val imported = runBlocking { app.container.audioImporter.import(source) {} } as ImportResult.Success
        val id = imported.projectId
        fun visible(text: String): SemanticsNodeInteraction {
            compose.waitUntil(15_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
            return compose.onAllNodesWithText(text).onFirst().assertIsDisplayed()
        }
        fun waitForPreset(expected: String) {
            compose.waitUntil(10_000) { runBlocking { repository.get(id)?.presetId } == expected }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                visible(title).performClick()
                visible(app.getString(R.string.editor_canvas)).assertIsSelected()
                visible(app.getString(R.string.effect_preset_glow)).performClick()
                waitForPreset("pendar")
                visible(app.getString(R.string.editor_list)).performClick()
                scenario.recreate()
                visible(app.getString(R.string.editor_list)).assertIsSelected()
                compose.onNodeWithContentDescription(app.getString(R.string.editor_undo)).performClick()
                waitForPreset("asli")
                compose.onNodeWithContentDescription(app.getString(R.string.editor_redo)).performClick()
                waitForPreset("pendar")
                visible(app.getString(R.string.editor_canvas)).performClick()
                val card = hasContentDescription(app.getString(R.string.effect_preset_glow)) and hasClickAction()
                compose.onNode(card).performClick()
                val knob = hasContentDescription(app.getString(R.string.editor_shimmer)) and
                    SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
                compose.onNode(knob).performSemanticsAction(SemanticsActions.SetProgress) { it(.34f) }
                fun waitForGlow(value: Float) {
                    compose.waitUntil(10_000) {
                        val text = runBlocking { repository.get(id)?.document } ?: return@waitUntil false
                        ProjectDocument.decode(text).graph.nodes.single { it.type == NodeType.PENDAR }.params[6] == value
                    }
                }
                waitForGlow(.34f)
                visible(app.getString(R.string.editor_original)).performClick()
                visible(app.getString(R.string.editor_original)).assertIsSelected()
                visible(app.getString(R.string.editor_result)).performClick()
                compose.onNodeWithContentDescription(app.getString(R.string.editor_undo)).performClick()
                waitForGlow(.88f)
                compose.onNodeWithContentDescription(app.getString(R.string.editor_redo)).performClick()
                waitForGlow(.34f)
                visible(app.getString(R.string.editor_close)).performClick()
                visible(app.getString(R.string.effect_preset_natural)).performClick()
                visible(app.getString(R.string.editor_cancel)).performClick()
                waitForGlow(.34f)
                visible(app.getString(R.string.export_action)).assertIsEnabled()
            }
            assertEquals("pendar", runBlocking { repository.get(id)?.presetId })
        } finally {
            runBlocking { repository.delete(id) }
        }
    }
}
