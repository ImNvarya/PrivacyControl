package com.imnvarya.privacycontrol

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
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
 */
class TrackerVpnService : VpnService() {

    private var tun: ParcelFileDescriptor? = null
    private var worker: Thread? = null
    private var pool: ExecutorService? = null
    @Volatile private var running = false
    private lateinit var blocklist: Blocklist

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        if (!running) startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        blocklist = Blocklist.fromAssets(this)
        tun = Builder()
            .setSession("PrivacyControl")
            .addAddress(TUN_ADDRESS, 32)
            .addDnsServer(FAKE_DNS)
            .addRoute(FAKE_DNS, 32)   // only DNS goes through the tunnel
            .setBlocking(true)
            .establish() ?: return
        running = true
        pool = Executors.newCachedThreadPool()
        worker = Thread({ loop(tun!!) }, "pc-vpn").also { it.start() }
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
        val reply = if (name != null && blocklist.isBlocked(name)) {
            Dns.nxdomain(q.payload)
        } else {
            forward(q.payload)
        } ?: return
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

    private fun stopVpn() {
        running = false
        pool?.shutdownNow()
        try { tun?.close() } catch (_: IOException) {}
        tun = null
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.imnvarya.privacycontrol.STOP"
        private const val TUN_ADDRESS = "10.111.222.1"
        private const val FAKE_DNS = "10.111.222.2"
        private const val UPSTREAM_DNS = "9.9.9.9"   // Quad9; make configurable later
    }
}
