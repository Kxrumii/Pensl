package id.voca.engine

enum class GraphError {
    DUPLICATE_ID,
    UNKNOWN_NODE,
    NEED_ONE_SOURCE,
    NEED_ONE_OUTPUT,
    CYCLE,
    TOO_MANY_INPUTS,
    SLOT_IN_USE,
    BAD_SLOT,
    BAD_PARAM_COUNT,

    /** Node Noise Reduction mengambil masukan dari selain SOURCE, atau tidak punya masukan. */
    NR_NOT_ON_SOURCE,

    /** Lebih dari satu node Noise Reduction. */
    NR_DUPLICATE,

    /** SOURCE juga masuk ke node selain Noise Reduction (cabang kering dari sumber mentah belum didukung). */
    SOURCE_SHARED_WITH_NR,

    /** Lebih dari [GraphValidator.MAX_HEAVY_NODES] node PITCH_HQ, SHIMMER, dan PENDAR (beban CPU). */
    TOO_MANY_HEAVY_NODES,
}

/**
 * Aturan sama dengan `validateGraph` di mesin C++: id unik, jumlah parameter sesuai, tepat satu SOURCE dan satu
 * OUTPUT, ujung kabel ada, OUTPUT tidak punya keluaran, jumlah dan slot masukan sah, dan tanpa siklus. Ditambah
 * aturan Noise Reduction (Kotlin-only): paling banyak satu, hanya dari SOURCE, dan satu-satunya konsumen SOURCE.
 * Berbeda dari C++ yang berhenti di galat pertama, di sini semua jenis galat yang ditemukan dikembalikan
 * (tanpa duplikat, urutan temuan) supaya UI bisa menjelaskan semuanya sekaligus.
 */
object GraphValidator {
    /** Batas node berat per graf; ketiga jenis di bawah ini node terberat. */
    const val MAX_HEAVY_NODES = 2
    private val heavyTypes = setOf(NodeType.PITCH_HQ, NodeType.SHIMMER, NodeType.PENDAR)

    fun validate(spec: GraphSpec): List<GraphError> {
        val errors = LinkedHashSet<GraphError>()
        val byId = HashMap<Int, NodeSpec>()
        for (n in spec.nodes) {
            if (byId.put(n.id, n) != null) errors += GraphError.DUPLICATE_ID
        }
        for (n in spec.nodes) {
            if (n.params.size != n.type.params.size) errors += GraphError.BAD_PARAM_COUNT
        }
        if (spec.nodes.count { it.type in heavyTypes } > MAX_HEAVY_NODES) errors += GraphError.TOO_MANY_HEAVY_NODES
        if (spec.nodes.count { it.type == NodeType.SOURCE } != 1) errors += GraphError.NEED_ONE_SOURCE
        if (spec.nodes.count { it.type == NodeType.OUTPUT } != 1) errors += GraphError.NEED_ONE_OUTPUT

        // Kabel dengan ujung yang tidak ada dilewati pada pemeriksaan berikutnya.
        val knownEdges = ArrayList<EdgeSpec>()
        for (e in spec.edges) {
            val from = byId[e.from]
            val to = byId[e.to]
            if (from == null || to == null) {
                errors += GraphError.UNKNOWN_NODE
                continue
            }
            if (from.type == NodeType.OUTPUT) {
                errors += GraphError.BAD_SLOT
                continue
            }
            knownEdges += e
        }

        val slotsByNode = HashMap<Int, MutableList<Int>>()
        for (e in knownEdges) slotsByNode.getOrPut(e.to) { ArrayList() } += e.slot
        for ((id, slots) in slotsByNode) {
            val maxIn = byId.getValue(id).type.maxInputs
            if (slots.size > maxIn) errors += GraphError.TOO_MANY_INPUTS
            val used = BooleanArray(maxIn)
            for (s in slots) {
                if (s < 0 || s >= maxIn) {
                    errors += GraphError.BAD_SLOT
                } else if (used[s]) {
                    errors += GraphError.SLOT_IN_USE
                } else {
                    used[s] = true
                }
            }
        }

        // Siklus: algoritma Kahn pada node unik. Bila tidak semua bisa diurutkan, ada siklus.
        val indegree = HashMap<Int, Int>()
        for (id in byId.keys) indegree[id] = 0
        for (e in knownEdges) indegree[e.to] = indegree.getValue(e.to) + 1
        val ready = ArrayDeque<Int>()
        for ((id, d) in indegree) if (d == 0) ready.addLast(id)
        var visited = 0
        while (ready.isNotEmpty()) {
            val id = ready.removeLast()
            visited++
            for (e in knownEdges) {
                if (e.from == id) {
                    val d = indegree.getValue(e.to) - 1
                    indegree[e.to] = d
                    if (d == 0) ready.addLast(e.to)
                }
            }
        }
        if (visited != byId.size) errors += GraphError.CYCLE

        // Noise Reduction dirender di luar mesin dari sumber mentah, jadi hanya masuk akal tepat di belakang SOURCE.
        val nrNodes = spec.nodes.filter { it.type == NodeType.NOISE_REDUCTION }
        if (nrNodes.size > 1) errors += GraphError.NR_DUPLICATE
        for (nr in nrNodes) {
            val inputs = knownEdges.filter { it.to == nr.id }
            if (inputs.isEmpty() || inputs.any { byId.getValue(it.from).type != NodeType.SOURCE }) {
                errors += GraphError.NR_NOT_ON_SOURCE
            }
        }
        if (nrNodes.isNotEmpty()) {
            val nrIds = nrNodes.map { it.id }.toSet()
            if (knownEdges.any { byId.getValue(it.from).type == NodeType.SOURCE && it.to !in nrIds }) {
                errors += GraphError.SOURCE_SHARED_WITH_NR
            }
        }
        return errors.toList()
    }
}
