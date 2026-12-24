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
}
