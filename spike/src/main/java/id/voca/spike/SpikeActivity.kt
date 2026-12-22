package id.voca.spike

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Layar uji sekali pakai. Bisa dijalankan dari adb supaya pengukuran bisa diulang:
 * am start -n app.project.kel2.spike/id.voca.spike.SpikeActivity --ez auto true --ei repeat 2 --ei burst 2 --ez hint true
 */
class SpikeActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private var repeat = 1
    private var burst = 1
    private var hint = false
    private var fast = false
    private var stretch = false
    private var running = false
    private var ticks = 0

    private val poll = object : Runnable {
        override fun run() {
            if (running) {
                val s = NativeSpike.stats()
                val text = "avg=%.1f%% max=%.1f%% xrun=%d miss=%d us=%.0f lat=%.1fms hint=%d fast=%d st=%d burst=%d buf=%d sr=%d node=%d perf=%d share=%d api=%d".format(
                    s[0] * 100, s[1] * 100, s[2].toInt(), s[7].toInt(), s[12], s[3], if (hint) 1 else 0, if (fast) 1 else 0, if (stretch) 1 else 0, s[4].toInt(), s[5].toInt(),
                    s[6].toInt(), s[10].toInt(), s[8].toInt(), s[9].toInt(), s[11].toInt(),
                )
                status.text = "x$repeat set, buffer ${burst}x burst\n" + text.replace(" ", "\n")
                if (ticks++ % 10 == 0) Log.i("SPIKE", "set=$repeat burstx=$burst $text")
            }
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        repeat = intent.getIntExtra("repeat", 1)
        burst = intent.getIntExtra("burst", 1)
        hint = intent.getBooleanExtra("hint", false)
        fast = intent.getBooleanExtra("fast", false)
        stretch = intent.getBooleanExtra("stretch", false)
        if (intent.getBooleanExtra("render", false)) {
            Thread {
                val dir = getExternalFilesDir(null)!!
                val jobs = listOf(
                    Triple("dry", 0, 0),
                    Triple("granular_fb38", 1, 2),
                    Triple("granular_fb15", 1, 2 or (15 shl 8)),
                    Triple("granular_fb08", 1, 2 or (8 shl 8)),
                    Triple("signalsmith_fb38", 1, 6),
                    Triple("signalsmith_fb15", 1, 6 or (15 shl 8)),
                )
                for ((name, rep, fl) in jobs) {
                    val t0 = System.nanoTime()
                    val ok = NativeSpike.render("${dir.path}/spike_$name.wav", rep, fl, 14f)
                    Log.i("SPIKE", "render $name ok=$ok ${(System.nanoTime() - t0) / 1_000_000} ms")
                }
                Log.i("SPIKE", "render selesai: ${dir.path}")
            }.start()
        }

        status = TextView(this).apply { textSize = 14f; setPadding(24, 24, 24, 24) }
        val toggle = Button(this).apply { text = "Mulai" }
        val repeatBtn = Button(this).apply { text = "Set graf: x$repeat" }
        val burstBtn = Button(this).apply { text = "Buffer: ${burst}x burst" }

        toggle.setOnClickListener {
            if (running) stopEngine() else startEngine()
            toggle.text = if (running) "Berhenti" else "Mulai"
        }
        repeatBtn.setOnClickListener {
            repeat = repeat % 4 + 1
            repeatBtn.text = "Set graf: x$repeat"
            if (running) startEngine()
        }
        burstBtn.setOnClickListener {
            burst = if (burst >= 4) 1 else burst * 2
            burstBtn.text = "Buffer: ${burst}x burst"
            if (running) startEngine()
        }

        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.TOP
                addView(toggle, ViewGroup.LayoutParams(-1, -2))
                addView(repeatBtn, ViewGroup.LayoutParams(-1, -2))
                addView(burstBtn, ViewGroup.LayoutParams(-1, -2))
                addView(status, ViewGroup.LayoutParams(-1, -2))
            },
        )
        if (intent.getBooleanExtra("auto", false)) {
            startEngine()
            toggle.text = "Berhenti"
        }
        handler.post(poll)
    }

    private fun startEngine() {
        running = NativeSpike.start(repeat, burst, (if (hint) 1 else 0) or (if (fast) 2 else 0) or (if (stretch) 4 else 0))
        ticks = 0
        if (!running) status.text = "Gagal membuka stream audio"
    }

    private fun stopEngine() {
        NativeSpike.stop()
        running = false
    }

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        if (running) stopEngine()
        super.onDestroy()
    }
}
