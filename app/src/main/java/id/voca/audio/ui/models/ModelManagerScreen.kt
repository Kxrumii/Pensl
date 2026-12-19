package id.voca.audio.ui.models

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import id.voca.audio.core.text.asString
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.model.AiModelCatalog
import id.voca.audio.core.audio.model.AiModelManager
import id.voca.audio.core.audio.model.ManagedModelState
import id.voca.audio.core.audio.model.ModelDeviceWarning
import id.voca.audio.core.audio.model.NetworkState
import id.voca.audio.core.data.local.ModelDownloadStatus
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaPanel
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelManagerScreen(
    modelManager: AiModelManager,
    modifier: Modifier = Modifier,
) {
    val models by modelManager.observeModels().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()

    var pendingDownload by remember { mutableStateOf<PendingDownload?>(null) }
    var showOffline by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ManagedModelState?>(null) }
    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(text = stringResource(R.string.models_delete_title_fmt, target.spec.model.displayName)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.models_delete_body_fmt,
                        formatBytes(target.actualSizeBytes.takeIf { it > 0L } ?: target.spec.expectedSizeBytes),
                    ),
                )
            },
            confirmButton = {
                VocaButton(
                    onClick = {
                        val model = target.spec.model
                        pendingDelete = null
                        scope.launch { modelManager.deleteModel(model) }
                    },
                ) { Text(text = stringResource(R.string.models_action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(text = stringResource(R.string.models_dialog_cancel))
                }
            },
        )
    }
    if (showOffline) NoConnectionDialog(onDismiss = { showOffline = false })
    pendingDownload?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingDownload = null },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_warning),
                    contentDescription = null,
                )
            },
            title = {
                Text(
                    text = stringResource(
                        if (pending.warning != null) R.string.model_warn_title else R.string.models_metered_title,
                    ),
                )
            },
            text = {
                val context = LocalContext.current
                val parts = buildList {
                    pending.warning?.let { warning ->
                        add(warning.reasons.joinToString(separator = "\n") { it.asString(context) })
                        add(warning.deviceSummary.asString(context))
                    }
                    if (pending.metered) {
                        add(
                            stringResource(
                                R.string.models_metered_body_fmt,
                                formatBytes(AiModelCatalog.specFor(pending.model).expectedSizeBytes),
                            ),
                        )
                    }
                }
                Text(text = parts.joinToString(separator = "\n\n"))
            },
            confirmButton = {
                VocaButton(
                    onClick = {
                        pendingDownload = null
                        modelManager.startDownload(pending.model)
                    },
                ) {
                    Text(text = stringResource(R.string.models_dialog_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDownload = null }) {
                    Text(text = stringResource(R.string.models_dialog_cancel))
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.models_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(models, key = { it.spec.model.name }, contentType = { "model" }) { item ->
            ModelItemCard(
                item = item,
                onDownloadClick = {
                    val network = modelManager.networkState()
                    val warning = modelManager.evaluateWarning(item.spec.model)
                    val metered = network == NetworkState.METERED
                    when {
                        network == NetworkState.OFFLINE -> showOffline = true
                        warning != null || metered -> pendingDownload = PendingDownload(item.spec.model, warning, metered)
                        else -> modelManager.startDownload(item.spec.model)
                    }
                },
                onCancelClick = {
                    modelManager.cancelDownload(item.spec.model)
                },
                onDeleteClick = { pendingDelete = item },
            )
        }
    }
}

/** Pesan saat tidak ada koneksi internet, supaya tidak muncul peringatan data seluler yang menyesatkan. */
@Composable
internal fun NoConnectionDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.models_offline_title)) },
        text = { Text(text = stringResource(R.string.models_offline_body)) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.models_offline_ok)) }
        },
    )
}

private data class PendingDownload(
    val model: DenoiserModel,
    val warning: ModelDeviceWarning?,
    val metered: Boolean,
)

@Composable
internal fun ModelLicensesDialog(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val licenses = remember { AiModelCatalog.specs.map { it.license }.distinct() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.models_license_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.models_license_intro),
                    style = MaterialTheme.typography.bodySmall,
                )
                licenses.forEach { license ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(text = license.projectName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = license.licenseName,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = license.sourceUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            onClick = { runCatching { uriHandler.openUri(license.licenseUrl) } },
                        ) {
                            Text(text = stringResource(R.string.models_license_open))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.models_license_close))
            }
        },
    )
}

@Composable
private fun ModelItemCard(
    item: ManagedModelState,
    onDownloadClick: () -> Unit,
    onCancelClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val spec = item.spec

    VocaPanel(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.model.displayName,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                if (item.status == ModelDownloadStatus.READY) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_circle),
                        contentDescription = stringResource(R.string.models_status_ready),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Text(
                text = stringResource(spec.model.subtitleRes),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = stringResource(
                    R.string.models_license_line_fmt,
                    spec.license.projectName,
                    spec.license.licenseName,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            when (item.status) {
                ModelDownloadStatus.DOWNLOADING -> {
                    val progress = item.downloadProgress ?: 0f
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(R.string.models_status_downloading, (progress * 100f).toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                ModelDownloadStatus.FAILED -> {
                    Text(
                        text = item.lastError?.toUiText()?.asString() ?: stringResource(R.string.models_status_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                ModelDownloadStatus.READY -> {
                    Text(
                        text = stringResource(R.string.models_status_ready),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                ModelDownloadStatus.NOT_DOWNLOADED -> {
                    Text(
                        text = stringResource(R.string.models_status_not_downloaded),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                when (item.status) {
                    ModelDownloadStatus.READY -> {
                        VocaOutlinedButton(onClick = onDeleteClick) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.models_action_delete),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                    ModelDownloadStatus.NOT_DOWNLOADED,
                    ModelDownloadStatus.FAILED,
                    -> {
                        VocaButton(onClick = onDownloadClick) {
                            Icon(
                                painter = painterResource(R.drawable.ic_download),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(
                                    if (item.status == ModelDownloadStatus.FAILED) {
                                        R.string.models_action_retry
                                    } else {
                                        R.string.models_action_download
                                    },
                                ),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                    ModelDownloadStatus.DOWNLOADING -> {
                        VocaOutlinedButton(onClick = onCancelClick) {
                            Text(text = stringResource(R.string.models_action_cancel_download))
                        }
                    }
                }
            }
        }
    }
}

/** Ukuran dalam satuan SI (1 MB = 1.000.000 B), sama dengan pengelola penyimpanan Android dan ukuran berkas di GitHub. */
internal fun formatBytes(bytes: Long): String {
    if (bytes < 1_000L) return "$bytes B"
    val kb = bytes / 1_000.0
    if (kb < 1_000.0) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1_000.0
    if (mb < 1_000.0) return String.format(Locale.getDefault(), "%.1f MB", mb)
    return String.format(Locale.getDefault(), "%.1f GB", mb / 1_000.0)
}
