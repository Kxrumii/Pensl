package id.voca.audio.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = VocaPrimaryLight,
    onPrimary = VocaOnPrimaryLight,
    primaryContainer = VocaPrimaryContainerLight,
    onPrimaryContainer = VocaOnPrimaryContainerLight,
    secondary = VocaSecondaryLight,
    onSecondary = VocaOnSecondaryLight,
    secondaryContainer = VocaSecondaryContainerLight,
    onSecondaryContainer = VocaOnSecondaryContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = VocaPrimaryDark,
    onPrimary = VocaOnPrimaryDark,
    primaryContainer = VocaPrimaryContainerDark,
    onPrimaryContainer = VocaOnPrimaryContainerDark,
    secondary = VocaSecondaryDark,
    onSecondary = VocaOnSecondaryDark,
    secondaryContainer = VocaSecondaryContainerDark,
    onSecondaryContainer = VocaOnSecondaryContainerDark
)

@Composable
fun VocaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VocaTypography,
        content = content
    )
}
