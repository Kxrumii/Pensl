package id.voca.audio.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Token tambahan di luar Material 3: tanda rekam, meter, angka, dan bentuk khas tiap gaya. */
@Immutable
data class VocaExtras(
    val style: ResolvedStyle,
    val dark: Boolean,
    /** Warna tanda rekam (titik, lingkaran, indikator). Untuk teks pakai [recordText]. */
    val record: Color,
    val onRecord: Color,
    val recordText: Color,
    val meterTrack: Color,
    val meterLevel: Color,
    val meterHot: Color,
    val numeric: TextStyle,
    val buttonShape: Shape,
    val panelShape: Shape,
    /** Studio: panel berisi warna permukaan. Paper: panel datar dengan garis tipis. */
    val panelFilled: Boolean,
)

private val LocalVocaExtras = staticCompositionLocalOf<VocaExtras> {
    error("VocaTheme belum dipasang")
}

object VocaTokens {
    val extras: VocaExtras
        @Composable
        @ReadOnlyComposable
        get() = LocalVocaExtras.current
}

private fun VocaPalette.toColorScheme(): ColorScheme {
    val base = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = record,
        onTertiary = onRecord,
        background = background,
        onBackground = onBackground,
        surface = background,
        onSurface = onBackground,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = onSurfaceMuted,
        surfaceTint = primary,
        outline = outline,
        outlineVariant = outlineVariant,
        error = error,
        onError = onError,
        errorContainer = surfaceHigh,
        onErrorContainer = error,
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHighest,
        inverseSurface = onBackground,
        inverseOnSurface = background,
        inversePrimary = primaryContainer,
        scrim = Color.Black,
    )
}

private fun vocaShapes(style: ResolvedStyle): Shapes = when (style) {
    ResolvedStyle.STUDIO -> Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )
    ResolvedStyle.PAPER -> Shapes(
        extraSmall = RoundedCornerShape(2.dp),
        small = RoundedCornerShape(4.dp),
        medium = RoundedCornerShape(6.dp),
        large = RoundedCornerShape(8.dp),
        extraLarge = RoundedCornerShape(12.dp),
    )
}

private fun vocaExtras(style: ResolvedStyle, palette: VocaPalette): VocaExtras = VocaExtras(
    style = style,
    dark = palette.dark,
    record = palette.record,
    onRecord = palette.onRecord,
    // Teks "sedang merekam" memakai warna rekam yang sudah lolos kontras pada latar polos.
    recordText = palette.record,
    meterTrack = palette.surfaceHighest,
    meterLevel = if (style == ResolvedStyle.STUDIO) palette.primary else palette.secondary,
    meterHot = palette.record,
    numeric = vocaNumericStyle(style),
    buttonShape = if (style == ResolvedStyle.STUDIO) RoundedCornerShape(16.dp) else RoundedCornerShape(6.dp),
    panelShape = if (style == ResolvedStyle.STUDIO) RoundedCornerShape(24.dp) else RoundedCornerShape(6.dp),
    panelFilled = style == ResolvedStyle.STUDIO,
)

/** Bentuk lingkaran untuk tombol rekam, tersedia di semua gaya. */
val RecordShape: Shape = CircleShape

@Composable
fun VocaTheme(
    appearance: Appearance = Appearance(),
    content: @Composable () -> Unit,
) {
    val dark = appearance.resolveDark(isSystemInDarkTheme())
    val style = appearance.resolveStyle(dark)
    val palette = VocaPalettes.of(style, dark)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(LocalVocaExtras provides vocaExtras(style, palette)) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = vocaTypography(style),
            shapes = vocaShapes(style),
            content = content,
        )
    }
}
