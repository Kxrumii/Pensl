package id.voca.audio.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.audio.RecordingSessionController
import id.voca.audio.core.data.ProjectRepository
import id.voca.audio.core.data.LegacyCleanupInventory
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.ui.components.PenslStickman
import id.voca.audio.ui.components.StickmanPose
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.models.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

/**
 * Penyimpanan: pemakaian ruang oleh rekaman dan model, serta pemulihan file audio yang
 * terputus (mis. aplikasi tertutup saat merekam). Rekaman yang sedang dipakai tidak disentuh.
 */
@Composable
fun StorageSettingsScreen(
    audioFileManager: AudioFileManager,
    projectRepository: ProjectRepository,
    recordingController: RecordingSessionController,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var reviewed by remember { mutableStateOf<LegacyCleanupInventory?>(null) }
    var cleaningLegacy by remember { mutableStateOf(false) }
    // null berarti ukuran belum selesai dihitung. Nilai awal 0 sempat tampil sebagai "0 B" lalu berganti angka sebenarnya.
    val usage by produceState<Triple<Long, Long, Long>?>(initialValue = null, key1 = refresh) {
        value = withContext(Dispatchers.IO) {
            Triple(
                audioFileManager.computeRecordingsStorageBytes(),
                audioFileManager.computeModelsStorageBytes(),
                audioFileManager.computeProcessingCacheBytes(),
            )
        }
    }
    val noneText = stringResource(R.string.models_cleanup_orphans_none)
    val cleanedFmt = stringResource(R.string.models_cleanup_orphans_result_fmt)
    val recoveredFmt = stringResource(R.string.models_cleanup_orphans_recovered_fmt)
    val cacheClearedFmt = stringResource(R.string.settings_storage_cache_cleared_fmt)
    val legacyCleaned = stringResource(R.string.storage_legacy_cleaned)
    val legacyRetry = stringResource(R.string.storage_legacy_retry)
    val legacy by produceState<LegacyCleanupInventory?>(initialValue = null, key1 = refresh) {
        value = withContext(Dispatchers.IO) {
            try {
                projectRepository.legacyCleanupInventory()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.settings_storage), onBack = onBack)
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    usage?.let { (recordingsBytes, modelsBytes, cacheBytes) ->
                        Text(
                            text = stringResource(R.string.settings_storage_recordings_fmt, formatBytes(recordingsBytes)),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.settings_storage_models_fmt, formatBytes(modelsBytes)),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.settings_storage_cache_fmt, formatBytes(cacheBytes)),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_storage_cache_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    VocaOutlinedButton(
                        enabled = (usage?.third ?: 0L) > 0L,
                        onClick = {
                            scope.launch {
                                val freed = withContext(Dispatchers.IO) { audioFileManager.deleteProcessingCache() }
                                refresh++
                                message = String.format(Locale.getDefault(), cacheClearedFmt, formatBytes(freed))
                            }
                        },
                    ) {
                        Text(text = stringResource(R.string.settings_storage_cache_clear))
                    }
                    legacy?.takeUnless { it.isEmpty }?.let { inventory ->
                        VocaOutlinedButton(enabled = !cleaningLegacy, onClick = { reviewed = inventory }) {
                            Text(stringResource(R.string.storage_legacy_review))
                        }
                    }
                    Text(
                        text = stringResource(R.string.settings_storage_recover_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    message?.let {
                        Text(text = it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    VocaOutlinedButton(
                        onClick = {
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    projectRepository.recoverOrphans(recordingController::inUseFileNames)
                                }
                                refresh++
                                message = buildList {
                                    if (result.recoveredCount > 0) {
                                        add(String.format(Locale.getDefault(), recoveredFmt, result.recoveredCount))
                                    }
                                    if (result.deletedCount > 0) {
                                        add(String.format(Locale.getDefault(), cleanedFmt, result.deletedCount))
                                    }
                                }.joinToString(" ").ifEmpty { noneText }
                            }
                        },
                    ) {
                        Text(text = stringResource(R.string.models_cleanup_orphans_cta))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                PenslStickman(
                    pose = StickmanPose.STORAGE,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(end = 12.dp, bottom = 8.dp)
                        .size(144.dp),
                )
            }
        }
    }
    reviewed?.let { inventory ->
        AlertDialog(
            onDismissRequest = { reviewed = null },
            title = { Text(stringResource(R.string.storage_legacy_title)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.storage_legacy_explanation))
                    if (inventory.audioFiles.isNotEmpty()) {
                        Text(stringResource(R.string.storage_legacy_audio), style = MaterialTheme.typography.titleSmall)
                        Text(inventory.audioFiles.joinToString("\n"))
                    }
                    if (inventory.referenceFiles.isNotEmpty()) {
                        Text(stringResource(R.string.storage_legacy_references), style = MaterialTheme.typography.titleSmall)
                        Text(inventory.referenceFiles.joinToString("\n"))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    reviewed = null
                    cleaningLegacy = true
                    scope.launch {
                        try {
                            val completed = withContext(Dispatchers.IO) { projectRepository.cleanLegacyFiles(inventory) }
                            message = if (completed) legacyCleaned else legacyRetry
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            message = legacyRetry
                        } finally {
                            refresh++
                            cleaningLegacy = false
                        }
                    }
                }) { Text(stringResource(R.string.storage_legacy_clean)) }
            },
            dismissButton = {
                TextButton(onClick = { reviewed = null }) { Text(stringResource(R.string.library_cancel)) }
            },
        )
    }
}
