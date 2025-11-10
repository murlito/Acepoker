package com.example.acepoker.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.text.format.Formatter
import android.util.Log
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Collections

/**
 * Lightweight LAN auto-discovery helpers.
 *
 * Typical use:
 *   val subnet = AutoDiscovery.guessSubnet(context) ?: "192.168.1."
 *   val server = AutoDiscovery.scanRange(subnet, port = 7777)  // returns "192.168.1.42" or null
 */
object AutoDiscovery {

    private const val TAG = "AutoDiscovery"

    /**
     * Tries to read Wi-Fi gateway (router) IP.
     * Returns string like "192.168.1.1" or null on failure.
     */
    fun getWifiGateway(context: Context): String? {
        return try {
            val wm = context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as WifiManager

            val dhcp = wm.dhcpInfo ?: return null

            // Variant 1 (simple; deprecated but fine for our purpose):
            @Suppress("DEPRECATION")
            Formatter.formatIpAddress(dhcp.gateway)

            // --- If you prefer the modern approach, comment out the 3 lines above and use below: ---
            // val bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(dhcp.gateway).array()
            // InetAddress.getByAddress(bytes).hostAddress
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Guesses LAN subnet string with trailing dot, e.g. "192.168.1."
     * Priority:
     *  1) Use Wi-Fi gateway (if available)
     *  2) Use first site-local IPv4 address from active interfaces
     *  3) Fallback to common home subnets
     */
    fun guessSubnet(context: Context? = null): String? {
        // 1) Try to derive from gateway
        try {
            if (context != null && isWifiOrEthernetConnected(context)) {
                val gw = getWifiGateway(context)
                if (!gw.isNullOrBlank() && gw.count { it == '.' } == 3) {
                    val subnet = gw.substringBeforeLast(".") + "."
                    return subnet
                }
            }
        } catch (_: Throwable) {
            // ignore
        }

        // 2) Try to derive from local IPv4 addresses
        try {
            val ifaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (ni in ifaces) {
                if (!ni.isUp || ni.isLoopback) continue
                val addrs = Collections.list(ni.inetAddresses)
                for (addr in addrs) {
                    if (addr is Inet4Address && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress
                        if (ip != null && ip.count { it == '.' } == 3) {
                            return ip.substringBeforeLast(".") + "."
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // ignore
        }

        // 3) Fallback list — return the first candidate
        return listOf(
            "192.168.1.",
            "192.168.0.",
            "192.168.10.",
            "10.0.0.",
            "10.1.1."
        ).firstOrNull()
    }

    /**
     * Scans IP range inside provided subnet (e.g. "192.168.1.") for an open TCP port.
     * Returns the first host responding within timeout, or null.
     *
     * @param subnet   like "192.168.1."
     * @param port     TCP port to probe (e.g., your game server port)
     * @param start    host range start (inclusive)
     * @param end      host range end (inclusive)
     */
    fun scanRange(
        subnet: String,
        port: Int,
        start: Int = 2,
        end: Int = 254,
        timeoutMs: Int = 180
    ): String? {
        var found: String? = null
        for (host in start..end) {
            val ip = "$subnet$host"
            if (isPortOpen(ip, port, timeoutMs)) {
                found = ip
                break
            }
        }
        return found
    }

    /**
     * Checks if a TCP port is open on a host within the timeout.
     */
    fun isPortOpen(host: String, port: Int, timeoutMs: Int = 180): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Convenience: returns true if loopback/localhost.
     */
    fun isLoopback(host: String): Boolean {
        return host == "127.0.0.1" || host.equals("localhost", ignoreCase = true)
    }

    private fun isWifiOrEthernetConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Throwable) {
            false
        }
    }
}

/* ---- Optional top-level wrappers (если проект вызывал старые функции напрямую): ---- */

fun getWifiGateway(context: Context): String? = AutoDiscovery.getWifiGateway(context)
fun guessSubnet(context: Context? = null): String? = AutoDiscovery.guessSubnet(context)
fun isOpen(host: String, port: Int, timeoutMs: Int = 180): Boolean = AutoDiscovery.isPortOpen(host, port, timeoutMs)
fun scanRange(subnet: String, port: Int, start: Int = 2, end: Int = 254, timeoutMs: Int = 180): String? =
    AutoDiscovery.scanRange(subnet, port, start, end, timeoutMs)
