package id.voca.audio.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import id.voca.audio.ui.theme.Appearance
import id.voca.audio.ui.theme.ThemeMode
import id.voca.audio.ui.theme.ThemeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Menyimpan pilihan tampilan (mode terang/gelap dan gaya tema) di DataStore.
 * Nilai tidak dikenal (misalnya dari versi lain) diperlakukan sebagai bawaan.
 */
class AppearanceRepository(private val store: DataStore<Preferences>) {

    val appearance: Flow<Appearance> = store.data.map { prefs ->
        Appearance(
            mode = parse(prefs[KEY_MODE], ThemeMode.SYSTEM),
            style = parse(prefs[KEY_STYLE], ThemeStyle.AUTO),
        )
    }

    val lastSimpleMode: Flow<Boolean> = store.data.map { prefs -> prefs[KEY_LAST_SIMPLE_MODE] ?: true }

    /** Dibaca sekali sebelum frame pertama supaya tema tidak berkedip. */
    suspend fun current(): Appearance = appearance.first()

    suspend fun currentSimpleMode(): Boolean = lastSimpleMode.first()

    suspend fun setLastSimpleMode(simple: Boolean) {
        store.edit { it[KEY_LAST_SIMPLE_MODE] = simple }
    }

    suspend fun setMode(mode: ThemeMode) {
        store.edit { it[KEY_MODE] = mode.name }
    }

    suspend fun setStyle(style: ThemeStyle) {
        store.edit { it[KEY_STYLE] = style.name }
    }

    private inline fun <reified T : Enum<T>> parse(raw: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == raw } ?: fallback

    private companion object {
        val KEY_MODE = stringPreferencesKey("theme_mode")
        val KEY_STYLE = stringPreferencesKey("theme_style")
        val KEY_LAST_SIMPLE_MODE = booleanPreferencesKey("last_simple_mode")
    }
}
