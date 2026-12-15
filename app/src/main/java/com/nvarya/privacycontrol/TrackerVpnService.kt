package com.nvarya.privacycontrol

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Local DNS-sinkhole VPN. Only DNS traffic enters the tunnel: blocked
 * domains get NXDOMAIN, everything else is forwarded to the upstream resolver.
 * Runs as a foreground service (specialUse) with an ongoing notification.
 */
class TrackerVpnService : VpnService() {

    private var tun: ParcelFileDescriptor? = null
    private var pool: ExecutorService? = null
    @Volatile private var running = false
    private lateinit var blocklist: Blocklist

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        enterForeground()
        if (!running) startVpn()
        return START_STICKY
    }

    private fun enterForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "VPN status", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, TrackerVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
            "Stop",
            stop
        ).build()
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Tracker blocking active")
            .setContentText("DNS filtering via local VPN")
            .setContentIntent(open)
            .addAction(stopAction)
            .setOngoing(true)
            .build()
        try {
            startForeground(NOTIF_ID, notification)
        } catch (e: RuntimeException) {
            // Foreground start rejected by the OS; the VPN itself keeps working.
        }
    }

    private fun startVpn() {
        val fd = Builder()
            .setSession("PrivacyControl")
            .addAddress(TUN_ADDRESS, 32)
            .addDnsServer(FAKE_DNS)
            .addRoute(FAKE_DNS, 32)   // only DNS goes through the tunnel
            .setBlocking(true)
            .establish()
        if (fd == null) {
            // VPN consent missing or revoked.
            stopVpn()
            return
        }
        tun = fd
        running = true
        isRunning = true
        pool = Executors.newCachedThreadPool()
        Thread({
            // Parsing a large list takes a few hundred ms; queries issued meanwhile
            // wait in the tunnel buffer until loop() starts reading.
            blocklist = try {
                Blocklist.fromAssets(this@TrackerVpnService)
            } catch (e: Exception) {
                // Keep DNS working (no filtering) rather than stalling every lookup.
                Log.e(TAG, "blocklist load failed", e)
                Blocklist(emptySet())
            }
            ruleCount = blocklist.size
            loop(fd)
        }, "pc-vpn").start()
    }

    private fun loop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        try {
            while (running) {
                val n = input.read(buf)
                if (n < 0) break
                if (n == 0) continue
                val pkt = buf.copyOf(n)
                pool?.execute { handle(pkt, output) }
            }
        } catch (_: IOException) {
            // tunnel closed
        }
    }

    private fun handle(pkt: ByteArray, output: FileOutputStream) {
        val q = Dns.parseUdpDnsQuery(pkt) ?: return
        val name = Dns.questionName(q.payload)
        val blocked = name != null && blocklist.isBlocked(name)
        if (name != null) QueryLog.add(name, blocked)
        val reply = (if (blocked) Dns.nxdomain(q.payload) else forward(q.payload)) ?: return
        val out = Dns.buildUdpPacket(q.dstAddr, q.srcAddr, q.dstPort, q.srcPort, reply)
        try {
            synchronized(output) { output.write(out) }
        } catch (_: IOException) {
        }
    }

    private fun forward(payload: ByteArray): ByteArray? = try {
        DatagramSocket().use { s ->
            protect(s)                       // keep this socket outside the VPN
            s.soTimeout = 3000
            s.connect(InetAddress.getByName(UPSTREAM_DNS), 53)
            s.send(DatagramPacket(payload, payload.size))
            val r = ByteArray(4096)
            val p = DatagramPacket(r, r.size)
            s.receive(p)
            r.copyOf(p.length)
        }
    } catch (_: IOException) {
        null
    }

    private fun releaseTunnel() {
        running = false
        isRunning = false
        ruleCount = 0
        pool?.shutdownNow()
        try { tun?.close() } catch (_: IOException) {}
        tun = null
    }

    private fun stopVpn() {
        releaseTunnel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Called when the user revokes the VPN permission from system settings. */
    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        releaseTunnel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.nvarya.privacycontrol.STOP"
        private const val TAG = "TrackerVpnService"
        private const val CHANNEL_ID = "vpn_status"
        private const val NOTIF_ID = 1
        private const val TUN_ADDRESS = "10.111.222.1"
        private const val FAKE_DNS = "10.111.222.2"
        private const val UPSTREAM_DNS = "9.9.9.9"   // Quad9, plain DNS over UDP/53

        @Volatile
        var isRunning = false
            private set

        /** Number of block rules currently loaded. */
        @Volatile
        var ruleCount = 0
            private set
    }
}
