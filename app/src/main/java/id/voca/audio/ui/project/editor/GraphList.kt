package id.voca.audio.ui.project.editor

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.project.ProjectDocument
import id.voca.engine.EdgeSpec
import id.voca.engine.GraphSpec
import id.voca.engine.NodeSpec
import id.voca.engine.NodeType
import kotlin.math.roundToInt

@Composable
fun GraphList(
    graph: GraphSpec,
    selected: Int?,
    label: (NodeType) -> String,
    onSelect: (Int) -> Unit,
    onConnect: (Int, Int, Int) -> Unit,
    onDisconnect: (EdgeSpec) -> Unit,
    onInsert: (EdgeSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ordered = remember(graph) { orderedGraphNodes(graph) }
    val byId = remember(graph.nodes) { graph.nodes.associateBy { it.id } }
    val incoming = remember(graph.edges) { graph.edges.groupBy { it.to } }
    val outgoing = remember(graph.edges) { graph.edges.groupBy { it.from } }
    val names = graphNodeNames(graph, label)
    var source by rememberSaveable { mutableStateOf<Int?>(null) }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(ordered, key = { it.id }) { node ->
            val isSelected = selected == node.id
            val name = names.getValue(node.id)
            val shape = MaterialTheme.shapes.medium
            Card(
                modifier = Modifier.fillMaxWidth().then(
                    if (isSelected) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, shape) else Modifier,
                ),
                shape = shape,
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { onSelect(node.id) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { this.selected = isSelected },
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                EffectTypeIcon(
                                    type = node.type,
                                    tint = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(name, style = MaterialTheme.typography.titleMedium)
                                if (node.type == NodeType.NOISE_REDUCTION) {
                                    Icon(
                                        painterResource(R.drawable.ic_pin),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                        if (node.type != NodeType.OUTPUT) {
                            val connectDesc = stringResource(R.string.graph_connect_from, name)
                            TextButton(
                                onClick = { source = node.id },
                                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = connectDesc },
                            ) {
                                Text(stringResource(R.string.graph_connect_short), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (node.bypass) {
                        Text(
                            stringResource(R.string.graph_bypassed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
                        )
                    }
                    if (node.id !in incoming && node.id !in outgoing) {
                        Text(
                            stringResource(R.string.graph_disconnected),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
                        )
                    }
                    for (edge in incoming[node.id].orEmpty().sortedBy { it.slot }) {
                        val from = names[edge.from] ?: continue
                        val route = graphRouteLabel(edge, from, name, byId.getValue(edge.to))
                        if (ProjectDocument.isLockedNrEdge(edge)) {
                            Text(
                                route,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 6.dp),
                            )
                        } else {
                            GraphListRoute(route, { onInsert(edge) }, { onDisconnect(edge) })
                        }
                    }
                }
            }
        }
    }
    source?.takeIf { it in byId }?.let { from ->
        val targets = remember(graph, from) {
            ordered.flatMap { target ->
                (0 until target.type.maxInputs).mapNotNull { slot ->
                    EdgeSpec(from, target.id, slot).takeIf {
                        graphConnectionProblem(graph, from, target.id, slot) == null
                    }
                }
            }
        }
        AlertDialog(
            onDismissRequest = { source = null },
            title = { Text(stringResource(R.string.graph_select_input, names.getValue(from))) },
            text = {
                if (targets.isEmpty()) {
                    Text(stringResource(R.string.graph_no_inputs_available))
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(targets) { edge ->
                            val target = byId.getValue(edge.to)
                            TextButton(
                                onClick = {
                                    source = null
                                    onConnect(edge.from, edge.to, edge.slot)
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Text(graphInputLabel(target, names.getValue(edge.to), edge.slot))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { source = null }) { Text(stringResource(R.string.graph_cancel_connection)) }
            },
        )
    }
}

@Composable
private fun GraphListRoute(route: String, onInsert: () -> Unit, onDisconnect: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth()) {
        Box {
            TextButton(onClick = { expanded = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(route, style = MaterialTheme.typography.bodyMedium)
            }
            GraphRouteMenu(expanded, { expanded = false }, onInsert, onDisconnect)
        }
    }
}

@Composable
internal fun GraphRouteMenu(expanded: Boolean, onDismiss: () -> Unit, onInsert: () -> Unit, onDisconnect: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.graph_insert)) },
            onClick = { onDismiss(); onInsert() },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.graph_disconnect)) },
            onClick = { onDismiss(); onDisconnect() },
        )
    }
}

@Composable
internal fun graphNodeNames(graph: GraphSpec, label: (NodeType) -> String): Map<Int, String> {
    val counts = graph.nodes.groupingBy { it.type }.eachCount()
    val occurrences = mutableMapOf<NodeType, Int>()
    return graph.nodes.associate { node ->
        val name = label(node.type)
        val occurrence = occurrences.getOrDefault(node.type, 0) + 1
        occurrences[node.type] = occurrence
        node.id to if (counts.getValue(node.type) == 1) name else stringResource(R.string.graph_id_label, name, occurrence)
    }
}

@Composable
internal fun graphInputLabel(node: NodeSpec, name: String, slot: Int): String =
    if (node.type == NodeType.MIX) stringResource(R.string.graph_mix_input, name, slot + 1)
    else stringResource(R.string.graph_input_port, name)

@Composable
private fun graphRouteLabel(edge: EdgeSpec, from: String, to: String, target: NodeSpec): String =
    if (target.type == NodeType.MIX) {
        val gain = target.params.getOrNull(edge.slot)?.takeIf { it.isFinite() } ?: 0f
        stringResource(R.string.graph_route_mix, from, to, edge.slot + 1, (gain * 100).roundToInt())
    } else {
        stringResource(R.string.graph_route, from, to)
    }
