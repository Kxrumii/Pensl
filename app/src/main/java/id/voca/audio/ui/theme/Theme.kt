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

/** Token tambahan di luar Material 3: tanda rekam, meter, angka, dan bentuk khas tema Pensl. */
@Immutable
data class VocaExtras(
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
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = background,
        onBackground = onBackground,
        surface = background,
        onSurface = onBackground,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = onSurfaceMuted,
        surfaceTint = secondary,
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

private fun vocaShapes(): Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

private fun vocaExtras(palette: VocaPalette): VocaExtras = VocaExtras(
    dark = palette.dark,
    record = palette.record,
    onRecord = palette.onRecord,
    // Teks "sedang merekam" memakai warna rekam yang sudah lolos kontras pada latar polos.
    recordText = palette.record,
    meterTrack = palette.surfaceHighest,
    meterLevel = palette.secondary,
    meterHot = palette.record,
    numeric = vocaNumericStyle(),
    buttonShape = RoundedCornerShape(8.dp),
    panelShape = RoundedCornerShape(8.dp),
    panelFilled = true,
)

/** Bentuk lingkaran untuk tombol rekam. */
val RecordShape: Shape = CircleShape

@Composable
fun VocaTheme(
    appearance: Appearance = Appearance(),
    content: @Composable () -> Unit,
) {
    val dark = appearance.resolveDark(isSystemInDarkTheme())
    val palette = VocaPalettes.of(dark)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(LocalVocaExtras provides vocaExtras(palette)) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = vocaTypography(),
            shapes = vocaShapes(),
            content = content,
        )
    }
}
