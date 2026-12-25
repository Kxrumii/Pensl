package id.voca.audio.ui.export

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import id.voca.audio.core.audio.export.ChannelMode
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.LoudnessTarget
import id.voca.audio.core.settings.BuiltinExportPreset
import id.voca.audio.core.settings.ExportPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ExportViewModelTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val preferences by lazy {
        ExportPreferences(
            PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "export.preferences_pb") }),
        )
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        // Pengumpul preset di viewModelScope dibatalkan dulu, selagi Main masih ada.
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun model(codecs: List<ExportCodec> = ExportCodec.entries): ExportViewModel = runBlocking {
        ExportViewModel(preferences) { codecs }.also { model -> model.state.first { it.ready } }
    }

    private fun ExportViewModel.await(condition: (ExportFormState) -> Boolean) = runBlocking { state.first(condition) }

    @Test
    fun it_starts_with_the_last_settings() {
        runBlocking { preferences.remember(BuiltinExportPreset.ARCHIVE.settings, "{judul} {preset}") }

        val state = model().state.value

        assertEquals(ExportCodec.FLAC, state.settings.codec)
        assertEquals("{judul} {preset}", state.namePattern)
    }

    @Test
    fun a_format_the_device_cannot_encode_falls_back_to_an_available_one() {
        runBlocking { preferences.remember(ExportSettings(ExportCodec.OPUS), "{judul}") }

        val state = model(listOf(ExportCodec.WAV, ExportCodec.MP3)).state.value

        assertEquals(ExportCodec.WAV, state.settings.codec)
    }

    @Test
    fun changes_are_kept_within_what_the_format_allows() {
        val model = model()

        model.change(ExportSettings(ExportCodec.OPUS, sampleRateHz = 44_100, bitrateKbps = 320, loudness = LoudnessTarget.PODCAST))

        val settings = model.state.value.settings
        assertEquals(48_000, settings.sampleRateHz)
        assertEquals(192, settings.bitrateKbps)
        assertEquals(-1.0, settings.ceilingDbtp!!, 0.0)
    }

    @Test
    fun presets_can_be_saved_applied_and_deleted() {
        val model = model()
        model.change(ExportSettings(ExportCodec.WAV, channels = ChannelMode.MONO))

        model.savePreset("Mono")
        model.change(ExportSettings(ExportCodec.MP3))
        val saved = model.await { state -> state.presets.any { it.name == "Mono" } }.presets.last()
        model.applyPreset(saved)

        assertEquals(ExportSettings(ExportCodec.WAV, channels = ChannelMode.MONO), model.state.value.settings)

        model.deletePreset("Mono")
        assertEquals(3, model.await { state -> state.presets.size == 3 }.presets.size)
    }

    @Test
    fun remember_stores_the_current_choice() {
        val model = model()
        model.change(ExportSettings(ExportCodec.MP3, bitrateKbps = 320))
        model.setPattern("{tanggal}")

        model.remember()

        assertEquals(320, runBlocking { preferences.lastSettings.first { it.codec == ExportCodec.MP3 } }.bitrateKbps)
        assertEquals("{tanggal}", runBlocking { preferences.namePattern.first { it == "{tanggal}" } })
    }
}
