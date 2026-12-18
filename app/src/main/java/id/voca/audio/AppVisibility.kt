package id.voca.audio

import android.app.Activity
import android.app.Application
import android.os.Bundle

/**
 * Menandai apakah ada layar VOCA yang sedang terlihat. Dipakai untuk menahan notifikasi hasil
 * saat pengguna sudah melihat hasilnya langsung di aplikasi.
 */
object AppVisibility {
    @Volatile
    private var startedCount = 0

    val isVisible: Boolean get() = startedCount > 0

    fun register(application: Application) {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedCount++
            }

            override fun onActivityStopped(activity: Activity) {
                startedCount = (startedCount - 1).coerceAtLeast(0)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
