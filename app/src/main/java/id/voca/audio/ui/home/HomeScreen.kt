package id.voca.audio.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.voca.audio.R
import id.voca.audio.core.data.local.ProjectEntity
import id.voca.audio.core.data.repository.PracticeSessionRepository
import id.voca.audio.core.data.repository.ProjectRepository
import id.voca.audio.core.data.repository.RecordingSessionRepository
import id.voca.audio.ui.components.NumericText
import id.voca.audio.ui.components.LargeFontScale
import id.voca.audio.ui.components.NavRow
import id.voca.audio.ui.components.RecordHeroButton
import id.voca.audio.ui.components.VocaPanel
import java.util.Locale
import kotlinx.coroutines.flow.combine

/** Di bawah tinggi ini (mis. landscape) isi layar boleh digulir supaya tidak terpotong. */
private val CompactHeight = 560.dp

/**
 * Layar utama berupa hub tanpa navbar: tombol Rekam sebagai aksi utama, satu kartu untuk
 * melanjutkan latihan, lalu dua baris menuju Latihan dan Riwayat. Angka di baris dihitung
 * lewat query COUNT, bukan dari daftar penuh.
 */
@Composable
fun HomeScreen(
    projectRepository: ProjectRepository,
    practiceSessionRepository: PracticeSessionRepository,
    recordingRepository: RecordingSessionRepository,
    onRecord: () -> Unit,
    onContinuePractice: (Long) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lastProject by remember(projectRepository) { projectRepository.observeLast() }
        .collectAsStateWithLifecycle(initialValue = null)
    val projectCount by remember(projectRepository) { projectRepository.observeCount() }
        .collectAsStateWithLifecycle(initialValue = 0)
    val historyCount by remember(practiceSessionRepository, recordingRepository) {
        combine(practiceSessionRepository.observeCount(), recordingRepository.observeStandaloneCount()) { a, b -> a + b }
    }.collectAsStateWithLifecycle(initialValue = 0)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Teks besar membuat isi lebih tinggi dari layar, jadi tampilan ringkas yang bisa di-scroll dipakai.
        val compact = maxHeight < CompactHeight || LocalDensity.current.fontScale > LargeFontScale
        val scroll = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (compact) Modifier.verticalScroll(scroll) else Modifier)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            HomeHeader(onOpenSettings = onOpenSettings)

            // Ruang tombol Rekam: mengisi sisa tinggi dan menaruh tombol di tengahnya.
            val heroModifier = if (compact) Modifier.padding(vertical = 16.dp) else Modifier.weight(1f)
            Column(
                modifier = heroModifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                RecordHeroButton(
                    label = stringResource(R.string.home_record_cta),
                    onClick = onRecord,
                    size = if (compact) 120.dp else 168.dp,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.home_record_cta),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.home_record_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            ContinueCard(
                project = lastProject,
                onContinue = onContinuePractice,
                onCreate = onOpenProjects,
            )

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            NavRow(
                title = stringResource(R.string.home_practice_title),
                summary = stringResource(R.string.home_practice_summary),
                count = if (projectCount > 0) pluralStringResource(R.plurals.home_projects_count, projectCount, projectCount) else null,
                onClick = onOpenProjects,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            NavRow(
                title = stringResource(R.string.home_history_title),
                summary = stringResource(R.string.home_history_summary),
                count = if (historyCount > 0) pluralStringResource(R.plurals.home_recordings_count, historyCount, historyCount) else null,
                onClick = onOpenHistory,
            )
        }
    }
}

@Composable
private fun HomeHeader(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(R.string.home_title), style = MaterialTheme.typography.headlineMedium)
        IconButton(onClick = onOpenSettings) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = stringResource(R.string.settings_open_desc),
            )
        }
    }
}

/** Satu kartu: lanjutkan project terakhir, atau ajakan membuat project pertama. */
@Composable
private fun ContinueCard(
    project: ProjectEntity?,
    onContinue: (Long) -> Unit,
    onCreate: () -> Unit,
) {
    VocaPanel(
        modifier = Modifier.fillMaxWidth(),
        onClick = { if (project != null) onContinue(project.id) else onCreate() },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(if (project != null) R.string.home_continue else R.string.home_empty_title),
                    style = if (project != null) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium,
                    color = if (project != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
                )
                if (project != null) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    NumericText(
                        text = stringResource(R.string.project_target_fmt, formatDurationSec(project.targetDurationSec)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.home_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                painter = painterResource(if (project != null) R.drawable.ic_play else R.drawable.ic_add),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

private fun formatDurationSec(totalSec: Int): String =
    String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
