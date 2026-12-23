package id.voca.audio

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import id.voca.audio.ui.navigation.VocaNavGraph
import id.voca.audio.ui.share.ShareViewModel
import id.voca.audio.ui.share.receiveShare
import id.voca.audio.ui.theme.Appearance
import id.voca.audio.ui.theme.VocaTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val share: ShareViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as VocaApplication).container

        // Pilihan tampilan dibaca dulu dan splash ditahan, jadi layar pertama langsung
        // memakai tema yang benar tanpa berkedip dari tema bawaan.
        var initial by mutableStateOf<Appearance?>(null)
        splash.setKeepOnScreenCondition { initial == null }
        lifecycleScope.launch { initial = container.appearanceRepository.current() }

        // Sesudah dibuat ulang, intent yang sama sudah pernah diproses.
        if (savedInstanceState == null) receiveShare(intent, share)

        setContent {
            val start = initial
            if (start != null) {
                val appearance by container.appearanceRepository.appearance.collectAsState(initial = start)
                VocaTheme(appearance = appearance) {
                    VocaNavGraph(container = container, share = share)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveShare(intent, share)
    }
}
