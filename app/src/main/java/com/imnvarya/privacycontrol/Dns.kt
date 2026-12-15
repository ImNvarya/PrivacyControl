package com.imnvarya.privacycontrol

/** Minimal IPv4 + UDP + DNS packet helpers. */
object Dns {

    class UdpQuery(
        val srcAddr: ByteArray,
        val dstAddr: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val payload: ByteArray
    )

    /** Returns the DNS query inside an IPv4/UDP packet sent to port 53, or null. */
    fun parseUdpDnsQuery(p: ByteArray): UdpQuery? {
        if (p.size < 28) return null
        if ((p[0].toInt() shr 4) != 4) return null
        val ihl = (p[0].toInt() and 0x0F) * 4
        if (ihl < 20 || p.size < ihl + 8) return null
        if ((p[9].toInt() and 0xFF) != 17) return null
        val srcPort = u16(p, ihl)
        val dstPort = u16(p, ihl + 2)
        val udpLen = u16(p, ihl + 4)
        if (dstPort != 53) return null
        val payloadLen = udpLen - 8
        if (payloadLen < 12 || ihl + 8 + payloadLen > p.size) return null
        return UdpQuery(
            p.copyOfRange(12, 16),
            p.copyOfRange(16, 20),
            srcPort,
            dstPort,
            p.copyOfRange(ihl + 8, ihl + 8 + payloadLen)
        )
    }

    /** Domain name from the first question of a DNS message. */
    fun questionName(dns: ByteArray): String? = readName(dns)?.first

    /** Builds an NXDOMAIN answer for the given query. */
    fun nxdomain(query: ByteArray): ByteArray? {
        val (_, nameEnd) = readName(query) ?: return null
        val end = nameEnd + 4 // QTYPE + QCLASS
        if (end > query.size) return null
        val r = query.copyOfRange(0, end)
        val rd = r[2].toInt() and 0x01
        r[2] = (0x80 or rd).toByte()   // QR=1, keep RD
        r[3] = 0x83.toByte()           // RA=1, RCODE=3 (NXDOMAIN)
        for (i in 6..11) r[i] = 0      // no answer/authority/additional
        return r
    }

    /** Wraps a UDP payload into an IPv4 packet. */
    fun buildUdpPacket(
        src: ByteArray, dst: ByteArray,
        srcPort: Int, dstPort: Int, payload: ByteArray
    ): ByteArray {
        val total = 20 + 8 + payload.size
        val b = ByteArray(total)
        b[0] = 0x45
        b[2] = (total shr 8).toByte(); b[3] = total.toByte()
        b[6] = 0x40                    // Don't Fragment
        b[8] = 64                      // TTL
        b[9] = 17                      // UDP
        System.arraycopy(src, 0, b, 12, 4)
        System.arraycopy(dst, 0, b, 16, 4)
        val ck = checksum(b, 0, 20)
        b[10] = (ck shr 8).toByte(); b[11] = ck.toByte()
        val udpLen = 8 + payload.size
        b[20] = (srcPort shr 8).toByte(); b[21] = srcPort.toByte()
        b[22] = (dstPort shr 8).toByte(); b[23] = dstPort.toByte()
        b[24] = (udpLen shr 8).toByte();  b[25] = udpLen.toByte()
        // UDP checksum 0 = not used (allowed over IPv4)
        System.arraycopy(payload, 0, b, 28, payload.size)
        return b
    }

    private fun readName(d: ByteArray): Pair<String, Int>? {
        var i = 12
        val sb = StringBuilder()
        while (true) {
            if (i >= d.size) return null
            val len = d[i].toInt() and 0xFF
            if (len == 0) { i++; break }
            if ((len and 0xC0) != 0) return null   // no compression in questions
            if (i + 1 + len > d.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(d, i + 1, len, Charsets.US_ASCII))
            i += 1 + len
        }
        return sb.toString() to i
    }

    private fun u16(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)

    private fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = off
        while (i < off + len) {
            sum += ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
            i += 2
        }
        while ((sum shr 16) != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
}
