package com.example.pcaudio

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var ipInput: EditText
    private lateinit var button: Button
    private lateinit var statusView: TextView
    private val handler = Handler(Looper.getMainLooper())

    private val poll = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        val dp = resources.displayMetrics.density
        val pad = (24 * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, pad * 2, pad, pad)
        }

        val title = TextView(this).apply {
            text = "PC Audio Streamer"
            textSize = 24f
            gravity = Gravity.CENTER
        }

        val hint = TextView(this).apply {
            text = "পিসিতে সার্ভার চালিয়ে যে আইপি দেখাচ্ছে সেটা নিচে দিন"
            gravity = Gravity.CENTER
            setPadding(0, pad / 2, 0, pad / 2)
        }

        ipInput = EditText(this).apply {
            this.hint = "যেমন 192.168.10.225"
            inputType = InputType.TYPE_CLASS_TEXT
            setText(prefs.getString("ip", ""))
        }

        button = Button(this).apply {
            text = "শুরু করুন"
            setOnClickListener {
                if (AudioService.isRunning) {
                    AudioService.status = "বন্ধ"
                    stopService(Intent(this@MainActivity, AudioService::class.java))
                } else {
                    val ip = ipInput.text.toString().trim()
                    if (!Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(ip)) {
                        Toast.makeText(
                            this@MainActivity,
                            "আইপি ঠিক নয়, যেমন 192.168.10.225",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        prefs.edit().putString("ip", ip).apply()
                        val i = Intent(this@MainActivity, AudioService::class.java)
                            .putExtra(AudioService.EXTRA_IP, ip)
                        startForegroundService(i)
                    }
                }
            }
        }

        statusView = TextView(this).apply {
            text = "বন্ধ"
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, pad, 0, 0)
        }

        root.addView(title)
        root.addView(hint)
        root.addView(ipInput)
        root.addView(button)
        root.addView(statusView)
        setContentView(root)
    }

    private fun refresh() {
        button.text = if (AudioService.isRunning) "বন্ধ করুন" else "শুরু করুন"
        statusView.text = AudioService.status
    }

    override fun onResume() {
        super.onResume()
        handler.post(poll)
    }

    override fun onPause() {
        handler.removeCallbacks(poll)
        super.onPause()
    }
}
