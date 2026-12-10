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
 * Finding a TV: the phone's own /24, 254 addresses, port 5555, 48 at a time. A TV that answers is
 * listed before the sweep ends, so the owner does not wait for the whole subnet.
 */
object Devices {

    const val DEFAULT_PORT = 5555

    suspend fun scan(onFound: (String) -> Unit = {}): List<String> = withContext(Dispatchers.IO) {
        val prefixes = localPrefixes()
        if (prefixes.isEmpty()) return@withContext emptyList()
        val found = mutableListOf<String>()
        val gate = Semaphore(48)
        coroutineScope {
            prefixes.flatMap { prefix -> (1..254).map { "$prefix.$it" } }
                .map { ip ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            if (reachable(ip)) {
                                synchronized(found) { found += ip }
                                onFound(ip)
                            }
                        }
                    }
                }
                .awaitAll()
        }
        found.distinct().sortedBy { it.substringAfterLast('.').toIntOrNull() ?: 0 }
    }

    private fun reachable(ip: String): Boolean {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, DEFAULT_PORT), 420)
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
