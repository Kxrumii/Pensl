package id.voca.engine

/** Graf dalam bentuk dua array yang dikirim lewat JNI ke `decodeGraph` di mesin C++. */
class EncodedGraph(val ints: IntArray, val floats: FloatArray)

object GraphCodec {
    private const val VERSION = 1

    /**
     * Tata letak ints: `[1 (versi), jumlahNode, jumlahKabel, per node: id, tipe, bypass(0/1), jumlahParam,
     * per kabel: from, to, slot]`. floats: seluruh parameter node berurutan.
     * Tidak memvalidasi bentuk graf (itu tugas [GraphValidator]); hanya menolak jumlah parameter yang salah,
     * karena decoder native tidak bisa memulihkannya.
     */
    fun encode(spec: GraphSpec): EncodedGraph {
        for (n in spec.nodes) {
            require(!n.type.kotlinOnly) {
                "Node ${n.id} (${n.type}) hanya ada di model Kotlin; jalankan EnginePlanner.plan sebelum mengirim ke mesin"
            }
            require(n.params.size == n.type.params.size) {
                "Node ${n.id} (${n.type}) butuh ${n.type.params.size} parameter, bukan ${n.params.size}"
            }
        }
        val ints = IntArray(3 + 4 * spec.nodes.size + 3 * spec.edges.size)
        val floats = FloatArray(spec.nodes.sumOf { it.params.size })
        ints[0] = VERSION
        ints[1] = spec.nodes.size
        ints[2] = spec.edges.size
        var p = 3
        var f = 0
        for (n in spec.nodes) {
            ints[p++] = n.id
            ints[p++] = n.type.id
            ints[p++] = if (n.bypass) 1 else 0
            ints[p++] = n.params.size
            for (v in n.params) floats[f++] = v
        }
        for (e in spec.edges) {
            ints[p++] = e.from
            ints[p++] = e.to
            ints[p++] = e.slot
        }
        return EncodedGraph(ints, floats)
    }
}
