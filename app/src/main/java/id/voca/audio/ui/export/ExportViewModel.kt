package id.voca.audio.ui.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.voca.audio.core.audio.export.ExportCodec
import id.voca.audio.core.audio.export.ExportOptions
import id.voca.audio.core.audio.export.ExportSettings
import id.voca.audio.core.audio.export.FileNamePattern
import id.voca.audio.core.settings.BuiltinExportPreset
import id.voca.audio.core.settings.ExportPreferences
import id.voca.audio.core.settings.ExportPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExportFormState(
    val settings: ExportSettings = BuiltinExportPreset.QUICK.settings,
    val presets: List<ExportPreset> = emptyList(),
    val namePattern: String = FileNamePattern.DEFAULT,
    /** `null` = pakai judul project. */
    val title: String? = null,
    val artist: String = "",
    val album: String = "",
    /** Format yang bisa dipakai di perangkat ini. */
    val codecs: List<ExportCodec> = emptyList(),
    val ready: Boolean = false,
)

/** Isian lembar ekspor, dipakai layar project dan converter. */
class ExportViewModel(
    private val preferences: ExportPreferences,
    private val loadCodecs: suspend () -> List<ExportCodec>,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ExportFormState())
    val state: StateFlow<ExportFormState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val codecs = loadCodecs()
            val last = preferences.lastSettings.first()
            val pattern = preferences.namePattern.first()
            mutableState.update {
                it.copy(codecs = codecs, settings = usable(last, codecs), namePattern = pattern, ready = true)
            }
            preferences.presets.collect { presets -> mutableState.update { it.copy(presets = presets) } }
        }
    }

    fun change(settings: ExportSettings) = mutableState.update { it.copy(settings = usable(settings, it.codecs)) }

    fun applyPreset(preset: ExportPreset) = change(preset.settings)

    fun savePreset(name: String) {
        val settings = state.value.settings
        viewModelScope.launch { preferences.save(name, settings) }
    }

    fun deletePreset(name: String) {
        viewModelScope.launch { preferences.delete(name) }
    }

    fun setPattern(pattern: String) = mutableState.update { it.copy(namePattern = pattern) }

    fun setTitle(title: String) = mutableState.update { it.copy(title = title) }

    fun setArtist(artist: String) = mutableState.update { it.copy(artist = artist) }

    fun setAlbum(album: String) = mutableState.update { it.copy(album = album) }

    /** Menyimpan pilihan yang dipakai, supaya ekspor berikutnya mulai dari sana. */
    fun remember() {
        val current = state.value
        viewModelScope.launch { preferences.remember(current.settings, current.namePattern) }
    }

    private fun usable(settings: ExportSettings, codecs: List<ExportCodec>): ExportSettings {
        val codec = if (settings.codec in codecs || codecs.isEmpty()) settings.codec else codecs.first()
        return ExportOptions.normalize(settings.copy(codec = codec))
    }
}
