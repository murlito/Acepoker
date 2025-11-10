package com.example.pokerdealer.sync

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Рассылает UDP-анонс для автопоиска игроками.
 * Формат: "ACE_POKER;{ip};{port}" на 255.255.255.255:49378 каждые ~2с.
 * Гарантируем, что {ip} — рабочий IPv4 (не 0.0.0.0 и не loopback).
 */
class DiscoveryBroadcaster(
    private val ipHint: String,   // можно передавать "0.0.0.0" — мы сами подберём адрес
    private val port: Int
) {
    companion object { const val DISCOVERY_PORT = 49378 }

    @Volatile private var running = false
    private var thread: Thread? = null

    private fun pickEffectiveIp(): String {
        // 1) если подсказка — нормальный адрес, используем её
        if (ipHint.isNotBlank() && ipHint != "0.0.0.0" && !ipHint.startsWith("127.")) return ipHint

        // 2) иначе найдём первый активный IPv4 не-loopback
        try {
            val nifs = NetworkInterface.getNetworkInterfaces()
            for (ni in nifs) {
                if (!ni.isUp || ni.isLoopback) continue
                val addrs = ni.inetAddresses
                for (addr in addrs) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress
                    }
                }
            }
        } catch (_: Throwable) { /* ignore */ }

        // 3) крайний случай (не должен случаться)
        return "0.0.0.0"
    }

    fun start() {
        if (running) return
        running = true
        thread = Thread {
            val socket = DatagramSocket().apply { broadcast = true }
            try {
                val ip = pickEffectiveIp()
                val bytes = "ACE_POKER;$ip;$port".toByteArray()
                val target = InetAddress.getByName("255.255.255.255")
                val pkt = DatagramPacket(bytes, bytes.size, target, DISCOVERY_PORT)

                while (running) {
                    try { socket.send(pkt) } catch (_: Throwable) { /* пропускаем */ }
                    try { Thread.sleep(2000) } catch (_: InterruptedException) { }
                }
            } finally {
                try { socket.close() } catch (_: Throwable) { }
            }
        }.also { it.isDaemon = true; it.start() }
    }

    fun stop() {
        running = false
        try { thread?.interrupt() } catch (_: Throwable) {}
        thread = null
    }
}
