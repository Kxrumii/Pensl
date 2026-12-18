package id.voca.audio.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.audio.model.AiModelCatalog
import id.voca.audio.core.audio.model.AiModelManager
import id.voca.audio.core.data.local.ModelDownloadStatus
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.canvas.PagePresets
import id.voca.audio.core.data.repository.CanvasRepository
import id.voca.audio.core.data.repository.PracticeSessionRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.ui.common.descriptionRes
import id.voca.audio.ui.common.nameRes
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Pintu masuk aplikasi: project terakhir untuk dilanjutkan, project baru, Quick Record, Studio,
 * pengelolaan model Noise Reduction, dan daftar semua project.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    projectRepository: ProjectRepository,
    canvasRepository: CanvasRepository,
    sessionRepository: PracticeSessionRepository,
    modelManager: AiModelManager,
    onCreateProject: () -> Unit,
    onProjectFromPreset: (Long) -> Unit,
    onEditProject: (Long) -> Unit,
    onStartPractice: (Long) -> Unit,
    onOpenPages: (Long) -> Unit,
    onQuickRecord: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenModelManager: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val projects by projectRepository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val sessions by sessionRepository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val models by modelManager.observeModels().collectAsStateWithLifecycle(initialValue = emptyList())

    // Project terakhir: yang terakhir dilatih, atau yang terakhir diubah bila belum pernah berlatih.
    val lastProject = remember(projects, sessions) { pickLastProject(projects, sessions) }
    val scope = rememberCoroutineScope()
    val presetTitles = PagePresets.all.associate { it.code to stringResource(it.nameRes()) }
    val readyCount = models.count { it.status == ModelDownloadStatus.READY }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(text = stringResource(R.string.home_title), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = stringResource(R.string.home_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = stringResource(R.string.settings_open_desc),
                    )
                }
            }
        }

        lastProject?.let { project ->
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.home_continue),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(text = project.title, style = MaterialTheme.typography.titleLarge)
                        Button(onClick = { onStartPractice(project.id) }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_play),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(text = stringResource(R.string.practice_start_session), modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCreateProject) { Text(stringResource(R.string.practice_create_project)) }
                OutlinedButton(onClick = onQuickRecord) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mic),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(text = stringResource(R.string.home_quick_record), modifier = Modifier.padding(start = 6.dp))
                }
                OutlinedButton(onClick = onOpenStudio) { Text(stringResource(R.string.home_record_studio)) }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = stringResource(R.string.home_presets_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(R.string.home_presets_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PagePresets.all.forEach { preset ->
                    OutlinedCard(
                        onClick = {
                            scope.launch {
                                val id = canvasRepository.createProjectFromPreset(
                                    projectRepository,
                                    presetTitles.getValue(preset.code),
                                    preset.code,
                                )
                                if (id != null) onProjectFromPreset(id)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(text = presetTitles.getValue(preset.code), style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = stringResource(preset.descriptionRes()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(text = stringResource(R.string.home_noise_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = stringResource(R.string.home_noise_status_fmt, readyCount, AiModelCatalog.specs.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = onOpenModelManager) { Text(stringResource(R.string.home_noise_manage)) }
                }
            }
        }

        item {
            Text(text = stringResource(R.string.practice_projects_section), style = MaterialTheme.typography.titleMedium)
        }
        if (projects.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.practice_projects_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(projects, key = { "project_${it.id}" }) { project ->
                ProjectCard(
                    project = project,
                    onStartPractice = { onStartPractice(project.id) },
                    onEditProject = { onEditProject(project.id) },
                    onOpenPages = { onOpenPages(project.id) },
                )
            }
        }
    }
}

@Composable
private fun ProjectCard(
    project: ProjectEntity,
    onStartPractice: () -> Unit,
    onEditProject: () -> Unit,
    onOpenPages: () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = project.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = stringResource(R.string.project_target_fmt, formatDurationSec(project.targetDurationSec)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onEditProject) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = stringResource(R.string.practice_edit_project),
                    )
                }
            }
            if (project.description.isNotBlank()) {
                Text(
                    text = project.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onStartPractice) {
                    Icon(
                        painter = painterResource(R.drawable.ic_play),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(text = stringResource(R.string.practice_start_session), modifier = Modifier.padding(start = 6.dp))
                }
                OutlinedButton(onClick = onOpenPages) { Text(stringResource(R.string.pages_open_cta)) }
            }
        }
    }
}

private fun formatDurationSec(totalSec: Int): String =
    String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
