package id.voca.audio.core.canvas

import id.voca.audio.core.data.local.ToolSize

/** Posisi satu alat di grid, dalam satuan sel. [index] mengacu ke urutan alat yang diberikan. */
data class GridPlacement(
    val index: Int,
    val row: Int,
    val column: Int,
    val columnSpan: Int,
    val rowSpan: Int,
)

data class GridLayoutResult(
    val placements: List<GridPlacement>,
    val rowCount: Int,
)

/**
 * Susunan grid halaman. Jumlah kolom bergantung orientasi (2 di portrait, 4 di landscape) dan ukuran
 * alat memakai sel dengan tinggi baris tetap:
 *
 * | Ukuran | Kolom | Baris |
 * |---|---|---|
 * | S | 1 | 1 |
 * | M | 2 | 1 |
 * | L | 2 | 2 |
 * | FULL | semua kolom | 4 |
 *
 * Lebar dibatasi jumlah kolom. Alat ditempatkan berurutan di sel kosong pertama yang muat (baris demi
 * baris), jadi sel yang tersisa di samping alat besar terisi alat kecil berikutnya.
 */
object CanvasGridLayout {
    const val COLUMNS_PORTRAIT = 2
    const val COLUMNS_LANDSCAPE = 4
    const val FULL_ROWS = 4

    fun span(size: ToolSize, columns: Int): Pair<Int, Int> {
        require(columns >= 1) { "columns harus positif" }
        val (cols, rows) = when (size) {
            ToolSize.S -> 1 to 1
            ToolSize.M -> 2 to 1
            ToolSize.L -> 2 to 2
            ToolSize.FULL -> columns to FULL_ROWS
        }
        return cols.coerceAtMost(columns) to rows
    }

    fun place(sizes: List<ToolSize>, columns: Int): GridLayoutResult {
        val occupied = mutableListOf<BooleanArray>()
        fun row(r: Int): BooleanArray {
            while (occupied.size <= r) occupied += BooleanArray(columns)
            return occupied[r]
        }

        val placements = sizes.mapIndexed { index, size ->
            val (colSpan, rowSpan) = span(size, columns)
            var r = 0
            var found: GridPlacement? = null
            while (found == null) {
                for (c in 0..columns - colSpan) {
                    val fits = (0 until rowSpan).all { dr ->
                        (0 until colSpan).all { dc -> !row(r + dr)[c + dc] }
                    }
                    if (fits) {
                        for (dr in 0 until rowSpan) for (dc in 0 until colSpan) row(r + dr)[c + dc] = true
                        found = GridPlacement(index, r, c, colSpan, rowSpan)
                        break
                    }
                }
                r++
            }
            found
        }
        val rowCount = placements.maxOfOrNull { it.row + it.rowSpan } ?: 0
        return GridLayoutResult(placements, rowCount)
    }
}
