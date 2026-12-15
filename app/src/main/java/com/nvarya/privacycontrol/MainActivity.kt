package com.nvarya.privacycontrol

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private lateinit var status: TextView
    private lateinit var stats: TextView
    private lateinit var logView: TextView

    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    // systemWindowInsets* is deprecated since API 30; the replacement
    // (WindowInsets.getInsets) needs API 30+ and minSdk is 26.
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val title = TextView(this).apply {
            text = "PrivacyControl"
            textSize = 24f
        }
        status = TextView(this).apply { textSize = 16f }
        stats = TextView(this).apply { textSize = 14f }
        val start = Button(this).apply {
            text = "Start tracker blocking"
            setOnClickListener { requestVpn() }
        }
        val stop = Button(this).apply {
            text = "Stop"
            setOnClickListener {
                startService(
                    Intent(this@MainActivity, TrackerVpnService::class.java)
                        .setAction(TrackerVpnService.ACTION_STOP)
                )
            }
        }
        val clear = Button(this).apply {
            text = "Clear log"
            setOnClickListener {
                QueryLog.clear()
                render()
            }
        }
        logView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 12f
        }
        val scroll = ScrollView(this).apply { addView(logView) }

        val pad = dp(16)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(title)
            addView(status)
            addView(start)
            addView(stop)
            addView(stats)
            addView(clear)
            addView(
                scroll,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                )
            )
            // targetSdk 35 enforces edge-to-edge: content is laid out behind
            // the status and navigation bars, so pad by the system bar insets.
            setOnApplyWindowInsetsListener { v, insets ->
                v.setPadding(
                    pad,
                    pad + insets.systemWindowInsetTop,
                    pad,
                    pad + insets.systemWindowInsetBottom
                )
                insets
            }
        }
        setContentView(root)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    private fun render() {
        status.text = if (TrackerVpnService.isRunning) "Status: active" else "Status: stopped"
        stats.text = "Blocked: ${QueryLog.blockedCount}    Passed: ${QueryLog.allowedCount}" +
            "    Rules: ${TrackerVpnService.ruleCount}"
        logView.text = QueryLog.snapshot(LOG_LINES).joinToString("\n") {
            val tag = if (it.blocked) "BLOCK" else "pass "
            "${timeFormat.format(Date(it.timeMs))}  $tag  ${it.domain}"
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun requestVpn() {
        val consent = VpnService.prepare(this)
        if (consent != null) startActivityForResult(consent, REQ_VPN) else startVpn()
    }

    @Deprecated("startActivityForResult is deprecated; the Activity Result API would require an AndroidX dependency")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VPN && resultCode == RESULT_OK) startVpn()
    }

    private fun startVpn() {
        startForegroundService(Intent(this, TrackerVpnService::class.java))
    }

    companion object {
        private const val REQ_VPN = 1
        private const val REQ_NOTIF = 2
        private const val REFRESH_MS = 1000L
        private const val LOG_LINES = 100
    }
}
