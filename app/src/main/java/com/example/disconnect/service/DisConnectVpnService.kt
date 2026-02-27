package com.example.disconnect.service

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress

/**
 * Local VPN service that intercepts DNS traffic and returns NXDOMAIN for
 * blocked social-media domains, effectively preventing their resolution.
 *
 * ## Architecture
 * - Creates a TUN interface that routes all traffic from the device.
 * - Reads raw IPv4 packets from the TUN file-descriptor.
 * - UDP datagrams addressed to port 53 (DNS) are parsed:
 *     - **Blocked domain** → synthetic NXDOMAIN response injected back.
 *     - **All others**     → forwarded to 8.8.8.8 via a VPN-protected socket.
 * - All non-DNS traffic is dropped (acceptable for the prototype; a production
 *   implementation would forward TCP/UDP streams via a relay socket).
 *
 * ## Usage flow (Activity-side)
 * ```
 * val intent = VpnService.prepare(context)
 * if (intent != null) {
 *     vpnLauncher.launch(intent)   // user grants permission
 * } else {
 *     context.startService(DisConnectVpnService.startIntent(context))
 * }
 * ```
 */
class DisConnectVpnService : VpnService() {

    // ── Companion ─────────────────────────────────────────────────────────────

    companion object {
        const val ACTION_START = "com.example.disconnect.START_VPN"
        const val ACTION_STOP  = "com.example.disconnect.STOP_VPN"

        /** Domains whose DNS queries will be answered with NXDOMAIN. */
        val BLOCKED_DOMAINS: Set<String> = setOf(
            // TikTok core + CDN
            "tiktok.com", "www.tiktok.com", "vm.tiktok.com", "m.tiktok.com",
            "tiktokv.com", "www.tiktokv.com",
            "tiktokcdn.com", "www.tiktokcdn.com",
            "tiktokio.com",
            "muscdn.com", "www.muscdn.com",
            "byteoversea.com",
            // Instagram
            "instagram.com", "www.instagram.com",
            // Snapchat
            "snapchat.com", "www.snapchat.com",
            // Twitter / X
            "twitter.com", "www.twitter.com",
            "x.com", "www.x.com",
            // Facebook
            "facebook.com", "www.facebook.com",
            // Reddit
            "reddit.com", "www.reddit.com",
            // Pinterest
            "pinterest.com", "www.pinterest.com",
        )

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        /** F7 — Upstream DNS server; updated by WellnessMonitorService from PreferencesManager. */
        @Volatile var upstreamDns: String = "8.8.8.8"

        fun startIntent(ctx: Context): Intent =
            Intent(ctx, DisConnectVpnService::class.java).setAction(ACTION_START)

        fun stopIntent(ctx: Context): Intent =
            Intent(ctx, DisConnectVpnService::class.java).setAction(ACTION_STOP)
    }

    // ── State ─────────────────────────────────────────────────────────────────

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunnelJob: Job? = null
    private var tun: ParcelFileDescriptor? = null

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startTunnel()
            ACTION_STOP  -> stopTunnel()
        }
        return START_STICKY
    }

    override fun onRevoke() {
        stopTunnel()
    }

    override fun onDestroy() {
        stopTunnel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = super.onBind(intent)

    // ── Tunnel setup ──────────────────────────────────────────────────────────

    private fun startTunnel() {
        stopTunnel()
        val pfd = Builder()
            .setSession("DisConnect VPN")
            .addAddress("10.99.0.1", 32)
            .addRoute("0.0.0.0", 0)       // intercept all IPv4 traffic
            .addAddress("fd00::1", 7)     // IPv6 TUN address
            .addRoute("::", 0)            // intercept all IPv6 traffic (dropped in handlePacket)
            .addDnsServer("10.99.0.1")
            .setMtu(1500)
            .setBlocking(false)
            .addDisallowedApplication(packageName) // avoid routing our own traffic
            .establish() ?: return

        tun = pfd
        _isRunning.value = true

        tunnelJob = scope.launch {
            runTunnel(pfd)
        }
    }

    private fun stopTunnel() {
        tunnelJob?.cancel()
        tunnelJob = null
        tun?.close()
        tun = null
        _isRunning.value = false
        stopSelf()
    }

    // ── Packet loop ───────────────────────────────────────────────────────────

    private suspend fun runTunnel(pfd: ParcelFileDescriptor) = withContext(Dispatchers.IO) {
        val input  = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val buf    = ByteArray(32_767)

        while (isActive && tun != null) {
            val len = try { input.read(buf) } catch (_: Exception) { break }
            if (len <= 0) { delay(5); continue }

            val packet   = buf.copyOf(len)
            val response = handlePacket(packet)
            if (response != null) output.write(response)
        }
    }

    // ── Packet dispatch ───────────────────────────────────────────────────────

    /** Returns a response to write back into the TUN fd, or null to drop. */
    private suspend fun handlePacket(pkt: ByteArray): ByteArray? {
        if (pkt.size < 20) return null                      // too short for IPv4

        val version  = (pkt[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null                       // only IPv4

        val ihl      = (pkt[0].toInt() and 0x0F) * 4
        val protocol = pkt[9].toInt() and 0xFF
        if (protocol != 17) return null                     // only UDP

        if (pkt.size < ihl + 8) return null
        val dstPort  = ((pkt[ihl + 2].toInt() and 0xFF) shl 8) or
                        (pkt[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return null                      // only DNS

        val dnsOff   = ihl + 8
        if (pkt.size <= dnsOff) return null

        val dnsQuery = pkt.copyOfRange(dnsOff, pkt.size)
        val domain   = parseDnsQueryName(dnsQuery) ?: return null

        val dnsResp  = if (isDomainBlocked(domain)) {
            buildNxDomain(dnsQuery)
        } else {
            forwardDns(dnsQuery) ?: return null
        }

        return wrapInIpUdp(pkt, ihl, dnsResp)
    }

    // ── DNS helpers ───────────────────────────────────────────────────────────

    /** Extracts the query name from a raw DNS message (RFC 1035 §4.1.2). */
    private fun parseDnsQueryName(dns: ByteArray): String? {
        if (dns.size < 12) return null
        val sb = StringBuilder()
        var i  = 12
        while (i < dns.size) {
            val len = dns[i].toInt() and 0xFF
            if (len == 0) break
            if (i + 1 + len > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(dns, i + 1, len, Charsets.US_ASCII))
            i += 1 + len
        }
        return sb.toString().lowercase().ifBlank { null }
    }

    private fun isDomainBlocked(domain: String): Boolean =
        BLOCKED_DOMAINS.any { blocked ->
            domain == blocked || domain.endsWith(".$blocked")
        }

    /**
     * Crafts a minimal NXDOMAIN response with the same transaction ID as [query].
     * Flags: QR=1 (response), Opcode=0, AA=0, TC=0, RD=1, RA=1, RCODE=3.
     */
    private fun buildNxDomain(query: ByteArray): ByteArray {
        val resp = query.copyOf()
        resp[2] = ((resp[2].toInt() or 0x80)).toByte()            // QR = 1
        resp[3] = ((resp[3].toInt() and 0xF0.inv()) or 0x83).toByte() // RA=1, RCODE=3
        return resp
    }

    /**
     * Forwards [dnsQuery] to 8.8.8.8:53 via a VPN-exempt [DatagramSocket]
     * and returns the upstream response, or null on timeout.
     */
    private suspend fun forwardDns(dnsQuery: ByteArray): ByteArray? =
        withContext(Dispatchers.IO) {
            try {
                val sock = DatagramSocket()
                protect(sock)   // exclude from VPN to avoid routing loop
                sock.soTimeout = 2_000

                val sendPkt = DatagramPacket(
                    dnsQuery, dnsQuery.size,
                    InetAddress.getByName(upstreamDns), 53   // F7: configurable upstream
                )
                sock.send(sendPkt)

                val recvBuf = ByteArray(512)
                val recvPkt = DatagramPacket(recvBuf, recvBuf.size)
                sock.receive(recvPkt)
                sock.close()

                recvBuf.copyOf(recvPkt.length)
            } catch (_: Exception) { null }
        }

    // ── IPv4 / UDP packet construction ────────────────────────────────────────

    /**
     * Wraps [dnsPayload] in a UDP + IPv4 packet that is the mirror image of
     * [original] (source/dest IPs and ports swapped) so the device accepts it.
     */
    private fun wrapInIpUdp(
        original:   ByteArray,
        ihl:        Int,
        dnsPayload: ByteArray
    ): ByteArray {
        val udpLen   = 8 + dnsPayload.size
        val totalLen = ihl + udpLen
        val resp     = ByteArray(totalLen)

        // Copy original IPv4 header
        original.copyInto(resp, 0, 0, ihl)

        // Swap src ↔ dst IP
        original.copyInto(resp, 12, 16, 20)   // dst → src
        original.copyInto(resp, 16, 12, 16)   // src → dst

        // Update total-length field
        resp[2] = ((totalLen ushr 8) and 0xFF).toByte()
        resp[3] = (totalLen and 0xFF).toByte()

        // Recalculate IP header checksum
        resp[10] = 0; resp[11] = 0
        val cs = ipChecksum(resp, 0, ihl)
        resp[10] = ((cs ushr 8) and 0xFF).toByte()
        resp[11] = (cs and 0xFF).toByte()

        // UDP header — swap src ↔ dst port
        resp[ihl]     = original[ihl + 2]
        resp[ihl + 1] = original[ihl + 3]
        resp[ihl + 2] = original[ihl]
        resp[ihl + 3] = original[ihl + 1]

        // UDP length
        resp[ihl + 4] = ((udpLen ushr 8) and 0xFF).toByte()
        resp[ihl + 5] = (udpLen and 0xFF).toByte()

        // UDP checksum = 0 (optional for IPv4)
        resp[ihl + 6] = 0; resp[ihl + 7] = 0

        // DNS payload
        dnsPayload.copyInto(resp, ihl + 8)

        return resp
    }

    /** One's-complement Internet checksum (RFC 1071). */
    private fun ipChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        val end = offset + length
        var i   = offset
        while (i < end - 1) {
            sum += ((data[i].toLong() and 0xFF) shl 8) or (data[i + 1].toLong() and 0xFF)
            i   += 2
        }
        if (length % 2 == 1) sum += (data[end - 1].toLong() and 0xFF) shl 8
        while (sum ushr 16 != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
}
