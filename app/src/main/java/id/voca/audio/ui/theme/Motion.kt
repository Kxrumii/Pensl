package id.voca.audio.ui.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

val LocalMotionEnabled = compositionLocalOf { true }

/**
 * Token motion VOCA. Transisi menunjukkan hubungan antarlayar, bukan hiasan, jadi hanya ada
 * tiga durasi dan dua kurva. Semuanya dimatikan saat pengguna menonaktifkan animasi sistem.
 */
object VocaMotion {
    const val Fast = 150
    const val Medium = 280
    const val Slow = 400

    /** Kurva "emphasized decelerate" Material: masuk cepat, berhenti halus. */
    val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Kurva "emphasized accelerate" Material: keluar pelan lalu cepat. */
    val Accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Kurva standar untuk perubahan di tempat (ukuran, warna, alpha). */
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    fun <T> enter(durationMillis: Int = Medium): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMillis, easing = Decelerate)

    fun <T> exit(durationMillis: Int = Fast): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMillis, easing = Accelerate)

    fun <T> standard(durationMillis: Int = Medium): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMillis, easing = Standard)

    /** Skala tekan untuk tombol dan baris. Cukup kecil agar tidak terasa melompat. */
    const val PressedScale = 0.97f
}

/**
 * Menjawab apakah animasi sistem menyala. Nilai 0 pada "Animator duration scale" berarti
 * "Remove animations", dan layar tidak boleh bergantung pada gerak untuk menyampaikan arti.
 */
@Composable
fun rememberMotionEnabled(reduceMotionOverride: Boolean = false): State<Boolean> {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val systemState = remember { mutableStateOf(readMotionEnabled(context)) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemState.value = readMotionEnabled(context)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    val combined = remember(reduceMotionOverride) { mutableStateOf(systemState.value && !reduceMotionOverride) }
    combined.value = systemState.value && !reduceMotionOverride
    return combined
}

private fun readMotionEnabled(context: android.content.Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
