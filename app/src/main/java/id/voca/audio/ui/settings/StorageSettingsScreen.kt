package id.voca.audio.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.RecordingSessionController
import id.voca.audio.core.audio.StudioProcessingCoordinator
import id.voca.audio.core.audio.StudioProcessingState
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.core.data.storage.AudioFileManager
import id.voca.audio.ui.components.VocaOutlinedButton
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.models.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Penyimpanan: pemakaian ruang oleh rekaman dan model, serta pemulihan file audio yang
 * terputus (mis. aplikasi tertutup saat merekam). Rekaman yang sedang dipakai tidak disentuh.
 */
@Composable
fun StorageSettingsScreen(
    audioFileManager: AudioFileManager,
    processingCoordinator: StudioProcessingCoordinator,
    sessionRepository: RecordingSessionRepository,
    recordingController: RecordingSessionController,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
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
    val processingState by processingCoordinator.state.collectAsStateWithLifecycle()
    val processing = processingState is StudioProcessingState.Running
    val noneText = stringResource(R.string.models_cleanup_orphans_none)
    val cleanedFmt = stringResource(R.string.models_cleanup_orphans_result_fmt)
    val recoveredFmt = stringResource(R.string.models_cleanup_orphans_recovered_fmt)
    val cacheClearedFmt = stringResource(R.string.settings_storage_cache_cleared_fmt)

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.settings_storage), onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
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
                enabled = (usage?.third ?: 0L) > 0L && !processing,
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
                            sessionRepository.recoverOrphanRecordings(
                                excludedFileNames = recordingController.inUseFileNames(),
                            )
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
    }
}
