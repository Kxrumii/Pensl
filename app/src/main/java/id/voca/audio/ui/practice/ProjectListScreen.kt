package id.voca.audio.ui.practice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.canvas.PagePresets
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.local.ProjectUsage
import id.voca.audio.core.data.repository.CanvasRepository
import id.voca.audio.core.data.repository.PracticeSessionRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.ui.common.descriptionRes
import id.voca.audio.ui.common.nameRes
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.VocaButton
import id.voca.audio.ui.components.VocaPanel
import id.voca.audio.ui.components.VocaTopBar
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Daftar semua project latihan. Baris datar dengan pemisah: ketuk untuk mulai berlatih,
 * menu ⋮ untuk mengubah atau membuka halaman. Ada pencarian dan filter sudah atau belum dilatih.
 * Project baru dibuat dari preset atau kosong lewat lembar di bawah.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectListScreen(
    projectRepository: ProjectRepository,
    practiceSessionRepository: PracticeSessionRepository,
    canvasRepository: CanvasRepository,
    onBack: () -> Unit,
    onStartPractice: (Long) -> Unit,
    onEditProject: (Long) -> Unit,
    onOpenPages: (Long) -> Unit,
    onCreateBlank: () -> Unit,
    onProjectFromPreset: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // null berarti data belum sampai. Dengan daftar kosong sebagai nilai awal, kartu "belum ada project" dan label
    // "belum pernah dilatih" sempat tampil sekejap saat layar dibuka, lalu berganti isi sebenarnya (terlihat sebagai kedip).
    val projectsOrNull: List<ProjectEntity>? by remember(projectRepository) { projectRepository.observeAll() }
        .collectAsStateWithLifecycle(initialValue = null)
    val usageOrNull: List<ProjectUsage>? by remember(practiceSessionRepository) {
        practiceSessionRepository.observeProjectUsage()
    }.collectAsStateWithLifecycle(initialValue = null)
    val loaded = projectsOrNull != null && usageOrNull != null
    val projects = projectsOrNull.orEmpty()
    val usage = remember(usageOrNull) { usageOrNull.orEmpty().associateBy { it.projectId } }

    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(ProjectFilter.ALL) }
    var showNewSheet by rememberSaveable { mutableStateOf(false) }

    val visible = remember(projects, usage, filter, query) { filterProjects(projects, usage, filter, query) }

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(
            title = stringResource(R.string.projects_title),
            onBack = onBack,
            actions = {
                IconButton(onClick = {
                    searching = !searching
                    if (!searching) query = ""
                }) {
                    Icon(
                        painter = painterResource(if (searching) R.drawable.ic_close else R.drawable.ic_search),
                        contentDescription = stringResource(
                            if (searching) R.string.projects_search_close_desc else R.string.projects_search_open_desc,
                        ),
                    )
                }
                IconButton(onClick = { showNewSheet = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = stringResource(R.string.projects_new_cta),
                    )
                }
            },
        )

        if (searching) {
            val focus = remember { FocusRequester() }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
                singleLine = true,
                label = { Text(stringResource(R.string.projects_search_label)) },
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
            Spacer(Modifier.height(8.dp))
        }

        if (loaded && projects.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProjectFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = {
                            Text(
                                stringResource(
                                    when (option) {
                                        ProjectFilter.ALL -> R.string.projects_filter_all
                                        ProjectFilter.TRAINED -> R.string.projects_filter_trained
                                        ProjectFilter.UNTRAINED -> R.string.projects_filter_untrained
                                    },
                                ),
                            )
                        },
                    )
                }
            }
        }

        if (!loaded) {
            // Data belum sampai: tidak menampilkan apa pun, supaya tidak ada empty state palsu.
        } else if (visible.isEmpty()) {
            VocaPanel(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                contentPadding = PaddingValues(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(if (projects.isEmpty()) R.string.projects_empty else R.string.projects_no_results),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (projects.isEmpty()) {
                        VocaButton(onClick = { showNewSheet = true }) { Text(stringResource(R.string.projects_new_cta)) }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                items(visible, key = { "project_${it.id}" }, contentType = { "project" }) { project ->
                    ProjectRow(
                        project = project,
                        usage = usage[project.id],
                        onStart = { onStartPractice(project.id) },
                        onEdit = { onEditProject(project.id) },
                        onPages = { onOpenPages(project.id) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }

    if (showNewSheet) {
        NewProjectSheet(
            canvasRepository = canvasRepository,
            projectRepository = projectRepository,
            onDismiss = { showNewSheet = false },
            onBlank = {
                showNewSheet = false
                onCreateBlank()
            },
            onCreated = { id ->
                showNewSheet = false
                onProjectFromPreset(id)
            },
        )
    }
}

@Composable
private fun ProjectRow(
    project: ProjectEntity,
    usage: ProjectUsage?,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onPages: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(role = Role.Button, onClick = onStart)
            .padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = project.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sessions = usage?.sessionCount ?: 0
            NumericText(
                text = stringResource(R.string.project_target_fmt, formatDurationSec(project.targetDurationSec)) + " · " +
                    if (sessions > 0) {
                        pluralStringResource(R.plurals.projects_sessions_fmt, sessions, sessions)
                    } else {
                        stringResource(R.string.projects_never_practiced)
                    },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (project.description.isNotBlank()) {
                Text(
                    text = project.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    painter = painterResource(R.drawable.ic_more_vert),
                    contentDescription = stringResource(R.string.projects_more_desc),
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.practice_edit_project)) },
                    onClick = {
                        menuOpen = false
                        onEdit()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.pages_open_cta)) },
                    onClick = {
                        menuOpen = false
                        onPages()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewProjectSheet(
    canvasRepository: CanvasRepository,
    projectRepository: ProjectRepository,
    onDismiss: () -> Unit,
    onBlank: () -> Unit,
    onCreated: (Long) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val presetTitles = PagePresets.all.associate { it.code to stringResource(it.nameRes()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text(
                text = stringResource(R.string.projects_new_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            PagePresets.all.forEach { preset ->
                SheetRow(
                    title = presetTitles.getValue(preset.code),
                    summary = stringResource(preset.descriptionRes()),
                    onClick = {
                        scope.launch {
                            val id = canvasRepository.createProjectFromPreset(
                                projectRepository,
                                presetTitles.getValue(preset.code),
                                preset.code,
                            )
                            if (id != null) onCreated(id)
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            SheetRow(
                title = stringResource(R.string.projects_new_blank),
                summary = stringResource(R.string.projects_new_blank_desc),
                onClick = onBlank,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SheetRow(title: String, summary: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(text = summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatDurationSec(totalSec: Int): String =
    String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
