package id.voca.audio.ui.project

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.audio.playback.PlaybackState
import id.voca.audio.core.preset.EffectPresets
import id.voca.audio.core.project.ProjectDocument
import id.voca.audio.ui.common.durationText
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton

/**
 * Simple Mode: tampilan ringkas fokus pada waveform (bisa pinch-zoom), Loop, A/B,
 * toggle Noise Reduction, preset cepat, dan akses 1 ketuk menuju Canvas Node Editor.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SimpleProjectWorkspace(
    doc: ProjectDocument,
    state: ProjectState,
    playback: State<PlaybackState>,
    idle: Boolean,
    exportEnabled: Boolean,
    onSeek: (Float) -> Unit,
    onTogglePlay: () -> Unit,
    onToggleLoop: (Boolean) -> Unit,
    onCompareOriginal: () -> Unit,
    onCompareClean: () -> Unit,
    onCompareResult: () -> Unit,
    onToggleNr: (Boolean) -> Unit,
    onOpenModels: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onApplyPreview: () -> Unit,
    onCancelPreview: () -> Unit,
    onOpenCanvas: () -> Unit,
    onOpenExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pb = playback.value
    val tailStart = state.waveformData?.tailStartFraction ?: 1f
    val totalMs = maxOf(pb.durationMs, state.waveformData?.totalDurationMs ?: pb.durationMs)
    val active = idle && !state.unresolved && doc.complete

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WaveformSeekBar(
                    levels = state.waveform,
                    playback = playback,
                    onSeek = onSeek,
                    tailStartFraction = tailStart,
                    zoomable = true,
                    modifier = Modifier.height(128.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NumericText(durationText(pb.positionMs))
                    if (pb.inTail) {
                        Text(
                            text = stringResource(R.string.playback_tail_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    NumericText(durationText(totalMs))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledIconButton(
                    onClick = onTogglePlay,
                    enabled = state.ready,
                    modifier = Modifier.size(54.dp),
                ) {
                    Icon(
                        painterResource(if (pb.playing) R.drawable.ic_pause else R.drawable.ic_play),
                        contentDescription = stringResource(if (pb.playing) R.string.project_pause else R.string.project_play),
                    )
                }
                IconToggleButton(
                    checked = pb.looping,
                    onCheckedChange = onToggleLoop,
                    enabled = state.ready,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_loop),
                        contentDescription = stringResource(if (pb.looping) R.string.playback_loop_on else R.string.playback_loop_off),
                        tint = if (pb.looping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = pb.original && state.raw,
                        onClick = onCompareOriginal,
                        label = { Text(stringResource(R.string.editor_original)) },
                        enabled = idle,
                    )
                    if (state.nrEnabled) {
                        FilterChip(
                            selected = pb.original && !state.raw,
                            onClick = onCompareClean,
                            label = { Text(stringResource(R.string.editor_clean)) },
                            enabled = idle,
                        )
                    }
                    FilterChip(
                        selected = !pb.original,
                        onClick = onCompareResult,
                        label = { Text(stringResource(R.string.editor_result)) },
                        enabled = idle,
                    )
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.simple_nr_title), style = MaterialTheme.typography.titleMedium)
                        val nrDetail = doc.activeCleanup?.let {
                            stringResource(R.string.simple_nr_active_fmt, it.model)
                        } ?: stringResource(R.string.simple_nr_off)
                        Text(
                            text = nrDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onOpenModels) {
                        Text(stringResource(R.string.simple_nr_models))
                    }
                    Switch(
                        checked = state.nrEnabled,
                        onCheckedChange = onToggleNr,
                        enabled = idle && !state.preview && doc.complete && !state.unresolved,
                    )
                }
            }

            if (state.preview) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(R.string.editor_preview),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onCancelPreview, enabled = idle) {
                            Text(stringResource(R.string.editor_cancel))
                        }
                        Button(onClick = onApplyPreview, enabled = idle) {
                            Text(stringResource(R.string.editor_apply))
                        }
                    }
                }
            }

            if (doc.edited) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.simple_custom_chain_fmt, doc.effectCount()),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        VocaOutlinedButton(onClick = onOpenCanvas, enabled = active) {
                            Icon(painterResource(R.drawable.ic_canvas), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.simple_edit_in_canvas))
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.simple_preset_title), style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EffectPresets.all.sortedBy { when (it.id) { "pendar" -> 0; "natural" -> 1; else -> 2 } }.forEach { p ->
                        FilterChip(
                            selected = doc.preset == p.id && !doc.edited,
                            onClick = { onSelectPreset(p.id) },
                            label = { Text(stringResource(if (p.id == "asli") R.string.editor_none else p.nameRes)) },
                            enabled = idle && !state.unresolved && doc.complete,
                        )
                    }
                }
            }

            if (!doc.edited) {
                VocaOutlinedButton(onClick = onOpenCanvas, enabled = active, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_canvas), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.simple_open_canvas))
                }
            }

            VocaButton(onClick = onOpenExport, enabled = exportEnabled, modifier = Modifier.fillMaxWidth()) {
                Icon(painterResource(R.drawable.ic_export), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.export_action))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
