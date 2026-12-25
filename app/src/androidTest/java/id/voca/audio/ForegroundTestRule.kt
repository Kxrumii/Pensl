package id.voca.audio

import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/** Sebagian HP membekukan proses instrumentation tanpa activity, termasuk saat codec masih bekerja. */
class ForegroundTestRule : ExternalResource() {
    private var scenario: ActivityScenario<MainActivity>? = null

    override fun before() {
        val args = InstrumentationRegistry.getArguments()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        if (args.getString("foreground") == "true" && context.packageName.endsWith(".v2test")) {
            scenario = ActivityScenario.launch(MainActivity::class.java)
        }
    }

    fun stopActivity(): AutoCloseable {
        val activity = checkNotNull(scenario) { "Gunakan foreground=true pada paket .v2test" }
        activity.moveToState(Lifecycle.State.CREATED)
        // Kembali sebelum stream berhenti agar pembersihan fixture tidak dibekukan OS.
        return AutoCloseable { activity.moveToState(Lifecycle.State.RESUMED) }
    }

    override fun after() {
        scenario?.close()
    }
}
