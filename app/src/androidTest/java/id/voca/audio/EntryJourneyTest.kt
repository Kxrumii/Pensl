package id.voca.audio

import android.content.ContentValues
import android.content.Intent
import android.provider.MediaStore
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/** Hanya dijalankan pada emulator sementara dengan library kosong. */
class EntryJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as VocaApplication

    private val sharedTitle = "journey-${System.nanoTime()}"

    private fun freshLibrary(title: String, block: () -> Unit) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("freshLibrary") == "true")
        check(app.packageName.endsWith(".v2test"))
        val repository = app.container.projectRepository
        check(runBlocking { repository.observeAll().first().isEmpty() })
        try {
            block()
        } finally {
            runBlocking {
                val fixture = repository.observeAll().first().singleOrNull { it.title == title }
                if (fixture != null) repository.delete(fixture.id)
            }
        }
    }

    private fun text(res: Int): SemanticsNodeInteraction {
        val label = app.getString(res)
        compose.waitUntil(20_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(label)
    }

    @Test fun demoOpensPendarCanvas() = freshLibrary(app.getString(R.string.editor_demo_name)) {
        ActivityScenario.launch(MainActivity::class.java).use {
            text(R.string.editor_demo).performScrollTo().performClick()
            val card = hasContentDescription("Shimmer") and hasClickAction()
            compose.waitUntil(20_000) { compose.onAllNodes(card).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(card).assertIsDisplayed()
            compose.onNodeWithContentDescription(app.getString(R.string.editor_menu_more)).assertIsDisplayed()
        }
    }

    @Test fun sharedAudioOpensSimple() = freshLibrary(sharedTitle) {
        assertTrue(runBlocking { app.container.appearanceRepository.currentSimpleMode() })
        val resolver = app.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$sharedTitle.flac")
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/flac")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { out ->
                app.resources.openRawResource(R.raw.sketsa_terakhir).use { it.copyTo(out) }
            }
            val intent = Intent(app, MainActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "audio/flac"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            ActivityScenario.launch<MainActivity>(intent).use { scenario ->
                text(R.string.share_effects).performClick()
                text(R.string.simple_preset_title).performScrollTo().assertIsDisplayed()
                scenario.recreate()
                text(R.string.simple_preset_title).performScrollTo().assertIsDisplayed()
            }
        } finally {
            resolver.delete(uri, null, null)
        }
    }
}
