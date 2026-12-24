package id.voca.audio.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import id.voca.audio.core.audio.export.BitDepth
import id.voca.audio.core.audio.export.ChannelMode
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.LoudnessTarget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ExportPreferencesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val file by lazy { File(tmp.root, "export.preferences_pb") }

    private fun TestScope.preferences() =
        ExportPreferences(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }))

    private val custom = ExportSettings(
        ExportCodec.WAV, bitDepth = BitDepth.PCM24, sampleRateHz = 0, channels = ChannelMode.MONO,
        loudness = LoudnessTarget.BROADCAST, ceilingDbtp = -2.0,
    )

    @Test
    fun the_built_in_presets_are_quick_podcast_and_archive() = runTest {
        val presets = preferences().presets.first()

        assertEquals(BuiltinExportPreset.entries.toList(), presets.map { it.builtin })
        val (quick, podcast, archive) = presets.map { it.settings }
        assertEquals(ExportSettings(ExportCodec.AAC, bitrateKbps = 192), quick)
        assertEquals(ExportCodec.MP3, podcast.codec)
        assertEquals(128, podcast.bitrateKbps)
        assertEquals(true, podcast.mono)
        assertEquals(LoudnessTarget.PODCAST, podcast.loudness)
        assertEquals(ExportSettings(ExportCodec.FLAC), archive)
    }

    @Test
    fun a_saved_preset_is_read_back_and_can_be_deleted() = runTest {
        val preferences = preferences()

        preferences.save("  Arsip\tpita\n", custom)
        preferences.save("Demo", ExportSettings(ExportCodec.MP3, vbrQuality = 2))
        preferences.save("Demo", ExportSettings(ExportCodec.MP3, vbrQuality = 0))

        val saved = preferences.presets.first().filter { it.builtin == null }
        assertEquals(listOf("Arsip pita", "Demo"), saved.map { it.name })
        assertEquals(custom, saved[0].settings)
        assertEquals(0, saved[1].settings.vbrQuality)

        preferences.delete("Arsip pita")
        assertEquals(listOf("Demo"), preferences.presets.first().filter { it.builtin == null }.map { it.name })
    }

    @Test
    fun built_in_presets_cannot_be_deleted_and_blank_names_are_ignored() = runTest {
        val preferences = preferences()

        preferences.save("   ", custom)
        BuiltinExportPreset.entries.forEach { preferences.delete(it.name) }

        assertEquals(3, preferences.presets.first().size)
        assertNull(preferences.presets.first().firstOrNull { it.builtin == null })
    }

    @Test
    fun the_last_settings_and_pattern_are_remembered() = runTest {
        val preferences = preferences()
        assertEquals(BuiltinExportPreset.QUICK.settings, preferences.lastSettings.first())
        assertEquals("{judul}", preferences.namePattern.first())

        preferences.remember(custom, "{judul} {tanggal}")

        assertEquals(custom, preferences.lastSettings.first())
        assertEquals("{judul} {tanggal}", preferences.namePattern.first())
    }

    @Test
    fun legacy_boolean_channel_values_decode_cleanly() {
        assertEquals(ChannelMode.MONO, decodeExportSettings("MP3\tPCM16\t48000\ttrue\t128\t\tPODCAST\t-1.0")?.channels)
        assertEquals(ChannelMode.SOURCE, decodeExportSettings("AAC\tPCM16\t48000\tfalse\t192\t\tNONE\t")?.channels)
        assertEquals(ChannelMode.STEREO, decodeExportSettings("WAV\tPCM24\t48000\tSTEREO\t192\t\tNONE\t")?.channels)
        assertEquals(ChannelMode.MONO, decodeExportSettings("FLAC\tPCM16\t48000\tMONO\t192\t\tNONE\t")?.channels)
    }
}
