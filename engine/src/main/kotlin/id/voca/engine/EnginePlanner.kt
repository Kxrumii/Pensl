package id.voca.engine

/** Permintaan render Noise Reduction yang diekstrak dari graf. Indeks model mengikuti urutan `DenoiserModel` di :app. */
data class NoiseReductionRequest(val modelIndex: Int, val attenuationLimitDb: Float, val wetMix: Float)

/**
 * @property graph graf yang bisa dikirim ke mesin (tanpa node Kotlin-only); sumbernya harus berupa hasil render
 *   Noise Reduction bila [noiseReduction] terisi, atau sumber asli bila `null`
 * @property noiseReduction `null` bila graf tanpa Noise Reduction atau node itu dibypass
 */
data class EnginePlan(val graph: GraphSpec, val noiseReduction: NoiseReductionRequest?)

/**
 * Menerjemahkan model graf Kotlin ke graf mesin. Noise Reduction tidak ada di mesin: node itu dibuang dan SOURCE
 * disambung langsung ke tujuannya (nomor slot dipertahankan). Pemanggil lalu merender Noise Reduction ke cache PCM
 * dan memakainya sebagai sumber mesin.
 */
object EnginePlanner {
    private const val LAST_MODEL_INDEX = 4

    /** @throws IllegalArgumentException bila [GraphValidator] menemukan galat (pesan memuat daftar galatnya) */
    fun plan(spec: GraphSpec): EnginePlan {
        val errors = GraphValidator.validate(spec)
        require(errors.isEmpty()) { "Graf tidak valid: $errors" }
        val nr = spec.nodes.firstOrNull { it.type == NodeType.NOISE_REDUCTION } ?: return EnginePlan(spec, null)
        val source = spec.nodes.first { it.type == NodeType.SOURCE }

        val edges = ArrayList<EdgeSpec>(spec.edges.size)
        for (e in spec.edges) {
            when {
                e.to == nr.id -> Unit  // SOURCE -> NR hilang bersama node-nya
                e.from == nr.id -> edges += EdgeSpec(source.id, e.to, e.slot)
                else -> edges += e
            }
        }
        val graph = GraphSpec(spec.nodes.filter { it.id != nr.id }, edges)
        val request = if (nr.bypass) {
            null
        } else {
            val defs = NodeType.NOISE_REDUCTION.params
            NoiseReductionRequest(
                modelIndex = Math.round(sane(nr.params[0], defs[0])).coerceIn(0, LAST_MODEL_INDEX),
                attenuationLimitDb = sane(nr.params[1], defs[1]),
                wetMix = sane(nr.params[2], defs[2]),
            )
        }
        return EnginePlan(graph, request)
    }

    /** Nilai di luar rentang dijepit; NaN dan tak hingga diganti nilai bawaan. */
    private fun sane(v: Float, def: ParamDef): Float = if (v.isFinite()) v.coerceIn(def.min, def.max) else def.default
}
