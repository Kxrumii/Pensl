package id.voca.audio.core.preset

import id.voca.audio.R
import id.voca.engine.AutoLevelResult
import id.voca.engine.CreativePresets
import id.voca.engine.EdgeSpec
import id.voca.engine.GraphSpec
import id.voca.engine.NodeSpec
import id.voca.engine.NodeType
import id.voca.engine.StudioPresetId
import id.voca.engine.StudioPresets

/** Preset bawaan. [studio] terisi untuk rantai studio, yang levelnya diukur dulu lewat `AutoLevel`. */
data class EffectPreset(val id: String, val nameRes: Int, val studio: StudioPresetId? = null)

/** Katalog preset. [EffectPreset.id] tersimpan di database, jadi tidak boleh diganti. */
object EffectPresets {
    private const val ASLI = "asli"
    private const val NATURAL = "natural"
    private const val PODCAST = "podcast"
    private const val VOICEOVER = "voiceover"
    private const val PENDAR = "pendar"
    private const val RUANG = "ruang"
    private const val LOFI = "lofi"

    val all: List<EffectPreset> = listOf(
        EffectPreset(ASLI, R.string.effect_preset_original),
        EffectPreset(NATURAL, R.string.effect_preset_natural, StudioPresetId.NATURAL_CLEAN),
        EffectPreset(PODCAST, R.string.effect_preset_podcast, StudioPresetId.PODCAST_WARM),
        EffectPreset(VOICEOVER, R.string.effect_preset_voiceover, StudioPresetId.VOICEOVER_CRISP),
        EffectPreset(PENDAR, R.string.effect_preset_glow),
        EffectPreset(RUANG, R.string.effect_preset_room),
        EffectPreset(LOFI, R.string.effect_preset_lofi),
    )

    fun byId(id: String): EffectPreset = all.firstOrNull { it.id == id } ?: all.first()

    /** [auto] hanya dipakai preset studio; tanpa itu, penguatannya 0 dB. */
    fun graph(preset: EffectPreset, auto: AutoLevelResult?): GraphSpec {
        preset.studio?.let { return StudioPresets.graph(it, auto) }
        return when (preset.id) {
            PENDAR -> CreativePresets.pendar()
            RUANG -> chain(node(NodeType.REVERB, 0.55f, 1.8f, 0.5f, 20f, 1f, 0.25f, 120f, 9000f, 0f, 0f), limiter())
            LOFI -> chain(
                node(NodeType.BITCRUSHER, 10f, 16000f, 1f),
                node(NodeType.FILTER, 0f, 4500f, 0.707f, 0.5f, 0f),
                node(NodeType.SATURATION, 8f, 6000f, -3f, 1f, 0f),
                limiter(),
            )
            else -> chain()
        }
    }

    /** Preset Studio v1 yang pernah dipakai pada satu rekaman, untuk migrasi. */
    fun fromLegacy(dspPreset: String?): String = when (dspPreset) {
        StudioPresetId.NATURAL_CLEAN.name -> NATURAL
        StudioPresetId.PODCAST_WARM.name -> PODCAST
        StudioPresetId.VOICEOVER_CRISP.name -> VOICEOVER
        else -> ASLI
    }

    private fun node(type: NodeType, vararg params: Float) = NodeSpec(0, type, false, params)

    private fun limiter() = node(NodeType.LIMITER, -1f, 50f)

    /** `SOURCE → effects → OUTPUT`, dengan id node sesuai urutan. */
    private fun chain(vararg effects: NodeSpec): GraphSpec {
        val nodes = (listOf(node(NodeType.SOURCE)) + effects + node(NodeType.OUTPUT))
            .mapIndexed { id, n -> n.copy(id = id) }
        return GraphSpec(nodes, nodes.zipWithNext { a, b -> EdgeSpec(a.id, b.id) })
    }
}
