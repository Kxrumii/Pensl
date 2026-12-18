package id.voca.audio

import android.app.Application
import id.voca.audio.di.AppContainer

class VocaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        AppVisibility.register(this)
        container = AppContainer(this).also { it.initializeAsync() }
    }
}
