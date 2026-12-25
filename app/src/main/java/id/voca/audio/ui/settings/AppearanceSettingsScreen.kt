package id.voca.audio.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.voca.audio.R
import id.voca.audio.core.settings.AppearanceRepository
import id.voca.audio.ui.components.PenslStickman
import id.voca.audio.ui.components.StickmanPose
import id.voca.audio.ui.components.VocaTopBar
import id.voca.audio.ui.theme.Appearance
import id.voca.audio.ui.theme.ThemeMode
import id.voca.audio.ui.theme.VocaPalettes
import id.voca.audio.ui.theme.VocaTokens
import id.voca.audio.ui.theme.sketchBorder
import kotlinx.coroutines.launch

/**
 * Pengaturan Tampilan: Sistem, Kertas & Pensil (terang), atau Papan Tulis & Kapur (gelap).
 * Perubahan langsung berlaku dan tersimpan.
 */
@Composable
fun AppearanceSettingsScreen(
    repository: AppearanceRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appearance by repository.appearance.collectAsState(initial = Appearance())
    val scope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxSize()) {
        VocaTopBar(title = stringResource(R.string.settings_appearance), onBack = onBack)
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
                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ThemeOption(
                        title = stringResource(R.string.settings_theme_system),
                        description = stringResource(R.string.settings_theme_system_desc),
                        selected = appearance.mode == ThemeMode.SYSTEM,
                        swatches = listOf(
                            VocaPalettes.PaperPencil.background,
                            VocaPalettes.Chalkboard.background,
                            VocaPalettes.PaperPencil.secondary,
                        ),
                        onSelect = { scope.launch { repository.setMode(ThemeMode.SYSTEM) } },
                    )
                    ThemeOption(
                        title = stringResource(R.string.settings_theme_paper_pencil),
                        description = stringResource(R.string.settings_theme_paper_pencil_desc),
                        selected = appearance.mode == ThemeMode.LIGHT,
                        swatches = listOf(
                            VocaPalettes.PaperPencil.background,
                            VocaPalettes.PaperPencil.primary,
                            VocaPalettes.PaperPencil.secondary,
                            VocaPalettes.PaperPencil.record,
                        ),
                        onSelect = { scope.launch { repository.setMode(ThemeMode.LIGHT) } },
                    )
                    ThemeOption(
                        title = stringResource(R.string.settings_theme_chalkboard),
                        description = stringResource(R.string.settings_theme_chalkboard_desc),
                        selected = appearance.mode == ThemeMode.DARK,
                        swatches = listOf(
                            VocaPalettes.Chalkboard.background,
                            VocaPalettes.Chalkboard.primary,
                            VocaPalettes.Chalkboard.secondary,
                            VocaPalettes.Chalkboard.record,
                        ),
                        onSelect = { scope.launch { repository.setMode(ThemeMode.DARK) } },
                    )
                    val reduceTitle = stringResource(R.string.settings_reduce_motion)
                    val reduceDesc = stringResource(R.string.settings_reduce_motion_desc)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
                                VocaTokens.extras.panelShape,
                            )
                            .sketchBorder(
                                color = MaterialTheme.colorScheme.outline,
                                dark = VocaTokens.extras.dark,
                                strokeWidth = 1.25.dp,
                                cornerRadius = 8.dp,
                                seed = 99,
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(reduceTitle, style = MaterialTheme.typography.titleMedium)
                            Text(
                                reduceDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = appearance.reduceMotion,
                            onCheckedChange = { enabled -> scope.launch { repository.setReduceMotion(enabled) } },
                            modifier = Modifier.semantics { contentDescription = reduceTitle },
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                PenslStickman(
                    pose = StickmanPose.LEANING,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(end = 4.dp, bottom = 12.dp)
                        .size(156.dp),
                )
            }
        }
    }
}

@Composable
private fun ThemeOption(
    title: String,
    description: String,
    selected: Boolean,
    swatches: List<Color>,
    onSelect: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = VocaTokens.extras.panelShape
    val borderColor = if (selected) scheme.secondary else scheme.outline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) scheme.primaryContainer.copy(alpha = 0.35f) else scheme.surfaceContainerLow.copy(alpha = 0.55f),
                shape,
            )
            .sketchBorder(
                color = borderColor,
                dark = VocaTokens.extras.dark,
                strokeWidth = if (selected) 1.8.dp else 1.25.dp,
                cornerRadius = 8.dp,
                seed = title.hashCode(),
                hatched = selected,
                hatchColor = scheme.secondary,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            swatches.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(color, CircleShape)
                        .border(1.dp, scheme.outline, CircleShape),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = description, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
    }
}

