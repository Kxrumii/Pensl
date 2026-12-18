package id.voca.audio.core.text

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Teks yang dikirim dari ViewModel atau core ke UI tanpa menjadi string jadi, supaya bahasanya
 * ditentukan saat ditampilkan (mengikuti bahasa sistem), bukan saat teks dibuat.
 *
 * - [Resource]: teks dari `strings.xml` dengan argumen. Argumen boleh berupa [UiText] lain.
 * - [Plain]: teks yang bukan milik aplikasi, mis. judul buatan pengguna atau pesan dari exception.
 */
sealed interface UiText {
    data class Resource(
        @StringRes val id: Int,
        val args: List<Any> = emptyList(),
    ) : UiText

    data class Quantity(
        @PluralsRes val id: Int,
        val count: Int,
        val args: List<Any> = emptyList(),
    ) : UiText

    data class Plain(val value: String) : UiText

    /**
     * Mengubah jadi string. [getString] dan [getQuantityString] disuntikkan supaya logika
     * penyusunannya bisa dites tanpa Android.
     */
    fun resolve(
        getString: (Int, Array<Any>) -> String,
        getQuantityString: (Int, Int, Array<Any>) -> String,
    ): String = when (this) {
        is Plain -> value
        is Resource -> getString(id, resolveArgs(args, getString, getQuantityString))
        is Quantity -> getQuantityString(id, count, resolveArgs(args, getString, getQuantityString))
    }

    fun asString(context: Context): String = resolve(
        getString = { id, args -> context.getString(id, *args) },
        getQuantityString = { id, count, args -> context.resources.getQuantityString(id, count, *args) },
    )

    companion object {
        fun of(@StringRes id: Int, vararg args: Any): UiText = Resource(id, args.toList())

        fun plain(value: String): UiText = Plain(value)

        private fun resolveArgs(
            args: List<Any>,
            getString: (Int, Array<Any>) -> String,
            getQuantityString: (Int, Int, Array<Any>) -> String,
        ): Array<Any> = Array(args.size) { i ->
            val a = args[i]
            if (a is UiText) a.resolve(getString, getQuantityString) else a
        }
    }
}

/** Mengubah [UiText] jadi string di dalam composable. Ikut berubah saat konfigurasi (bahasa) berubah. */
@Composable
fun UiText.asString(): String = asString(LocalContext.current)
