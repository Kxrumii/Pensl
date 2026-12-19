package id.voca.audio.ui.common

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import id.voca.audio.R
import id.voca.audio.ui.components.VocaButton

/** Keadaan izin mikrofon dari sudut pandang layar: boleh langsung merekam, bisa diminta, atau diblokir. */
enum class MicAccess { GRANTED, ASKABLE, BLOCKED }

/**
 * Izin dianggap diblokir bila sudah pernah diminta, ditolak, dan sistem tidak lagi menampilkan dialog
 * (penolakan permanen). Pada keadaan itu satu-satunya jalan adalah pengaturan aplikasi.
 */
internal fun micAccessOf(granted: Boolean, askedBefore: Boolean, canShowRationale: Boolean): MicAccess = when {
    granted -> MicAccess.GRANTED
    askedBefore && !canShowRationale -> MicAccess.BLOCKED
    else -> MicAccess.ASKABLE
}

/** Izin notifikasi cukup ditawarkan sekali per proses aplikasi supaya tidak muncul tiap mulai merekam. */
private var notificationOfferedThisProcess = false

@Stable
class MicPermission internal constructor(
    val access: MicAccess,
    val notificationsEnabled: Boolean,
    private val launchRequest: () -> Unit,
    private val openAppSettings: () -> Unit,
    private val offerNotifications: () -> Unit,
) {
    val granted: Boolean get() = access == MicAccess.GRANTED

    /** Meminta izin, atau membuka pengaturan bila sistem sudah tidak mau menampilkan dialog. */
    fun request() = if (access == MicAccess.BLOCKED) openAppSettings() else launchRequest()

    fun openSettings() = openAppSettings()

    /** Dipanggil sebelum mulai merekam: menawarkan izin notifikasi satu kali bila belum diberikan. */
    fun ensureNotifications() = offerNotifications()
}

@Composable
fun rememberMicPermission(): MicPermission {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(micGranted(context)) }
    var notificationsEnabled by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    var askedBefore by rememberSaveable { mutableStateOf(false) }
    var canShowRationale by remember { mutableStateOf(false) }

    // Pengguna bisa mengubah izin dari pengaturan sistem, jadi dibaca ulang tiap kembali ke aplikasi.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = micGranted(context)
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    fun offerNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || notificationOfferedThisProcess) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        notificationOfferedThisProcess = true
        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        askedBefore = true
        canShowRationale = context.findActivity()
            ?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO) } ?: false
        if (ok) offerNotifications()
    }

    val access = micAccessOf(granted, askedBefore, canShowRationale)
    return remember(access, notificationsEnabled, micLauncher, notificationLauncher) {
        MicPermission(
            access = access,
            notificationsEnabled = notificationsEnabled,
            launchRequest = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            openAppSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
            offerNotifications = ::offerNotifications,
        )
    }
}

/** Isi panel izin: penjelasan dan satu aksi utama sesuai keadaan izin. Pembungkus (panel atau bar) dipasang pemanggil. */
@Composable
fun MicPermissionContent(mic: MicPermission, modifier: Modifier = Modifier) {
    val blocked = mic.access == MicAccess.BLOCKED
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(if (blocked) R.string.studio_permission_blocked_title else R.string.studio_permission_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(if (blocked) R.string.studio_permission_blocked_body else R.string.studio_permission_rationale),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        VocaButton(onClick = mic::request) {
            Text(text = stringResource(if (blocked) R.string.studio_permission_settings else R.string.studio_permission_grant))
        }
    }
}

private fun micGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
