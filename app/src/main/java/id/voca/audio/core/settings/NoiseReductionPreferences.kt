package id.voca.audio.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import id.voca.audio.core.audio.DenoiserModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Model Noise Reduction bawaan bila pengguna belum memilih sendiri. */
val DefaultNoiseReductionModel: DenoiserModel = DenoiserModel.DPDFNET8_16K

/**
 * Menyimpan model Noise Reduction bawaan yang dipakai "Bersihkan otomatis". Nilai yang tidak
 * dikenal (mis. model yang dihapus di versi lain) kembali ke [DefaultNoiseReductionModel].
 */
class NoiseReductionPreferences(private val store: DataStore<Preferences>) {

    val defaultModel: Flow<DenoiserModel> = store.data.map { prefs -> parseDefaultModel(prefs[KEY_MODEL]) }

    suspend fun setDefaultModel(model: DenoiserModel) {
        store.edit { it[KEY_MODEL] = model.name }
    }

    private companion object {
        val KEY_MODEL = stringPreferencesKey("default_model")
    }
}

internal fun parseDefaultModel(raw: String?): DenoiserModel =
    DenoiserModel.entries.firstOrNull { it.name == raw } ?: DefaultNoiseReductionModel
