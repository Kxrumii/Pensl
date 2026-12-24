package id.voca.engine

/** Susunan efek kreatif bawaan. */
object CreativePresets {
    /**
     * Preset Pendar multi-node (D-089) mengikuti alur sinyal paralel ala Purpl di atas graf DAG:
     * `Source -> Pitch(Choir) -> Chorus(Haze)` dan `Source + Chorus -> Shimmer`, lalu
     * `Chorus + Shimmer -> Mix(Blend) -> Saturation(Burn) -> EQ3(Tint) -> Mix(Dry/Wet) -> Limiter -> Output`.
     */
    fun pendar(): GraphSpec {
        val nodes = listOf(
            NodeSpec(0, NodeType.SOURCE),
            NodeSpec(1, NodeType.PITCH, false, floatArrayOf(7f, 0f, 0f)),
            NodeSpec(2, NodeType.CHORUS, false, floatArrayOf(0.40f, 3.4f, 1f, 0.70f, 3f, 120f, 7500f)),
            NodeSpec(3, NodeType.MIX, false, floatArrayOf(1f, 1f, 1f, 1f)),
            NodeSpec(
                4,
                NodeType.SHIMMER,
                false,
                floatArrayOf(0.8f, 8f, 0.3f, 0.88f, 0f, 1f, 0f, 0f, 100f, 18000f, 2f, 1f, 0.5f),
            ),
            NodeSpec(5, NodeType.MIX, false, floatArrayOf(0.85f, 1.35f, 1f, 1f)),
            NodeSpec(6, NodeType.SATURATION, false, floatArrayOf(6f, 12000f, 0f, 0f, 0f)),
            NodeSpec(7, NodeType.EQ3, false, floatArrayOf(250f, 0f, 1000f, 0f, 0.8f, 4000f, 0f)),
            NodeSpec(8, NodeType.MIX, false, floatArrayOf(0.5f, 0.5f, 1f, 1f)),
            NodeSpec(9, NodeType.LIMITER, false, floatArrayOf(-1f, 50f)),
            NodeSpec(10, NodeType.OUTPUT),
        )
        val edges = listOf(
            EdgeSpec(0, 1, 0),
            EdgeSpec(1, 2, 0),
            EdgeSpec(0, 3, 0),
            EdgeSpec(2, 3, 1),
            EdgeSpec(3, 4, 0),
            EdgeSpec(2, 5, 0),
            EdgeSpec(4, 5, 1),
            EdgeSpec(5, 6, 0),
            EdgeSpec(6, 7, 0),
            EdgeSpec(0, 8, 0),
            EdgeSpec(7, 8, 1),
            EdgeSpec(8, 9, 0),
            EdgeSpec(9, 10, 0),
        )
        return GraphSpec(nodes, edges)
    }
}
