package id.voca.audio.ui.share

import androidx.lifecycle.ViewModel
import id.voca.audio.core.audio.importer.SharedFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update

/**
 * @property asking menunggu pengguna memilih
 * @property forLibrary dipilih "olah dengan efek", menunggu layar Library
 * @property forConverter dipilih "ubah format saja", menunggu layar converter
 */
data class ShareState(
    val asking: List<String> = emptyList(),
    val forLibrary: List<String> = emptyList(),
    val forConverter: List<String> = emptyList(),
)

/** Berkas dari menu Bagikan, disimpan di Activity sampai layar tujuannya mengambil. */
class ShareViewModel : ViewModel() {
    private val mutableState = MutableStateFlow(ShareState())
    val state: StateFlow<ShareState> = mutableState.asStateFlow()

    fun offer(uris: List<String>): Int {
        val old = mutableState.getAndUpdate { it.copy(asking = merge(it.asking, uris)) }
        return rejectedByLimit(old.asking, uris)
    }

    fun offerFromIntent(uris: List<String>, ownAuthorities: Set<String>): Int {
        val unique = uris.distinct()
        val accepted = SharedFiles.accept(unique, ownAuthorities)
        return unique.size - accepted.size + offer(accepted)
    }

    fun toLibrary(): Int {
        val old = mutableState.getAndUpdate {
            it.copy(asking = emptyList(), forLibrary = merge(it.forLibrary, it.asking))
        }
        return rejectedByLimit(old.forLibrary, old.asking)
    }

    fun toConverter(): Int {
        val old = mutableState.getAndUpdate {
            it.copy(asking = emptyList(), forConverter = merge(it.forConverter, it.asking))
        }
        return rejectedByLimit(old.forConverter, old.asking)
    }

    fun dismiss() = mutableState.update { it.copy(asking = emptyList()) }

    fun libraryTook(): List<String> = mutableState.getAndUpdate { it.copy(forLibrary = emptyList()) }.forLibrary

    /** Dipanggil sesudah [uris] masuk daftar, karena mencari namanya butuh waktu. */
    fun converterTook(uris: List<String>) = mutableState.update {
        it.copy(forConverter = it.forConverter - uris.toSet())
    }

    private fun rejectedByLimit(old: List<String>, new: List<String>) =
        ((old + new).distinct().size - SharedFiles.MAX_FILES).coerceAtLeast(0)

    private fun merge(old: List<String>, new: List<String>) = (old + new).distinct().take(SharedFiles.MAX_FILES)
}
