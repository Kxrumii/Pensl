package id.voca.audio.ui.models

import androidx.compose.ui.platform.LocalContext
import id.voca.audio.core.text.asString
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.BuildConfig
import id.voca.audio.R
import id.voca.audio.core.audio.DenoiserModel
import id.voca.audio.core.audio.RecordingSessionController
import id.voca.audio.core.audio.model.AiModelManager
import id.voca.audio.core.audio.model.ManagedModelState
import id.voca.audio.core.audio.model.ModelDeviceWarning
import id.voca.audio.core.data.local.ModelDownloadStatus
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.core.data.storage.AudioFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ModelManagerScreen(
    modelManager: AiModelManager,
    audioFileManager: AudioFileManager,
    sessionRepository: RecordingSessionRepository,
    recordingController: RecordingSessionController,
    modifier: Modifier = Modifier,
) {
    val models by modelManager.observeModels().collectAsStateWithLifecycle(initialValue = emptyList())
    val deviceSpec = remember(modelManager) { modelManager.readDeviceSpec() }
    val scope = rememberCoroutineScope()

    var pendingWarning by remember { mutableStateOf<Pair<DenoiserModel, ModelDeviceWarning>?>(null) }
    var storageRefreshTrigger by remember { mutableIntStateOf(0) }
    var cleanupMessage by remember { mutableStateOf<String?>(null) }

    val cleanNoneText = stringResource(R.string.models_cleanup_orphans_none)

    val readyKey = models.count { it.status == ModelDownloadStatus.READY }
    val storageStats by produceState(
        initialValue = 0L to 0L,
        key1 = readyKey,
        key2 = storageRefreshTrigger,
    ) {
        value = withContext(Dispatchers.IO) {
            audioFileManager.computeRecordingsStorageBytes() to audioFileManager.computeModelsStorageBytes()
        }
    }

    pendingWarning?.let { (model, warning) ->
        AlertDialog(
            onDismissRequest = { pendingWarning = null },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_warning),
                    contentDescription = null,
                )
            },
            title = { Text(text = stringResource(R.string.model_warn_title)) },
            text = {
                val context = LocalContext.current
                Text(
                    text = warning.reasons.joinToString(separator = "\n") { it.asString(context) } +
                        "\n\n" + warning.deviceSummary.asString(context),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingWarning = null
                        modelManager.startDownload(model)
                    },
                ) {
                    Text(text = stringResource(R.string.models_dialog_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingWarning = null }) {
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
                    text = stringResource(R.string.models_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = stringResource(R.string.models_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        R.string.models_device_spec_fmt,
                        deviceSpec.totalRamGb,
                        deviceSpec.cpuCores,
                        if (deviceSpec.is64Bit) "64-bit" else "32-bit",
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        items(models, key = { it.spec.model.name }) { item ->
            ModelItemCard(
                item = item,
                onDownloadClick = {
                    val warning = modelManager.evaluateWarning(item.spec.model)
                    if (warning != null) {
                        pendingWarning = item.spec.model to warning
                    } else {
                        modelManager.startDownload(item.spec.model)
                    }
                },
                onCancelClick = {
                    modelManager.cancelDownload(item.spec.model)
                },
                onDeleteClick = {
                    scope.launch {
                        modelManager.deleteModel(item.spec.model)
                        storageRefreshTrigger++
                    }
                },
            )
        }

        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.models_info_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(
                            R.string.models_info_storage_fmt,
                            formatBytes(storageStats.first),
                            formatBytes(storageStats.second),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.models_info_version_fmt, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    cleanupMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    val cleanedFmt = stringResource(R.string.models_cleanup_orphans_result_fmt)
                    val recoveredFmt = stringResource(R.string.models_cleanup_orphans_recovered_fmt)
                    val recoveredTitleFmt = stringResource(R.string.session_recovered_title_fmt)
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    sessionRepository.recoverOrphanRecordings(
                                        excludedFileNames = recordingController.inUseFileNames(),
                                    ) { endedAtMs ->
                                        val stamp = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
                                            .format(Date(endedAtMs))
                                        String.format(Locale.getDefault(), recoveredTitleFmt, stamp)
                                    }
                                }
                                storageRefreshTrigger++
                                cleanupMessage = buildList {
                                    if (result.recoveredCount > 0) {
                                        add(String.format(Locale.getDefault(), recoveredFmt, result.recoveredCount))
                                    }
                                    if (result.deletedCount > 0) {
                                        add(String.format(Locale.getDefault(), cleanedFmt, result.deletedCount))
                                    }
                                }.joinToString(" ").ifEmpty { cleanNoneText }
                            }
                        },
                    ) {
                        Text(text = stringResource(R.string.models_cleanup_orphans_cta))
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelItemCard(
    item: ManagedModelState,
    onDownloadClick: () -> Unit,
    onCancelClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val spec = item.spec

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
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
                    Text(
                        text = stringResource(R.string.models_spec_fmt, spec.sampleRateHz / 1000, stringResource(spec.estimatedRtfNoteRes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        OutlinedButton(onClick = onDeleteClick) {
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
                        Button(onClick = onDownloadClick) {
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
                        OutlinedButton(onClick = onCancelClick) {
                            Text(text = stringResource(R.string.models_action_cancel_download))
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}
