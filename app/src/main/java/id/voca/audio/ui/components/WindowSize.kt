package id.voca.audio.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize

/** Ukuran jendela aplikasi dalam dp menggunakan `LocalWindowInfo` (bebas peringatan `ConfigurationScreenWidthHeight`). */
@Composable
internal fun rememberContainerDpSize(): DpSize {
    val container = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) {
        DpSize(container.width.toDp(), container.height.toDp())
    }
}
