package com.lexiang.tv.tool.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/**
 * Finding a TV: the phone's own /24, 254 addresses, a set of ADB ports, 96 at a time. A TV that
 * answers is listed before the sweep ends, so the owner does not wait for the whole subnet.
 *
 * Port 5555 is the ADB default, but several vendor firmwares (notably some 创维/酷开, TCL/雷鸟
 * builds) move network ADB to 5556/5557/5558 etc. Scanning only 5555 made those sets invisible.
 * Found addresses are encoded as "host" for 5555 and "host:port" otherwise, so the UI can show
 * and connect with the right port without a separate data model.
 */
object Devices {

    const val DEFAULT_PORT = 5555

    /** Common network-ADB ports, default first. Kept short so the sweep stays fast. */
    private val ADB_PORTS = intArrayOf(5555, 5556, 5557, 5558, 5554, 5559)

    /** Encode a discovered endpoint: omit the default port to keep the list tidy. */
    fun encode(host: String, port: Int): String = if (port == DEFAULT_PORT) host else "$host:$port"

    /** Split a user entry or a discovered endpoint into host + port. Accepts "IP", "IP:port". */
    fun split(input: String): Pair<String, Int> {
        val raw = input.trim()
        if (raw.isEmpty()) return "" to DEFAULT_PORT
        val at = raw.lastIndexOf(':')
        if (at > 0 && at < raw.length - 1) {
            val port = raw.substring(at + 1).toIntOrNull()
            if (port != null && port in 1..65535) return raw.substring(0, at) to port
        }
        return raw to DEFAULT_PORT
    }

    suspend fun scan(onFound: (String) -> Unit = {}): List<String> = withContext(Dispatchers.IO) {
        val prefixes = localPrefixes()
        if (prefixes.isEmpty()) return@withContext emptyList()
        val found = mutableListOf<String>()
        val gate = Semaphore(96)
        coroutineScope {
            prefixes.flatMap { prefix -> (1..254).map { "$prefix.$it" } }
                .map { ip ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            // Default port first; stop at the first ADB port that answers so a
                            // device is not listed several times and the sweep stays short.
                            for (port in ADB_PORTS) {
                                if (reachable(ip, port)) {
                                    val endpoint = encode(ip, port)
                                    synchronized(found) { found += endpoint }
                                    onFound(endpoint)
                                    break
                                }
                            }
                        }
                    }
                }
                .awaitAll()
        }
        found.distinct().sortedBy {
            val (host, _) = split(it)
            host.substringAfterLast('.').toIntOrNull() ?: 0
        }
    }

    private fun reachable(ip: String, port: Int): Boolean {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), 700)
                true
            }
        }.getOrDefault(false)
    }

    private fun localPrefixes(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            .map { it.hostAddress.orEmpty().substringBeforeLast('.') }
            .filter { it.count { c -> c == '.' } == 2 }
            .distinct()
    }.getOrDefault(emptyList())

    // ---- remembered TVs ----

    fun load(context: Context): List<SavedDevice> {
        val raw = context.getSharedPreferences("devices", Context.MODE_PRIVATE).getString("list", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                SavedDevice(
                    host = o.optString("host"),
                    port = o.optInt("port", DEFAULT_PORT),
                    name = o.optString("name"),
                    lastSeen = o.optLong("lastSeen"),
                )
            }.filter { it.host.isNotBlank() }.sortedByDescending { it.lastSeen }
        }.getOrDefault(emptyList())
    }

    fun remember(context: Context, host: String, port: Int, name: String) {
        val list = load(context).filterNot { it.host == host && it.port == port } + SavedDevice(host, port, name, System.currentTimeMillis())
        val array = JSONArray()
        list.take(12).forEach { device ->
            array.put(
                JSONObject()
                    .put("host", device.host)
                    .put("port", device.port)
                    .put("name", device.name)
                    .put("lastSeen", device.lastSeen),
            )
        }
        context.getSharedPreferences("devices", Context.MODE_PRIVATE).edit().putString("list", array.toString()).apply()
    }

    fun forget(context: Context, host: String, port: Int) {
        val list = load(context).filterNot { it.host == host && it.port == port }
        val array = JSONArray()
        list.forEach { device ->
            array.put(
                JSONObject()
                    .put("host", device.host)
                    .put("port", device.port)
                    .put("name", device.name)
                    .put("lastSeen", device.lastSeen),
            )
        }
        context.getSharedPreferences("devices", Context.MODE_PRIVATE).edit().putString("list", array.toString()).apply()
    }
}
