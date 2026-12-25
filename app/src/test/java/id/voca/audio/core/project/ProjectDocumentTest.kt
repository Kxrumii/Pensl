package id.voca.audio.core.project

import id.voca.engine.*
import org.junit.Assert.*
import org.junit.Test

class ProjectDocumentTest {
    private val raw = ProjectDocument("asli", GraphSpec(listOf(NodeSpec(0, NodeType.SOURCE), NodeSpec(1, NodeType.OUTPUT)), listOf(EdgeSpec(0,1))))

    @Test fun branch_preserves_slots_and_does_not_mutate_original() {
        val branch = raw.insert(raw.graph.edges.single(), NodeType.SHIMMER, parallel = true)
        assertEquals(2, raw.graph.nodes.size)
        assertTrue(branch.complete)
        val mix = branch.graph.nodes.single { it.type == NodeType.MIX }
        assertEquals(setOf(0,1), branch.graph.edges.filter { it.to == mix.id }.map { it.slot }.toSet())
        val changed = branch.parameter(mix.id, 0, 0.75f)
        assertEquals(0.5f, mix.params[0])
        assertEquals(changed, ProjectDocument.decode(changed.encode()))
        assertThrows(IllegalArgumentException::class.java) { changed.parameter(mix.id, 0, Float.NaN) }
    }

    @Test fun draft_is_saved_but_not_rendered() {
        val doc = raw.copy(graph = raw.graph.copy(edges = emptyList()))
        assertFalse(doc.complete)
        assertEquals(doc, ProjectDocument.decode(doc.encode()))
        assertThrows(IllegalArgumentException::class.java) { ProjectDocument.decode("future") }
    }

    @Test fun every_effect_round_trips() {
        for (type in NodeType.entries.filter { it.maxInputs > 0 && it != NodeType.OUTPUT && !it.kotlinOnly }) {
            val doc = raw.insert(raw.graph.edges.single(), type)
            assertEquals(doc, ProjectDocument.decode(doc.encode()))
            assertEquals(raw.graph, doc.remove(2).graph)
        }
    }

    @Test fun simple_mode_and_nr_bypass_round_trip_and_decode_legacy_format() {
        val nr = Cleanup("GTCRN_SIMPLE", "hash123", 24f, 0.8f, bypass = true)
        val doc = raw.copy(cleanup = nr, simpleMode = true, positions = mapOf(ProjectDocument.NR_NODE_ID to androidx.compose.ui.geometry.Offset(16f, 32f)))
        assertEquals(doc, ProjectDocument.decode(doc.encode()))
        assertNull(doc.activeCleanup)
        assertEquals(1, doc.effectCount())

        val legacy = """
            V1 asli false false
            R GTCRN_SIMPLE hash123 30.0 1.0
            N 0 0 false
            N 1 1 false
            E 0 1 0
        """.trimIndent()
        val decoded = ProjectDocument.decode(legacy)
        assertFalse(decoded.simpleMode)
        assertFalse(decoded.cleanup!!.bypass)
        assertNotNull(decoded.activeCleanup)
    }

    @Test fun display_graph_inserts_nr_node_directly_after_source_and_validates() {
        val nr = Cleanup("GTCRN_SIMPLE", "hash123", 20f, 0.75f, bypass = false)
        val doc = raw.insert(raw.graph.edges.single(), NodeType.GAIN).copy(cleanup = nr)
        val displayed = doc.displayGraph()

        assertTrue(GraphValidator.validate(displayed).isEmpty())
        val nrNode = displayed.nodes.single { it.type == NodeType.NOISE_REDUCTION }
        assertEquals(ProjectDocument.NR_NODE_ID, nrNode.id)
        assertEquals(listOf(EdgeSpec(0, ProjectDocument.NR_NODE_ID, 0)), displayed.edges.filter { it.from == 0 })
        assertTrue(displayed.edges.any { it.from == ProjectDocument.NR_NODE_ID && it.to == 2 })
        // Native graph stays untouched for the C++ engine.
        assertTrue(doc.graph.nodes.none { it.type == NodeType.NOISE_REDUCTION })
        assertEquals(2, doc.effectCount())
    }

    @Test fun try_decode_distinguishes_legacy_pendar_future_version_and_corrupt() {
        val legacyPendar = """
            V1 pendar false false
            N 0 0 false
            N 1 1 false
            N 2 35 false mix=0.5
            E 0 2 0
            E 2 1 0
        """.trimIndent()
        assertEquals(DocumentDecode.Unsupported(legacyPendar = true), ProjectDocument.tryDecode(legacyPendar))
        assertThrows(UnsupportedDocumentException::class.java) { ProjectDocument.decode(legacyPendar) }

        val futureVersion = "V9 asli false false"
        assertEquals(DocumentDecode.Unsupported(legacyPendar = false), ProjectDocument.tryDecode(futureVersion))
        assertEquals(DocumentDecode.Corrupt, ProjectDocument.tryDecode("V1 asli false false\nN broken"))

        assertTrue(ProjectDocument.isLockedNrEdge(EdgeSpec(0, ProjectDocument.NR_NODE_ID, 0)))
        assertFalse(ProjectDocument.isLockedNrEdge(EdgeSpec(ProjectDocument.NR_NODE_ID, 2, 0)))
    }
}
