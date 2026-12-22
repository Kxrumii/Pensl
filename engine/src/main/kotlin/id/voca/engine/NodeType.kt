package id.voca.engine

/** Definisi satu parameter node. Nilai harus sama persis dengan tabel di mesin C++ (graph/nodes). */
data class ParamDef(val name: String, val default: Float, val min: Float, val max: Float)

/**
 * Tipe node graf. [id] dikirim ke mesin native sebagai angka, jadi tidak boleh berubah.
 * [maxInputs] adalah jumlah port masukan; SOURCE tidak punya masukan.
 */
enum class NodeType(val id: Int, val params: List<ParamDef>, val maxInputs: Int) {
    SOURCE(0, emptyList(), 0),
    OUTPUT(1, emptyList(), 1),
    GAIN(10, listOf(ParamDef("gainDb", 0f, -60f, 24f)), 1),
    PAN(11, listOf(ParamDef("pan", 0f, -1f, 1f)), 1),
    MIX(
        12,
        List(4) { ParamDef("gain$it", 1f, 0f, 2f) },
        4,
    ),
    DELAY(
        13,
        listOf(
            ParamDef("timeMs", 300f, 1f, 2000f),
            ParamDef("feedback", 0.35f, 0f, 0.95f),
            ParamDef("mix", 0.3f, 0f, 1f),
        ),
        1,
    );

    /** Salinan baru nilai bawaan parameter, aman diubah pemanggil. */
    fun defaults(): FloatArray = FloatArray(params.size) { params[it].default }

    companion object {
        private val byId = entries.associateBy { it.id }

        fun fromId(id: Int): NodeType? = byId[id]
    }
}
