package id.voca.audio.ui.project.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.ui.components.rememberContainerDpSize
import id.voca.engine.EdgeSpec
import id.voca.engine.GraphSpec
import id.voca.engine.GraphValidator
import id.voca.engine.NodeType

internal enum class EffectCategory(val labelRes: Int) {
    ALL(R.string.fx_cat_all),
    BASIC(R.string.fx_cat_basic),
    TONE(R.string.fx_cat_tone),
    DYNAMICS(R.string.fx_cat_dynamics),
    SPACE(R.string.fx_cat_space),
    MODULATION(R.string.fx_cat_modulation),
    CHARACTER(R.string.fx_cat_character),
}

internal data class EffectCatalogItem(
    val type: NodeType,
    val category: EffectCategory,
    val descRes: Int,
    val keywords: String,
)

internal val EffectCatalog: List<EffectCatalogItem> = listOf(
    EffectCatalogItem(NodeType.NOISE_REDUCTION, EffectCategory.BASIC, R.string.fx_desc_nr, "noise nr denoise bersih derau hiss"),
    EffectCatalogItem(NodeType.GAIN, EffectCategory.BASIC, R.string.fx_desc_gain, "volume level loud gain keras"),
    EffectCatalogItem(NodeType.PAN, EffectCategory.BASIC, R.string.fx_desc_pan, "left right stereo balance kiri kanan"),
    EffectCatalogItem(NodeType.MIX, EffectCategory.BASIC, R.string.fx_desc_mix, "blend parallel branch gabung campur"),
    EffectCatalogItem(NodeType.WIDTH, EffectCategory.BASIC, R.string.fx_desc_width, "stereo wide lebar mono bass"),
    EffectCatalogItem(NodeType.HPF, EffectCategory.TONE, R.string.fx_desc_hpf, "high pass rumble cut bawah low"),
    EffectCatalogItem(NodeType.EQ3, EffectCategory.TONE, R.string.fx_desc_eq3, "equalizer bass mid treble tone warna"),
    EffectCatalogItem(NodeType.EQ5, EffectCategory.TONE, R.string.fx_desc_eq5, "equalizer 5 band tone warna parametric"),
    EffectCatalogItem(NodeType.FILTER, EffectCategory.TONE, R.string.fx_desc_filter, "lowpass highpass bandpass lfo sweep"),
    EffectCatalogItem(NodeType.EXPANDER, EffectCategory.DYNAMICS, R.string.fx_desc_expander, "gate silence quiet jeda pelan"),
    EffectCatalogItem(NodeType.DEESSER, EffectCategory.DYNAMICS, R.string.fx_desc_deesser, "sibilance harsh desis vocal"),
    EffectCatalogItem(NodeType.COMPRESSOR, EffectCategory.DYNAMICS, R.string.fx_desc_compressor, "punch dynamics even rata kompressor"),
    EffectCatalogItem(NodeType.LIMITER, EffectCategory.DYNAMICS, R.string.fx_desc_limiter, "clip peak ceiling loud tahan puncak"),
    EffectCatalogItem(NodeType.DELAY, EffectCategory.SPACE, R.string.fx_desc_delay, "echo gema repeat ping pong pantulan"),
    EffectCatalogItem(NodeType.REVERB, EffectCategory.SPACE, R.string.fx_desc_reverb, "room hall space gema ruang ekor tail"),
    EffectCatalogItem(NodeType.SHIMMER, EffectCategory.SPACE, R.string.fx_desc_shimmer, "pendar kilau octave oktaf ambient reverb"),
    EffectCatalogItem(NodeType.CHORUS, EffectCategory.MODULATION, R.string.fx_desc_chorus, "thick lush layer tebal choir"),
    EffectCatalogItem(NodeType.DOUBLER, EffectCategory.MODULATION, R.string.fx_desc_doubler, "double vocal ganda stereo detune"),
    EffectCatalogItem(NodeType.FLANGER, EffectCategory.MODULATION, R.string.fx_desc_flanger, "jet sweep comb modulasi"),
    EffectCatalogItem(NodeType.PHASER, EffectCategory.MODULATION, R.string.fx_desc_phaser, "phase swirl fasa modulasi"),
    EffectCatalogItem(NodeType.TREMOLO, EffectCategory.MODULATION, R.string.fx_desc_tremolo, "volume pulse wobble denyut"),
    EffectCatalogItem(NodeType.VIBRATO, EffectCategory.MODULATION, R.string.fx_desc_vibrato, "pitch wobble vibrasi goyang nada"),
    EffectCatalogItem(NodeType.SATURATION, EffectCategory.CHARACTER, R.string.fx_desc_saturation, "distortion overdrive fuzz tape warm distorsi hangat"),
    EffectCatalogItem(NodeType.BITCRUSHER, EffectCategory.CHARACTER, R.string.fx_desc_bitcrusher, "lofi retro bit crush kasar"),
    EffectCatalogItem(NodeType.PITCH, EffectCategory.CHARACTER, R.string.fx_desc_pitch, "octave shift harmony nada oktaf granular"),
    EffectCatalogItem(NodeType.PITCH_HQ, EffectCategory.CHARACTER, R.string.fx_desc_pitch_hq, "octave shift harmony nada oktaf signalsmith hq"),
)

internal fun filterEffectCatalog(
    query: String,
    category: EffectCategory,
    labelOf: (NodeType) -> String,
    descOf: (Int) -> String,
): List<EffectCatalogItem> {
    val needle = query.trim().lowercase()
    return EffectCatalog.filter { item ->
        (category == EffectCategory.ALL || item.category == category) && (
            needle.isEmpty() ||
                labelOf(item.type).lowercase().contains(needle) ||
                descOf(item.descRes).lowercase().contains(needle) ||
                item.keywords.contains(needle)
            )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddNodeSheet(
    graph: GraphSpec,
    hasNr: Boolean,
    edge: EdgeSpec?,
    labelOf: (NodeType) -> String,
    onAddEffect: (NodeType, parallel: Boolean, loose: Boolean) -> Unit,
    onAddNr: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(EffectCategory.ALL) }
    var parallel by rememberSaveable { mutableStateOf(false) }
    var loose by rememberSaveable { mutableStateOf(false) }
    val heavyCount = remember(graph.nodes) { graph.nodes.count { it.type in heavyEffects } }

    val descs = EffectCatalog.associate { it.descRes to stringResource(it.descRes) }
    val filtered = remember(query, category, descs, hasNr) {
        filterEffectCatalog(query, category, labelOf) { descs.getValue(it) }
    }
    val containerSize = rememberContainerDpSize()
    val compactLandscape = containerSize.width >= 560.dp && containerSize.height < 500.dp

    val searchBox: @Composable () -> Unit = {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            placeholder = { Text(stringResource(R.string.editor_add_search)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.library_search_clear))
                    }
                }
            },
        )
    }

    val effectList: @Composable (Modifier) -> Unit = { listModifier ->
        LazyColumn(
            modifier = listModifier,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (filtered.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.editor_add_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            } else {
                items(filtered, key = { it.type.id }) { item ->
                    val isNr = item.type == NodeType.NOISE_REDUCTION
                    val isHeavy = item.type in heavyEffects
                    val enabled = when {
                        isNr -> !hasNr
                        isHeavy -> heavyCount < GraphValidator.MAX_HEAVY_NODES
                        else -> true
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (enabled) 1f else 0.45f)
                            .clickable(enabled = enabled) {
                                if (isNr) onAddNr() else onAddEffect(item.type, parallel, loose)
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        EffectTypeIcon(
                            type = item.type,
                            tint = if (isNr) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(labelOf(item.type), style = MaterialTheme.typography.titleSmall)
                                if (isNr) {
                                    Icon(
                                        painterResource(R.drawable.ic_pin),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                if (isHeavy) {
                                    Surface(
                                        shape = MaterialTheme.shapes.extraSmall,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                    ) {
                                        Text(
                                            stringResource(R.string.editor_add_heavy_quota_fmt, heavyCount, GraphValidator.MAX_HEAVY_NODES),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                if (isNr && hasNr) {
                                    Text(
                                        stringResource(R.string.editor_add_nr_installed),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                descs.getValue(item.descRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (enabled) {
                            Icon(
                                painterResource(R.drawable.ic_add),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
            item { Spacer(Modifier.size(12.dp)) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = if (compactLandscape) null else { { BottomSheetDefaults.DragHandle() } },
    ) {
        if (compactLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .heightIn(max = (containerSize.height - 24.dp).coerceAtLeast(160.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.44f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(stringResource(R.string.editor_add), style = MaterialTheme.typography.titleMedium)
                    searchBox()
                    if (edge != null) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            FilterChip(
                                selected = !parallel && !loose,
                                onClick = { parallel = false; loose = false },
                                label = { Text(stringResource(R.string.editor_add_insert)) },
                            )
                            FilterChip(
                                selected = parallel,
                                onClick = { parallel = true; loose = false },
                                label = { Text(stringResource(R.string.editor_branch)) },
                            )
                            FilterChip(
                                selected = loose,
                                onClick = { loose = true; parallel = false },
                                label = { Text(stringResource(R.string.editor_loose)) },
                            )
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        EffectCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(stringResource(cat.labelRes)) },
                            )
                        }
                    }
                }
                VerticalDivider()
                effectList(Modifier.weight(0.56f).fillMaxHeight())
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.editor_add), style = MaterialTheme.typography.titleLarge)
                searchBox()
                // Pilihan cara pasang selalu menempel di atas daftar supaya tidak tenggelam saat di-scroll.
                if (edge != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = !parallel && !loose,
                            onClick = { parallel = false; loose = false },
                            label = { Text(stringResource(R.string.editor_add_insert)) },
                        )
                        FilterChip(
                            selected = parallel,
                            onClick = { parallel = true; loose = false },
                            label = { Text(stringResource(R.string.editor_branch)) },
                        )
                        FilterChip(
                            selected = loose,
                            onClick = { loose = true; parallel = false },
                            label = { Text(stringResource(R.string.editor_loose)) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EffectCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(stringResource(cat.labelRes)) },
                        )
                    }
                }
                HorizontalDivider()
                effectList(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 380.dp))
            }
        }
    }
}
