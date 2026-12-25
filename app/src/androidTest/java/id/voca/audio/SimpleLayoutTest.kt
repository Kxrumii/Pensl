package id.voca.audio

import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import id.voca.audio.core.audio.playback.PlaybackState
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.project.ProjectDocument
import id.voca.audio.ui.project.ProjectState
import id.voca.audio.ui.project.SimpleProjectWorkspace
import id.voca.audio.ui.theme.Appearance
import id.voca.audio.ui.theme.ThemeMode
import id.voca.audio.ui.theme.VocaTheme
import org.junit.Rule
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
class SimpleLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun controlsRemainReachableAcrossWindows() {
        val sizes = listOf(360 to 660, 720 to 260, 559 to 320, 560 to 320, 639 to 479,
            640 to 480, 800 to 1200, 1200 to 800)
        val doc = ProjectDocument("asli", EffectPresets.graph(EffectPresets.byId("asli"), null), simpleMode = true)
        val playback = mutableStateOf(PlaybackState(durationMs = 10000))
        data class Window(val size: Pair<Int, Int>, val language: String, val scale: Float, val theme: ThemeMode)
        val config = mutableStateOf(Window(sizes.first(), "en", 1f, ThemeMode.LIGHT))
        compose.setContent {
            key(config.value) {
                val (size, lang, scale, theme) = config.value
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.ForcedSize(DpSize(size.first.dp, size.second.dp)) then
                        DeviceConfigurationOverride.FontScale(scale) then
                        DeviceConfigurationOverride.Locales(LocaleList(lang))
                ) {
                    VocaTheme(Appearance(theme)) {
                        SimpleProjectWorkspace(
                            doc, ProjectState(document = doc, ready = true), playback, true, true,
                            onSeek = {}, onTogglePlay = {}, onToggleLoop = {}, onCompareOriginal = {},
                            onCompareClean = {}, onCompareResult = {}, onToggleNr = {}, onOpenModels = {},
                            onSelectPreset = {}, onApplyPreview = {}, onCancelPreview = {}, onOpenCanvas = {},
                            onOpenExport = {},
                        )
                    }
                }
            }
        }
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        for (lang in listOf("en", "id")) {
            val locale = android.content.res.Configuration(app.resources.configuration)
            locale.setLocale(Locale.forLanguageTag(lang))
            val strings = app.createConfigurationContext(locale)
            for (theme in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) for (scale in listOf(1f, 2f)) for (size in sizes) {
                compose.runOnIdle { config.value = Window(size, lang, scale, theme) }
                try {
                    compose.onNodeWithContentDescription(strings.getString(R.string.project_play))
                        .assertIsDisplayed().assertIsEnabled()
                    for (label in listOf(R.string.editor_result, R.string.simple_nr_title,
                        R.string.simple_open_canvas, R.string.export_action)) {
                        compose.onNodeWithText(strings.getString(label)).performScrollTo().assertIsDisplayed()
                    }
                } catch (failure: AssertionError) {
                    throw AssertionError("Window ${config.value}", failure)
                }
            }
        }
    }
}
