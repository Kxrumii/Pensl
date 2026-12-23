package id.voca.engine

/** Susunan efek kreatif bawaan. */
object CreativePresets {
    /** `SOURCE → PENDAR → LIMITER → OUTPUT` dengan setelan awal tiap node. Limiter menahan puncak sinyal wet. */
    fun pendar(): GraphSpec {
        val nodes = listOf(NodeType.SOURCE, NodeType.PENDAR, NodeType.LIMITER, NodeType.OUTPUT)
            .mapIndexed { id, type -> NodeSpec(id, type, false, type.defaults()) }
        return GraphSpec(nodes, nodes.zipWithNext { a, b -> EdgeSpec(a.id, b.id) })
    }
}
