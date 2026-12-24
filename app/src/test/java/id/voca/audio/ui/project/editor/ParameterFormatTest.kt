package id.voca.audio.ui.project.editor

import id.voca.audio.core.project.ProjectDocument
import id.voca.engine.EdgeSpec
import id.voca.engine.GraphSpec
import id.voca.engine.NodeSpec
import id.voca.engine.NodeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParameterFormatTest {
    @Test
    fun canShiftNode_matches_serial_swap_constraints() {
        val base = ProjectDocument(
            "test",
            GraphSpec(
                listOf(NodeSpec(0, NodeType.SOURCE), NodeSpec(1, NodeType.OUTPUT)),
                listOf(EdgeSpec(0, 1)),
            ),
        )
        val chain = base
            .insert(EdgeSpec(0, 1), NodeType.GAIN)
            .insert(EdgeSpec(2, 1), NodeType.REVERB)
        assertFalse(canShiftNode(chain, 2, up = true))
        assertTrue(canShiftNode(chain, 2, up = false))
        assertTrue(canShiftNode(chain, 3, up = true))
        assertFalse(canShiftNode(chain, 3, up = false))

        val parallel = base.insert(EdgeSpec(0, 1), NodeType.DELAY, parallel = true)
        val mixId = parallel.graph.nodes.single { it.type == NodeType.MIX }.id
        assertFalse(canShiftNode(parallel, mixId, up = true))
        assertFalse(canShiftNode(parallel, 2, up = true))
    }

    @Test
    fun formatParamValue_adds_units_and_pan_directions() {
        assertEquals("88%", formatParamValue("amount", 0.88f))
        assertEquals("0 dB", formatParamValue("gainDb", 0f))
        assertEquals("+3.5 dB", formatParamValue("gainDb", 3.5f))
        assertEquals("-6 dB", formatParamValue("ceilingDb", -6f))
        assertEquals("8 dtk", formatParamValue("decayS", 8f, secondUnit = "dtk"))
        assertEquals("1.2 kHz", formatParamValue("cutoffHz", 1200f))
        assertEquals("250 Hz", formatParamValue("lowFreq", 250f))
        assertEquals("25 ms", formatParamValue("delayMs", 25f))
        assertEquals("+7 st", formatParamValue("semitones", 7f))
        assertEquals("20 ct", formatParamValue("depthCents", 20f))
        assertEquals("2.2:1", formatParamValue("ratio", 2.2f))
        assertEquals("8 bit", formatParamValue("bits", 8f))
        assertEquals("3", formatParamValue("voices", 3f))
        assertEquals("T", formatParamValue("pan", 0f, centerLabel = "T", leftPrefix = "Ki", rightPrefix = "Ka"))
        assertEquals("Ki 50%", formatParamValue("pan", -0.5f, centerLabel = "T", leftPrefix = "Ki", rightPrefix = "Ka"))
        assertEquals("Ka 25%", formatParamValue("pan", 0.25f, centerLabel = "T", leftPrefix = "Ki", rightPrefix = "Ka"))
    }

    @Test
    fun enum_options_and_catalog_filter_cover_all_effects() {
        assertEquals(3, paramOptionLabelsRes("direction")!!.size)
        assertEquals(2, paramOptionLabelsRes("algorithm")!!.size)
        assertEquals(3, paramOptionLabelsRes("interval")!!.size)
        assertEquals(3, paramOptionLabelsRes("type")!!.size)
        assertEquals(3, paramOptionLabelsRes("mode")!!.size)
        assertEquals(2, paramOptionLabelsRes("shape")!!.size)
        assertNotNull(paramOptionLabelsRes("pingPong"))
        assertNotNull(paramOptionLabelsRes("holdOnly"))

        val echoMatches = filterEffectCatalog("gema", EffectCategory.ALL, { effectLabel(it) }, { "" })
        assertTrue(echoMatches.any { it.type == NodeType.DELAY })
        assertTrue(echoMatches.any { it.type == NodeType.REVERB })

        val modMatches = filterEffectCatalog("", EffectCategory.MODULATION, { effectLabel(it) }, { "" })
        assertTrue(modMatches.all { it.category == EffectCategory.MODULATION })
        assertTrue(modMatches.any { it.type == NodeType.CHORUS })

        // Pastikan seluruh tipe node efek + NR masuk katalog.
        val expected = NodeType.entries.filter { it != NodeType.SOURCE && it != NodeType.OUTPUT }.toSet()
        assertEquals(expected, EffectCatalog.map { it.type }.toSet())
    }
}
