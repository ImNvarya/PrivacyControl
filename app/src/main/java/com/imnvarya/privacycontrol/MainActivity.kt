package com.imnvarya.privacycontrol

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
            addView(start)
            addView(stop)
        })
    }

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
