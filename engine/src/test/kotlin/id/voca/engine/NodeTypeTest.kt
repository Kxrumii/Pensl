package id.voca.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NodeTypeTest {
    @Test
    fun ids_and_max_inputs_match_native() {
        assertEquals(0, NodeType.SOURCE.id)
        assertEquals(1, NodeType.OUTPUT.id)
        assertEquals(10, NodeType.GAIN.id)
        assertEquals(11, NodeType.PAN.id)
        assertEquals(12, NodeType.MIX.id)
        assertEquals(13, NodeType.DELAY.id)
        assertEquals(14, NodeType.HPF.id)
        assertEquals(15, NodeType.EQ3.id)
        assertEquals(16, NodeType.EXPANDER.id)
        assertEquals(17, NodeType.DEESSER.id)
        assertEquals(18, NodeType.COMPRESSOR.id)
        assertEquals(19, NodeType.LIMITER.id)
        assertEquals(0, NodeType.SOURCE.maxInputs)
        assertEquals(1, NodeType.OUTPUT.maxInputs)
        assertEquals(1, NodeType.GAIN.maxInputs)
        assertEquals(1, NodeType.PAN.maxInputs)
        assertEquals(4, NodeType.MIX.maxInputs)
        assertEquals(1, NodeType.DELAY.maxInputs)
        assertEquals(1, NodeType.HPF.maxInputs)
        assertEquals(1, NodeType.EQ3.maxInputs)
        assertEquals(1, NodeType.EXPANDER.maxInputs)
        assertEquals(1, NodeType.DEESSER.maxInputs)
        assertEquals(1, NodeType.COMPRESSOR.maxInputs)
        assertEquals(1, NodeType.LIMITER.maxInputs)
    }

    @Test
    fun param_tables_match_native_exactly() {
        fun table(t: NodeType) = t.params.map { listOf(it.name, it.default, it.min, it.max) }
        assertEquals(emptyList<Any>(), table(NodeType.SOURCE))
        assertEquals(emptyList<Any>(), table(NodeType.OUTPUT))
        assertEquals(listOf(listOf("gainDb", 0f, -60f, 24f)), table(NodeType.GAIN))
        assertEquals(listOf(listOf("pan", 0f, -1f, 1f)), table(NodeType.PAN))
        assertEquals(
            listOf(
                listOf("gain0", 1f, 0f, 2f),
                listOf("gain1", 1f, 0f, 2f),
                listOf("gain2", 1f, 0f, 2f),
                listOf("gain3", 1f, 0f, 2f),
            ),
            table(NodeType.MIX),
        )
        assertEquals(
            listOf(
                listOf("timeMs", 300f, 1f, 2000f),
                listOf("feedback", 0.35f, 0f, 0.95f),
                listOf("mix", 0.3f, 0f, 1f),
            ),
            table(NodeType.DELAY),
        )
        assertEquals(listOf(listOf("cutoffHz", 85f, 20f, 400f)), table(NodeType.HPF))
        assertEquals(
            listOf(
                listOf("lowFreq", 150f, 40f, 1000f),
                listOf("lowGainDb", 0f, -18f, 18f),
                listOf("midFreq", 320f, 100f, 8000f),
                listOf("midGainDb", 0f, -18f, 18f),
                listOf("midQ", 1.2f, 0.2f, 8f),
                listOf("highFreq", 6000f, 1000f, 16000f),
                listOf("highGainDb", 0f, -18f, 18f),
            ),
            table(NodeType.EQ3),
        )
        assertEquals(
            listOf(
                listOf("thresholdDb", -44f, -80f, 0f),
                listOf("ratio", 2.2f, 1f, 10f),
                listOf("maxRangeDb", 14f, 0f, 40f),
                listOf("kneeDb", 6f, 0f, 24f),
                listOf("attackMs", 5f, 0.1f, 100f),
                listOf("releaseMs", 140f, 5f, 2000f),
            ),
            table(NodeType.EXPANDER),
        )
        assertEquals(
            listOf(
                listOf("centerFreqHz", 6500f, 2000f, 12000f),
                listOf("q", 1.6f, 0.3f, 8f),
                listOf("thresholdDb", -22f, -60f, 0f),
                listOf("maxReductionDb", 6f, 0f, 24f),
                listOf("attackMs", 2f, 0.1f, 50f),
                listOf("releaseMs", 45f, 5f, 500f),
            ),
            table(NodeType.DEESSER),
        )
        assertEquals(
            listOf(
                listOf("thresholdDb", -18f, -60f, 0f),
                listOf("ratio", 2.2f, 1f, 20f),
                listOf("kneeDb", 6f, 0f, 24f),
                listOf("attackMs", 10f, 0.1f, 200f),
                listOf("releaseMs", 120f, 5f, 2000f),
                listOf("makeupDb", 0f, -12f, 24f),
            ),
            table(NodeType.COMPRESSOR),
        )
        assertEquals(
            listOf(
                listOf("ceilingDb", -1f, -24f, 0f),
                listOf("releaseMs", 50f, 5f, 500f),
            ),
            table(NodeType.LIMITER),
        )
    }

    @Test
    fun defaults_follow_param_table() {
        assertArrayEquals(floatArrayOf(300f, 0.35f, 0.3f), NodeType.DELAY.defaults(), 0f)
        assertArrayEquals(floatArrayOf(), NodeType.SOURCE.defaults(), 0f)
        // Setiap pemanggilan menghasilkan salinan baru, jadi mengubahnya tidak merusak tabel.
        val a = NodeType.GAIN.defaults()
        a[0] = 9f
        assertArrayEquals(floatArrayOf(0f), NodeType.GAIN.defaults(), 0f)
    }

    @Test
    fun from_id_resolves_known_and_rejects_unknown() {
        assertEquals(NodeType.MIX, NodeType.fromId(12))
        assertNull(NodeType.fromId(99))
        assertNull(NodeType.fromId(-1))
    }

    @Test
    fun noise_reduction_is_kotlin_only() {
        val t = NodeType.NOISE_REDUCTION
        assertEquals(40, t.id)
        assertEquals(1, t.maxInputs)
        assertEquals(
            listOf(
                listOf("modelIndex", 1f, 0f, 4f),
                listOf("attenuationLimitDb", 30f, 0f, 60f),
                listOf("wetMix", 1f, 0f, 1f),
            ),
            t.params.map { listOf(it.name, it.default, it.min, it.max) },
        )
        assertEquals(true, t.kotlinOnly)
        assertEquals(t, NodeType.fromId(40))
        // Hanya NOISE_REDUCTION yang tidak dikenal mesin.
        assertEquals(listOf(NodeType.NOISE_REDUCTION), NodeType.entries.filter { it.kotlinOnly })
    }
}
