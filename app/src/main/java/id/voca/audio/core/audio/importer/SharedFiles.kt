package id.voca.audio.core.audio.importer

/**
 * Menyaring URI yang datang dari menu Bagikan. Pengirimnya aplikasi lain, jadi isinya tidak dipercaya: hanya
 * dokumen `content://` milik aplikasi lain yang dibaca. Tanpa ini, pengirim bisa menyuruh aplikasi membaca berkas
 * pribadinya sendiri (database, rekaman) lalu menyimpannya ke folder umum.
 */
object SharedFiles {
    /** Batas berkas sekali jalan; URI-nya ikut dikirim ke service dalam satu intent. */
    const val MAX_FILES = 100

    private const val SCHEME = "content://"

    fun accept(uris: List<String>, ownAuthorities: Set<String>): List<String> =
        uris.distinct().filter { isForeign(it, ownAuthorities) }.take(MAX_FILES)

    private fun isForeign(uri: String, ownAuthorities: Set<String>): Boolean {
        if (!uri.startsWith(SCHEME)) return false
        val authority = uri.substring(SCHEME.length).takeWhile { it !in "/?#" }
        // Authority yang sah tidak memakai %xx; Android menerjemahkannya sebelum mencari provider.
        if ('%' in authority) return false
        // "userId@authority" menunjuk provider yang sama.
        val provider = authority.substringAfterLast('@')
        return provider.isNotEmpty() && provider !in ownAuthorities
    }
}
