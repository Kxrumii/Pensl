package id.voca.audio.core.preset

import id.voca.engine.AutoLevelResult
import id.voca.engine.GraphError
import id.voca.engine.GraphValidator
import id.voca.engine.NodeType
import id.voca.engine.StudioPresets
import org.junit.Assert.assertEquals
import org.junit.Test

class EffectPresetsTest {

    @Test
    fun catalog_lists_the_built_in_presets_in_menu_order() {
        assertEquals(
            listOf("asli", "natural", "podcast", "voiceover", "pendar", "ruang", "lofi"),
            EffectPresets.all.map { it.id },
        )
    }

    @Test
    fun every_preset_builds_a_valid_graph() {
        EffectPresets.all.forEach {
            assertEquals(it.id, emptyList<GraphError>(), GraphValidator.validate(EffectPresets.graph(it, null)))
        }
    }

    @Test
    fun asli_connects_source_straight_to_output() {
        val graph = EffectPresets.graph(EffectPresets.byId("asli"), null)
        assertEquals(listOf(NodeType.SOURCE, NodeType.OUTPUT), graph.nodes.map { it.type })
    }

    @Test
    fun unknown_id_falls_back_to_asli() {
        assertEquals("asli", EffectPresets.byId("tidak-ada").id)
    }

    @Test
    fun legacy_studio_names_map_to_presets() {
        assertEquals("natural", EffectPresets.fromLegacy("NATURAL_CLEAN"))
        assertEquals("podcast", EffectPresets.fromLegacy("PODCAST_WARM"))
        assertEquals("voiceover", EffectPresets.fromLegacy("VOICEOVER_CRISP"))
        assertEquals("asli", EffectPresets.fromLegacy("NONE"))
        assertEquals("asli", EffectPresets.fromLegacy(null))
    }

    @Test
    fun studio_presets_use_the_measured_levels() {
        val auto = AutoLevelResult(
            inputLufs = -24.0,
            preGainDb = 4.0,
            expanderThresholdDb = -50.0,
            normalizeGainDb = -3.0,
        )
        val graph = EffectPresets.graph(EffectPresets.byId("podcast"), auto)
        assertEquals(4f, graph.nodes.single { it.id == StudioPresets.PRE_GAIN_ID }.params[0])
        assertEquals(-3f, graph.nodes.single { it.id == StudioPresets.NORMALIZE_GAIN_ID }.params[0])
    }
}
