package id.voca.audio.core.canvas

/** Logika urutan murni untuk halaman dan alat, supaya bisa diuji tanpa database. */
object PageOrdering {

    /**
     * Memindahkan elemen [id] sebanyak [delta] posisi (negatif ke atas). Hasil dibatasi di ujung daftar.
     * Mengembalikan daftar yang sama bila [id] tidak ada atau tidak ada yang berubah.
     */
    fun <T> move(items: List<T>, id: T, delta: Int): List<T> {
        val from = items.indexOf(id)
        if (from < 0 || delta == 0) return items
        val to = (from + delta).coerceIn(0, items.lastIndex)
        if (to == from) return items
        val result = items.toMutableList()
        result.removeAt(from)
        result.add(to, id)
        return result
    }

    /** Posisi untuk elemen baru di akhir daftar. */
    fun nextPosition(existing: List<Int>): Int = (existing.maxOrNull() ?: -1) + 1

    /** Nomor halaman yang ditampilkan (mulai dari 1) untuk judul bawaan. */
    fun displayNumber(position: Int): Int = position + 1
}
