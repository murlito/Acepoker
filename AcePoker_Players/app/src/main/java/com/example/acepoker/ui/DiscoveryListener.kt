package com.example.acepoker.sync

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException

/**
 * UDP-слушатель объявлений дилера.
 * Dealer шлёт строки вида: "ACE_POKER;{ip};{port}"
 * Мы слушаем порт 49378 и возвращаем найденную пару (ip, port) или null по таймауту.
 */
object DiscoveryListener {

    private const val TAG = "Discovery"
    private const val PORT = 49378

    /**
     * @param timeoutMs сколько максимум слушать (мс)
     * @return Pair(host, port) если нашли дилера, иначе null
     */
    suspend fun listen(timeoutMs: Long = 8000L): Pair<String, Int>? = withContext(Dispatchers.IO) {
        var sock: DatagramSocket? = null
        try {
            sock = DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 1000 // 1s пакетный таймаут, крутимся в цикле до общего timeoutMs
                bind(InetSocketAddress(PORT))
            }

            val start = System.currentTimeMillis()
            val buf = ByteArray(1024)
            val packet = DatagramPacket(buf, buf.size)

            while (System.currentTimeMillis() - start < timeoutMs) {
                try {
                    sock.receive(packet)
                    val s = String(packet.data, 0, packet.length).trim()
                    Log.d(TAG, "RX '$s' from ${packet.address.hostAddress}")

                    val parts = s.split(";")
                    if (parts.size == 3 && parts[0] == "ACE_POKER") {
                        val ip = parts[1]
                        val port = parts[2].toIntOrNull() ?: continue
                        if (!ip.startsWith("127.")) {
                            Log.d(TAG, "dealer found: $ip:$port")
                            return@withContext ip to port
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    // ждём дальше до общего таймаута
                } catch (e: Exception) {
                    Log.w(TAG, "recv error: ${e.message}")
                }
            }

            Log.d(TAG, "dealer not found in ${timeoutMs}ms")
            null
        } catch (t: Throwable) {
            Log.e(TAG, "listen error", t)
            null
        } finally {
            try { sock?.close() } catch (_: Throwable) {}
        }
    }
}
