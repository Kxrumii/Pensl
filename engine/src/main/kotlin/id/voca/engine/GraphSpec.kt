package id.voca.engine

/** Satu node di graf. [params] berurutan sesuai [NodeType.params]. */
data class NodeSpec(
    val id: Int,
    val type: NodeType,
    val bypass: Boolean = false,
    val params: FloatArray = type.defaults(),
) {
    // FloatArray memakai kesamaan referensi secara bawaan, jadi dibandingkan isinya di sini.
    override fun equals(other: Any?): Boolean =
        other is NodeSpec && id == other.id && type == other.type && bypass == other.bypass &&
            params.contentEquals(other.params)

    override fun hashCode(): Int = 31 * (31 * (31 * id + type.hashCode()) + bypass.hashCode()) + params.contentHashCode()
}

/** Kabel dari keluaran node [from] ke port masukan [slot] node [to]. */
data class EdgeSpec(val from: Int, val to: Int, val slot: Int = 0)

data class GraphSpec(val nodes: List<NodeSpec>, val edges: List<EdgeSpec>)
