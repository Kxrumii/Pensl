package id.voca.audio.core.settings

import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import id.voca.audio.R
import id.voca.audio.core.audio.export.BitDepth
import id.voca.audio.core.audio.export.ChannelMode
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.FileNamePattern
import id.voca.audio.core.audio.export.LoudnessTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Preset ekspor bawaan; tidak bisa diubah atau dihapus. */
enum class BuiltinExportPreset(
    @StringRes val nameRes: Int,
    @StringRes val descRes: Int,
    val settings: ExportSettings,
) {
    QUICK(
        R.string.export_preset_quick,
        R.string.export_preset_quick_desc,
        ExportSettings(ExportCodec.AAC, bitrateKbps = 192),
    ),
    PODCAST(
        R.string.export_preset_podcast,
        R.string.export_preset_podcast_desc,
        ExportSettings(
            ExportCodec.MP3,
            bitrateKbps = 128,
            channels = ChannelMode.MONO,
            loudness = LoudnessTarget.PODCAST,
            ceilingDbtp = -1.0,
        ),
    ),
    ARCHIVE(
        R.string.export_preset_archive,
        R.string.export_preset_archive_desc,
        ExportSettings(ExportCodec.FLAC),
    ),
}

/** @property builtin terisi untuk preset bawaan, yang namanya diambil dari teks aplikasi */
data class ExportPreset(val name: String, val settings: ExportSettings, val builtin: BuiltinExportPreset? = null)

private const val SEPARATOR = "\t"

/** Setelan ekspor sebagai satu teks, untuk disimpan. */
internal fun ExportSettings.encode(): String =
    listOf(codec.name, bitDepth.name, sampleRateHz, channels.name, bitrateKbps, vbrQuality ?: "", loudness.name, ceilingDbtp ?: "")
        .joinToString(SEPARATOR)

/** Kebalikan [encode]. `null` bila tidak dikenali, mis. ditulis versi aplikasi yang lebih baru. */
internal fun decodeExportSettings(text: String): ExportSettings? = decode(text.split(SEPARATOR))

private fun decode(fields: List<String>): ExportSettings? {
    if (fields.size != 8) return null
    val channels = when (fields[3]) {
        "true", ChannelMode.MONO.name -> ChannelMode.MONO
        "false", ChannelMode.SOURCE.name -> ChannelMode.SOURCE
        ChannelMode.STEREO.name -> ChannelMode.STEREO
        else -> return null
    }
    return ExportSettings(
        codec = ExportCodec.entries.firstOrNull { it.name == fields[0] } ?: return null,
        bitDepth = BitDepth.entries.firstOrNull { it.name == fields[1] } ?: return null,
        sampleRateHz = fields[2].toIntOrNull() ?: return null,
        channels = channels,
        bitrateKbps = fields[4].toIntOrNull() ?: return null,
        vbrQuality = fields[5].toIntOrNull(),
        loudness = LoudnessTarget.entries.firstOrNull { it.name == fields[6] } ?: return null,
        ceilingDbtp = fields[7].toDoubleOrNull(),
    )
}

/** Preset ekspor buatan pengguna serta setelan dan pola nama yang terakhir dipakai. */
class ExportPreferences(private val store: DataStore<Preferences>) {

    val presets: Flow<List<ExportPreset>> = store.data.map { prefs ->
        BuiltinExportPreset.entries.map { ExportPreset(it.name, it.settings, it) } + parsePresets(prefs[KEY_PRESETS])
    }

    val lastSettings: Flow<ExportSettings> = store.data.map { prefs ->
        prefs[KEY_LAST]?.let { decodeExportSettings(it) } ?: BuiltinExportPreset.QUICK.settings
    }

    val namePattern: Flow<String> = store.data.map { it[KEY_PATTERN] ?: FileNamePattern.DEFAULT }

    /** Preset bernama sama diganti. Nama kosong diabaikan. */
    suspend fun save(name: String, settings: ExportSettings) {
        val clean = name.replace(Regex("""[\s\p{Cntrl}]+"""), " ").trim().take(MAX_NAME)
        if (clean.isEmpty()) return
        edit { presets ->
            val at = presets.indexOfFirst { it.name == clean }
            if (at >= 0) presets[at] = ExportPreset(clean, settings) else presets.add(ExportPreset(clean, settings))
        }
    }

    /** Hanya preset buatan pengguna yang bisa dihapus. */
    suspend fun delete(name: String) = edit { presets -> presets.removeAll { it.name == name } }

    suspend fun remember(settings: ExportSettings, namePattern: String) {
        store.edit {
            it[KEY_LAST] = settings.encode()
            it[KEY_PATTERN] = namePattern
        }
    }

    private suspend fun edit(change: (MutableList<ExportPreset>) -> Unit) {
        store.edit { prefs ->
            val presets = parsePresets(prefs[KEY_PRESETS]).toMutableList()
            change(presets)
            prefs[KEY_PRESETS] = presets.joinToString("\n") { "${it.name}$SEPARATOR${it.settings.encode()}" }
        }
    }

    private fun parsePresets(raw: String?): List<ExportPreset> = raw.orEmpty().lineSequence().mapNotNull { line ->
        val fields = line.split(SEPARATOR)
        decode(fields.drop(1))?.let { ExportPreset(fields[0], it) }
    }.toList()

    private companion object {
        const val MAX_NAME = 40
        val KEY_PRESETS = stringPreferencesKey("presets")
        val KEY_LAST = stringPreferencesKey("last_settings")
        val KEY_PATTERN = stringPreferencesKey("name_pattern")
    }
}
