package id.voca.audio.ui.share

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.core.content.IntentCompat
import id.voca.audio.R
import id.voca.audio.core.audio.importer.SharedFiles

/** Berkas yang dibawa intent Bagikan, apa adanya. Kosong untuk intent lain atau yang isinya rusak. */
private fun Intent.sharedUris(): List<String> = runCatching {
    val streams: List<Uri?> = when (action) {
        Intent.ACTION_SEND -> listOf(IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(this, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> return emptyList()
    }
    streams.filterNotNull()
        .ifEmpty { clipData?.let { clip -> (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri } }.orEmpty() }
        .map { it.toString() }
}.getOrDefault(emptyList())

@Suppress("DEPRECATION")
private fun Context.ownAuthorities(): Set<String> =
    packageManager.getPackageInfo(packageName, PackageManager.GET_PROVIDERS).providers
        .orEmpty()
        .flatMap { it.authority.split(';') }
        .toSet()

/** Meneruskan berkas dari [intent] ke [share], dengan pesan singkat bila ada yang tidak diambil. */
internal fun Context.receiveShare(intent: Intent, share: ShareViewModel) {
    // Membuka lagi dari daftar aplikasi terbaru mengirim intent lama; jangan ditanyakan dua kali.
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
    val uris = intent.sharedUris().distinct()
    if (uris.isEmpty()) return
    val accepted = SharedFiles.accept(uris, ownAuthorities())
    share.offer(accepted)
    val message = when {
        accepted.isEmpty() -> getString(R.string.share_rejected)
        uris.size > SharedFiles.MAX_FILES -> getString(R.string.convert_limit_fmt, SharedFiles.MAX_FILES)
        else -> return
    }
    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
