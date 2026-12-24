package id.voca.audio.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import id.voca.audio.ui.theme.VocaMotion
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import id.voca.audio.R
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.voca.audio.ui.theme.SketchDivider
import id.voca.audio.ui.theme.VocaTokens
import id.voca.audio.ui.theme.sketchBorder

private val MinTouch = 48.dp

/** Tombol utama dengan bingkai goresan pensil/kapur ekspresif. */
@Composable
fun VocaButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val extras = VocaTokens.extras
    Button(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = MinTouch)
            .sketchBorder(
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = if (enabled) 0.72f else 0.25f),
                dark = extras.dark,
                strokeWidth = 1.4.dp,
                cornerRadius = 8.dp,
                seed = 7,
            ),
        enabled = enabled,
        shape = extras.buttonShape,
        contentPadding = contentPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        content = content,
    )
}

/** Tombol sekunder dengan garis tepi goresan pensil/kapur. */
@Composable
fun VocaOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val extras = VocaTokens.extras
    val borderColor = MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 1f else 0.38f)
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = MinTouch)
            .sketchBorder(
                color = borderColor,
                dark = extras.dark,
                strokeWidth = 1.35.dp,
                cornerRadius = 8.dp,
                seed = 13,
            ),
        enabled = enabled,
        shape = extras.buttonShape,
        border = BorderStroke(0.dp, Color.Transparent),
        contentPadding = contentPadding,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground),
        content = content,
    )
}

/**
 * Wadah isi dengan permukaan semi-transparan dan bingkai goresan pensil/kapur organik.
 * Bila [onClick] diisi, seluruh panel bisa diketuk (target sentuh minimal 48 dp).
 */
@Composable
fun VocaPanel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    seed: Int = 3,
    hatched: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val extras = VocaTokens.extras
    val scheme = MaterialTheme.colorScheme
    val shape = extras.panelShape
    val container = scheme.surfaceContainerLow.copy(alpha = if (extras.dark) 0.72f else 0.65f)
    val clickable = if (onClick != null) {
        Modifier.clip(shape).clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(container, shape)
            .sketchBorder(
                color = scheme.outline,
                dark = extras.dark,
                strokeWidth = 1.3.dp,
                cornerRadius = 8.dp,
                seed = seed,
                hatched = hatched,
                hatchColor = scheme.secondary,
            )
            .then(clickable)
            .padding(contentPadding),
        content = content,
    )
}

/** Label bagian dengan font tulisan tangan dan garis pembatas sketsa di bawahnya. */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            trailing?.invoke()
        }
        SketchDivider(color = scheme.outline, thickness = 1.3.dp, seed = text.hashCode())
    }
}

/** Angka waktu atau durasi dengan lebar digit tetap, supaya tidak bergeser saat berubah. */
@Composable
fun NumericText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style.merge(VocaTokens.extras.numeric),
        color = color,
        maxLines = 1,
    )
}

/**
 * Tombol rekam. Saat tidak merekam menampilkan titik merah dengan label, saat merekam
 * menjadi persegi berhenti. Selalu lebih tinggi dari 48 dp.
 */
@Composable
fun RecordButton(
    recording: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val extras = VocaTokens.extras
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 56.dp),
        shape = extras.buttonShape,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(if (recording) RoundedCornerShape(2.dp) else CircleShape)
                .background(extras.record)
                .border(1.5.dp, MaterialTheme.colorScheme.onPrimary, if (recording) RoundedCornerShape(2.dp) else CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Text(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Meter level suara berbentuk deretan batang. [level] antara 0 dan 1. Bagian di atas
 * [hotFrom] diberi warna panas sebagai peringatan clipping.
 */
@Composable
fun LevelMeter(
    level: Float,
    modifier: Modifier = Modifier,
    segments: Int = 24,
    hotFrom: Float = 0.9f,
) {
    val extras = VocaTokens.extras
    val clamped = level.coerceIn(0f, 1f)
    Canvas(modifier = modifier.fillMaxWidth().height(14.dp)) {
        val gap = 3.dp.toPx()
        val segW = (size.width - gap * (segments - 1)) / segments
        val lit = (clamped * segments).toInt()
        val radius = CornerRadius(segW / 3f)
        for (i in 0 until segments) {
            val color = when {
                i >= lit -> extras.meterTrack
                i.toFloat() / segments >= hotFrom -> extras.meterHot
                else -> extras.meterLevel
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (segW + gap), 0f),
                size = Size(segW, size.height),
                cornerRadius = radius,
            )
        }
    }
}

/** Bar atas untuk layar turunan, dengan tombol kembali dan aksi opsional di kanan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocaTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        windowInsets = WindowInsets(0),
        title = {
            Column {
                Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.studio_back_desc),
                    )
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
        ),
    )
}

/**
 * Umpan balik tekan: elemen mengecil sedikit selama ditekan. Nilai skala dibaca di fase
 * gambar, jadi menekan tidak memicu recomposition anak-anaknya.
 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = VocaMotion.PressedScale,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = VocaMotion.standard(VocaMotion.Fast),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * Baris navigasi penuh lebar tanpa kotak: judul, ringkasan, lalu angka dan panah di kanan.
 * Angka dan panah yang membuat baris ini terbaca bisa diketuk. Tinggi minimal 72 dp.
 */
/** Skala font sistem di atas ini dianggap teks besar: tata letak dipadatkan dan angka pindah ke bawah judul. */
const val LargeFontScale = 1.3f

@Composable
fun NavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    count: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressedTint = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = VocaMotion.standard(VocaMotion.Fast),
        label = "rowTint",
    )
    val tint = MaterialTheme.colorScheme.onBackground
    // Pada teks besar, angka di kanan menyempitkan judul sampai terpotong, jadi angka dipindah ke bawah judul.
    val stackCount = LocalDensity.current.fontScale > LargeFontScale
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .drawBehind { drawRect(tint.copy(alpha = 0.06f * pressedTint.value)) }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = if (stackCount) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (stackCount) 3 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (stackCount && !count.isNullOrBlank()) {
                NumericText(
                    text = count,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!stackCount && !count.isNullOrBlank()) {
            NumericText(
                text = count,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        Icon(
            painter = painterResource(id = R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp).size(24.dp),
        )
    }
}

/**
 * Tombol rekam besar untuk layar utama. Lingkaran berwarna rekam dengan cincin tipis di
 * sekelilingnya, tanpa animasi yang berjalan terus. Skala tekan dibaca di fase gambar.
 */
@Composable
fun RecordHeroButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 168.dp,
) {
    val extras = VocaTokens.extras
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .pressScale(interaction, pressedScale = 0.95f)
            .drawBehind {
                drawCircle(color = extras.record.copy(alpha = 0.14f))
                drawCircle(color = extras.record.copy(alpha = 0.35f), style = Stroke(width = 1.5.dp.toPx()))
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.72f)
                .clip(CircleShape)
                .background(extras.record),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_mic),
                contentDescription = null,
                tint = extras.onRecord,
                modifier = Modifier.size(size * 0.28f),
            )
        }
    }
}
