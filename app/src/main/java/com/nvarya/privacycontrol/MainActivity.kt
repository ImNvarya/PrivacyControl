package com.nvarya.privacycontrol

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    // systemWindowInsets* is deprecated since API 30; the replacement
    // (WindowInsets.getInsets) needs API 30+ and minSdk is 26.
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val title = TextView(this).apply {
            text = "PrivacyControl"
            textSize = 24f
        }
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

        val pad = dp(16)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(title)
            addView(start)
            addView(stop)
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
        startService(Intent(this, TrackerVpnService::class.java))
    }

    companion object {
        private const val REQ_VPN = 1
    }
}
