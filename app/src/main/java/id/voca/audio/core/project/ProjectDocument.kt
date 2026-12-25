package id.voca.audio.core.project

import androidx.compose.ui.geometry.Offset
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.NoiseReductionModels
import id.voca.engine.*
import id.voca.audio.core.data.ProjectItem

fun ProjectItem.storedCleanup(): Cleanup? {
    if (!nrEnabled) return null
    val model = DenoiserModel.entries.find { it.name == nrModel } ?: return null
    return Cleanup.from(NoiseReductionRequest(model.ordinal, 30f, 1f))
}

/** Nama model stabil untuk penyimpanan. Indeks hanya dipakai saat berkomunikasi dengan mesin. */
data class Cleanup(val model: String, val hash: String, val attenuation: Float, val wet: Float, val bypass: Boolean = false) {
    fun request(): NoiseReductionRequest? {
        val index = DenoiserModel.entries.indexOfFirst { it.name == model }
        if (index < 0 || NoiseReductionModels.identityOf(index) != hash) return null
        return NoiseReductionRequest(index, attenuation, wet)
    }

    companion object {
        fun from(request: NoiseReductionRequest) = Cleanup(
            DenoiserModel.entries[request.modelIndex].name, NoiseReductionModels.identityOf(request.modelIndex),
            request.attenuationLimitDb, request.wetMix,
        )
    }
}

/** Error khusus untuk versi format dokumen atau ID node yang sudah dipensiunkan/belum dikenal. */
class UnsupportedDocumentException(val legacyPendar: Boolean, message: String) : IllegalArgumentException(message)

sealed interface DocumentDecode {
    data class Ok(val document: ProjectDocument) : DocumentDecode
    data class Unsupported(val legacyPendar: Boolean) : DocumentDecode
    data object Corrupt : DocumentDecode
}

/** NR berada di depan graf. Posisi kartu dan asal preset tidak memengaruhi kompilasi audio. */
data class ProjectDocument(
    val preset: String,
    val graph: GraphSpec,
    val positions: Map<Int, Offset> = emptyMap(),
    val cleanup: Cleanup? = null,
    val edited: Boolean = false,
    val listMode: Boolean = false,
    val manualLevels: Set<Int> = emptySet(),
    val simpleMode: Boolean = false,
) {
    init {
        require(graph.nodes.size in 2..64 && graph.edges.size <= 256)
        require(graph.nodes.all { n ->
            n.id in 0..1_000_000 && !n.type.kotlinOnly && n.params.size == n.type.params.size &&
                n.type.params.indices.all { i -> n.params[i] in n.type.params[i].min..n.type.params[i].max }
        })
        require(GraphValidator.validate(graph).isEmpty())
        require(positions.all { (id, p) -> (id == NR_NODE_ID || graph.nodes.any { it.id == id }) && p.x.isFinite() && p.y.isFinite() })
        require(cleanup == null || (cleanup.attenuation in 0f..60f && cleanup.wet in 0f..1f))
    }

    /** Cleanup yang benar-benar dijalankan (null bila NR dimatikan atau sedang di-bypass). */
    val activeCleanup: Cleanup? get() = cleanup?.takeUnless { it.bypass }

    /** Jumlah node efek termasuk node NR bila terpasang (tidak menghitung Sumber dan Keluaran). */
    fun effectCount(): Int =
        graph.nodes.count { it.type != NodeType.SOURCE && it.type != NodeType.OUTPUT } + if (cleanup != null) 1 else 0

    /**
     * Proyeksi graf untuk ditampilkan di Canvas dan Daftar: bila [cleanup] ada, menyisipkan node nyata
     * `NOISE_REDUCTION` tepat setelah `SOURCE` tanpa mengubah [graph] native yang dikirim ke mesin audio.
     */
    fun displayGraph(): GraphSpec {
        val nr = cleanup ?: return graph
        val source = graph.nodes.single { it.type == NodeType.SOURCE }
        val modelIndex = DenoiserModel.entries.indexOfFirst { it.name == nr.model }.coerceAtLeast(0)
        val nrNode = NodeSpec(
            id = NR_NODE_ID,
            type = NodeType.NOISE_REDUCTION,
            bypass = nr.bypass,
            params = floatArrayOf(modelIndex.toFloat(), nr.attenuation, nr.wet),
        )
        val rewiring = graph.edges.map { edge -> if (edge.from == source.id) edge.copy(from = NR_NODE_ID) else edge }
        return GraphSpec(
            nodes = listOf(source, nrNode) + graph.nodes.filter { it.id != source.id },
            edges = listOf(EdgeSpec(source.id, NR_NODE_ID, 0)) + rewiring,
        )
    }

    /** Node lepas tetap terlihat di draf. Hanya graf dengan semua jalur tersambung boleh diekspor. */
    val complete: Boolean get() {
        val used = graph.edges.mapTo(hashSetOf()) { it.from }
        val fed = graph.edges.mapTo(hashSetOf()) { it.to }
        return graph.nodes.all { (it.type == NodeType.SOURCE || it.id in fed) && (it.type == NodeType.OUTPUT || it.id in used) }
    }

    fun parameter(id: Int, index: Int, value: Float) = change(id) {
        it.copy(params = it.params.copyOf().apply { this[index] = value })
    }

    fun change(id: Int, action: (NodeSpec) -> NodeSpec): ProjectDocument {
        val old = graph.nodes.single { it.id == id }
        val next = action(old)
        val manual = id in measuredIds && old.params.first() != next.params.first()
        return copy(graph = graph.copy(nodes = graph.nodes.map { if (it.id == id) next else it }),
            manualLevels = if (manual) manualLevels + id else manualLevels, edited = true)
    }

    /** Hanya parameter pengukuran Studio yang mengikuti sumber. Pertahankan pilihan manual. */
    fun withLevels(reference: GraphSpec): ProjectDocument {
        val automatic = reference.nodes.filter { it.id in measuredIds && it.id !in manualLevels }.associateBy { it.id }
        return copy(graph = graph.copy(nodes = graph.nodes.map { n ->
            val ref = automatic[n.id]
            if (ref == null || ref.type != n.type) n
            else n.copy(params = n.params.copyOf().apply { this[0] = ref.params[0] })
        }))
    }

    fun insert(edge: EdgeSpec?, type: NodeType, parallel: Boolean = false, duplicate: NodeSpec? = null): ProjectDocument {
        val id = graph.nodes.maxOf { it.id } + 1
        val node = duplicate?.copy(id = id, params = duplicate.params.copyOf()) ?: NodeSpec(id, type)
        val nodes = graph.nodes.toMutableList().apply { add(node) }
        val edges = graph.edges.toMutableList()
        if (edge != null) {
            require(edges.remove(edge))
            edges += EdgeSpec(edge.from, id)
            if (parallel) {
                nodes += NodeSpec(id + 1, NodeType.MIX, params = floatArrayOf(.5f, .5f, 1f, 1f))
                edges += EdgeSpec(edge.from, id + 1)
                edges += EdgeSpec(id, id + 1, 1)
                edges += edge.copy(from = id + 1)
            } else edges += edge.copy(from = id)
        }
        return copy(graph = GraphSpec(nodes, edges), edited = true)
    }

    fun remove(id: Int): ProjectDocument {
        val input = graph.edges.singleOrNull { it.to == id }
        val edges = graph.edges.filter { it.to != id && it.from != id }.toMutableList()
        if (input != null) edges += graph.edges.filter { it.from == id }.map { it.copy(from = input.from) }
        return copy(graph = GraphSpec(graph.nodes.filterNot { it.id == id }, edges), positions = positions - id, edited = true)
    }

    /** Tukar dua simpul seri tanpa mengubah slot tujuan, termasuk di depan Mix. */
    fun shift(id: Int, up: Boolean): ProjectDocument {
        val link = graph.edges.single { if (up) it.to == id else it.from == id }
        val a = link.from
        val b = link.to
        require(graph.nodes.filter { it.id == a || it.id == b }.all { it.type.maxInputs == 1 && it.type != NodeType.OUTPUT })
        require(graph.edges.count { it.from == a } == 1 && graph.edges.count { it.from == b } == 1)
        fun swap(x: Int) = when (x) { a -> b; b -> a; else -> x }
        return copy(graph = graph.copy(edges = graph.edges.map { it.copy(from = swap(it.from), to = swap(it.to)) }),
            positions = positions.mapKeys { swap(it.key) }, edited = true)
    }

    // Rekaman teks berversi. Hanya ID internal, nama parameter mesin dan angka, tanpa string dari pengguna.
    fun encode() = buildString {
        appendLine("V1 $preset $edited $listMode $simpleMode")
        manualLevels.sorted().forEach { appendLine("M $it") }
        cleanup?.let { appendLine("R ${it.model} ${it.hash} ${it.attenuation} ${it.wet} ${it.bypass}") }
        for (n in graph.nodes) {
            append("N ${n.id} ${n.type.id} ${n.bypass}")
            n.type.params.forEachIndexed { i, p -> append(" ${p.name}=${n.params[i]}") }
            appendLine()
        }
        graph.edges.forEach { appendLine("E ${it.from} ${it.to} ${it.slot}") }
        positions.forEach { (id, p) -> appendLine("P $id ${p.x} ${p.y}") }
    }

    companion object {
        /** ID sintetis node Noise Reduction saat diproyeksikan lewat [displayGraph]. */
        const val NR_NODE_ID = -1
        private val measuredIds = setOf(StudioPresets.PRE_GAIN_ID, StudioPresets.EXPANDER_ID, StudioPresets.NORMALIZE_GAIN_ID)

        /** Kabel Sumber → NR tersemat otomatis dan tidak boleh disisipi atau diputus diam-diam. */
        fun isLockedNrEdge(edge: EdgeSpec): Boolean = edge.to == NR_NODE_ID

        fun tryDecode(text: String): DocumentDecode = try {
            DocumentDecode.Ok(decode(text))
        } catch (e: UnsupportedDocumentException) {
            DocumentDecode.Unsupported(legacyPendar = e.legacyPendar)
        } catch (_: Exception) {
            DocumentDecode.Corrupt
        }

        fun decode(text: String): ProjectDocument {
            require(text.length <= 128_000)
            val lines = text.trimEnd().lines()
            val head = lines.first().split(' ')
            if (head.firstOrNull() != "V1") {
                throw UnsupportedDocumentException(
                    legacyPendar = false,
                    message = "Unsupported document version: ${head.firstOrNull()}",
                )
            }
            require(head.size == 4 || head.size == 5)
            val nodes = mutableListOf<NodeSpec>()
            val edges = mutableListOf<EdgeSpec>()
            val positions = mutableMapOf<Int, Offset>()
            val manual = mutableSetOf<Int>()
            var cleanup: Cleanup? = null
            for (line in lines.drop(1)) {
                val f = line.split(' ')
                when (f[0]) {
                    "N" -> {
                        val rawType = f[2].toInt()
                        val type = NodeType.fromId(rawType)
                            ?: throw UnsupportedDocumentException(
                                legacyPendar = rawType == 35,
                                message = "Unknown node type: $rawType",
                            )
                        val args = f.drop(4).associate { it.substringBefore('=') to it.substringAfter('=').toFloat() }
                        require(args.size == type.params.size && f.size == 4 + args.size)
                        nodes += NodeSpec(f[1].toInt(), type, f[3].toBooleanStrict(),
                            FloatArray(type.params.size) { args.getValue(type.params[it].name) })
                    }
                    "E" -> edges += EdgeSpec(f[1].toInt(), f[2].toInt(), f[3].toInt())
                    "P" -> positions[f[1].toInt()] = Offset(f[2].toFloat(), f[3].toFloat())
                    "M" -> manual += f[1].toInt().also { require(it in measuredIds) }
                    "R" -> {
                        require(f.size == 5 || f.size == 6)
                        cleanup = Cleanup(f[1], f[2], f[3].toFloat(), f[4].toFloat(), if (f.size == 6) f[5].toBooleanStrict() else false)
                    }
                    else -> error("Format project tidak dikenal")
                }
            }
            val simple = if (head.size == 5) head[4].toBooleanStrict() else false
            return ProjectDocument(head[1], GraphSpec(nodes, edges), positions, cleanup,
                head[2].toBooleanStrict(), head[3].toBooleanStrict(), manual, simple)
        }
    }
}
