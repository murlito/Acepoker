package com.example.acepoker.sync

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * UDP-слушатель объявлений дилера.
 * Dealer шлёт строки вида: "ACE_POKER;{ip};{port}"
 * Мы слушаем порт 49378 и возвращаем найденную пару (ip, port) или null по таймауту.
 * 
 * ВАЖНО: Используется MulticastLock чтобы некоторые OEM (производители) не фильтровали
 * UDP broadcast пакеты для экономии батареи!
 * 
 * HOTSPOT FALLBACK: Если UDP broadcast не работает (Android Hotspot блокирует broadcast),
 * пробуем подключиться напрямую к gateway IP - это всегда IP дилера в режиме hotspot.
 */
object DiscoveryListener {

    private const val TAG = "Discovery"
    private const val PORT = 49378
    private const val DEALER_TCP_PORT = 49377  // Стандартный TCP порт дилера

    /**
     * @param context Android Context для получения WifiManager (ОБЯЗАТЕЛЬНО для надёжной работы!)
     * @param timeoutMs сколько максимум слушать (мс)
     * @return Pair(host, port) если нашли дилера, иначе null
     */
    suspend fun listen(context: Context? = null, timeoutMs: Long = 8000L): Pair<String, Int>? = withContext(Dispatchers.IO) {
        var sock: DatagramSocket? = null
        var multicastLock: WifiManager.MulticastLock? = null
        var wifiLock: WifiManager.WifiLock? = null
        
        try {
            // КРИТИЧНО: Получаем MulticastLock чтобы OEM не фильтровали UDP broadcast!
            // Без этого некоторые планшеты (Samsung, Huawei, Xiaomi) не получают broadcast пакеты.
            if (context != null) {
                val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                if (wifiManager != null) {
                    multicastLock = wifiManager.createMulticastLock("AcePokerDiscovery")
                    multicastLock.setReferenceCounted(false)
                    multicastLock.acquire()
                    Log.d(TAG, "✅ MulticastLock acquired - UDP broadcast should work on all devices")
                    
                    @Suppress("DEPRECATION")
                    wifiLock = wifiManager.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "AcePokerDiscoveryWifi")
                    wifiLock.setReferenceCounted(false)
                    wifiLock.acquire()
                    Log.d(TAG, "✅ WifiLock acquired - WiFi will stay active")
                }
            } else {
                Log.w(TAG, "⚠️ Context not provided - MulticastLock not acquired! Some devices may not receive broadcasts.")
            }
            
            sock = DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 1000
                bind(InetSocketAddress(PORT))
            }

            val start = System.currentTimeMillis()
            val buf = ByteArray(1024)
            val packet = DatagramPacket(buf, buf.size)
            
            Log.d(TAG, "🔍 Listening for dealer broadcasts on port $PORT (timeout: ${timeoutMs}ms)...")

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
                            val elapsed = System.currentTimeMillis() - start
                            Log.d(TAG, "✅ Dealer found via UDP: $ip:$port (took ${elapsed}ms)")
                            return@withContext ip to port
                        }
                    }
                } catch (_: SocketTimeoutException) {
                } catch (e: Exception) {
                    Log.w(TAG, "recv error: ${e.message}")
                }
            }

            Log.d(TAG, "❌ UDP broadcast failed - trying hotspot gateway fallback...")
            
            // HOTSPOT FALLBACK: Попробуем подключиться к gateway IP
            // В режиме Android Hotspot, gateway = IP дилера
            val gatewayResult = tryGatewayFallback(context)
            if (gatewayResult != null) {
                return@withContext gatewayResult
            }
            
            Log.d(TAG, "❌ Dealer not found (UDP + gateway fallback failed)")
            null
        } catch (t: Throwable) {
            Log.e(TAG, "listen error", t)
            null
        } finally {
            try { sock?.close() } catch (_: Throwable) {}
            
            try {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                    Log.d(TAG, "🔓 MulticastLock released")
                }
            } catch (_: Throwable) {}
            
            try {
                if (wifiLock?.isHeld == true) {
                    wifiLock.release()
                    Log.d(TAG, "🔓 WifiLock released")
                }
            } catch (_: Throwable) {}
        }
    }
    
    /**
     * HOTSPOT FALLBACK: Пробуем подключиться к gateway IP.
     * В режиме Android Hotspot, планшет дилера = DHCP gateway для всех клиентов.
     * Поэтому gateway IP = IP дилера.
     */
    private fun tryGatewayFallback(context: Context?): Pair<String, Int>? {
        if (context == null) {
            Log.w(TAG, "⚠️ Gateway fallback: context is null")
            return null
        }
        
        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiManager == null) {
                Log.w(TAG, "⚠️ Gateway fallback: WifiManager is null")
                return null
            }
            
            @Suppress("DEPRECATION")
            val dhcpInfo = wifiManager.dhcpInfo
            if (dhcpInfo == null || dhcpInfo.gateway == 0) {
                Log.w(TAG, "⚠️ Gateway fallback: No DHCP info or gateway=0")
                return null
            }
            
            // Конвертируем int gateway в IP адрес
            val gatewayIp = intToIp(dhcpInfo.gateway)
            Log.d(TAG, "🔍 Gateway fallback: trying $gatewayIp:$DEALER_TCP_PORT...")
            
            // Пробуем TCP подключение к gateway
            var testSocket: Socket? = null
            try {
                testSocket = Socket()
                testSocket.connect(InetSocketAddress(gatewayIp, DEALER_TCP_PORT), 3000)
                testSocket.close()
                
                Log.d(TAG, "✅ Dealer found via gateway fallback: $gatewayIp:$DEALER_TCP_PORT")
                return gatewayIp to DEALER_TCP_PORT
            } catch (e: Exception) {
                Log.w(TAG, "⚠️ Gateway fallback failed: ${e.message}")
                try { testSocket?.close() } catch (_: Throwable) {}
            }
            
        } catch (t: Throwable) {
            Log.e(TAG, "Gateway fallback error", t)
        }
        
        return null
    }
    
    /**
     * Конвертирует int IP адрес (little-endian) в строку формата "x.x.x.x"
     */
    private fun intToIp(ip: Int): String {
        return "${ip and 0xFF}.${(ip shr 8) and 0xFF}.${(ip shr 16) and 0xFF}.${(ip shr 24) and 0xFF}"
    }
}
