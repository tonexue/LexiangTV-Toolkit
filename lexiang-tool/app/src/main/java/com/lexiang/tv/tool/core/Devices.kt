package com.lexiang.tv.tool.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.Executors

/**
 * Finding a TV: the phone's own /24, 254 addresses, a set of ADB ports.
 *
 * Port 5555 is the ADB default, but several vendor firmwares (notably some 创维/酷开, TCL/雷鸟
 * builds) move network ADB to 5556/5557/5558 etc. Scanning only 5555 made those sets invisible.
 * Found addresses are encoded as "host" for 5555 and "host:port" otherwise, so the UI can show
 * and connect with the right port without a separate data model.
 *
 * Speed: every (address, port) pair is probed in parallel with a short 450 ms timeout instead of
 * walking the six ports one after another for each address. Unresponsive addresses therefore cost
 * one timeout rather than six, and the whole sweep finishes in about three seconds worst case.
 * Remembered TVs are probed first, on their own threads, so the one the owner wants shows up
 * almost immediately.
 */
object Devices {

    const val DEFAULT_PORT = 5555

    /** Common network-ADB ports, default first. */
    private val ADB_PORTS = intArrayOf(5555, 5556, 5557, 5558, 5554, 5559)

    /** LAN RTT is a few milliseconds; 280 ms is plenty for a TV's adbd to accept a TCP socket. */
    private const val PROBE_TIMEOUT_MS = 280

    /**
     * Concurrent blocking probes. A blocking Socket.connect keeps its thread busy for the whole
     * timeout, and Dispatchers.IO only has ~64 threads, so the scan runs on its own short-lived
     * pool: with 160 real sockets in flight the full /24 sweep finishes in ~2 s instead of ~8 s.
     */
    private const val PARALLEL = 160

    /** Virtual / mobile interfaces that never carry a TV on the same Wi-Fi. */
    private val SKIP_IFACE = listOf(
        "tun", "tap", "ppp", "rmnet", "ccmni", "clat", "rndis", "usb",
        "p2p", "dummy", "sit", "ip6tnl", "gre", "ifb", "v4-", "ipsec",
    )
    private val LAN_IFACE = listOf("wlan", "eth", "en", "swlan")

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

    /** One TCP connect attempt. Refused connections return at once; silent hosts cost [timeoutMs]. */
    fun probe(ip: String, port: Int, timeoutMs: Int = PROBE_TIMEOUT_MS): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(ip, port), timeoutMs)
            true
        }
    }.getOrDefault(false)

    /**
     * First ADB port answering on [host], or null when none does. All common ports are tried at
     * once so a TV listening on 5557 is found in the time of a single timeout, not four refused
     * attempts plus one timeout. The default 5555 is preferred when several answer.
     */
    suspend fun findOpenPort(host: String, timeoutMs: Int = 600): Int? = coroutineScope {
        val probes = ADB_PORTS.map { port ->
            port to async(Dispatchers.IO) { probe(host, port, timeoutMs) }
        }
        if (probes.first().second.await()) return@coroutineScope DEFAULT_PORT
        probes.drop(1).firstOrNull { it.second.await() }?.first
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun scan(priority: List<String> = emptyList(), onFound: (String) -> Unit = {}): List<String> {
        val prefixes = localPrefixes()
        if (prefixes.isEmpty()) return emptyList()
        val found = java.util.concurrent.ConcurrentHashMap<String, Int>()
        // Let the remembered TVs answer immediately on the default pool; the full sweep gets its
        // own fixed pool so blocking connects really run 160 at a time.
        val probePool = Executors.newFixedThreadPool(PARALLEL) { r ->
            Thread(r, "lx-scan-probe").apply { isDaemon = true }
        }
        val probeDispatcher = probePool.asCoroutineDispatcher()
        try {
            withContext(Dispatchers.IO) {
                coroutineScope {
                    // Remembered TVs go first on their own threads so a reconnect target is listed at once.
                    launch(Dispatchers.IO) {
                        priority.mapNotNull { raw ->
                            val (host, port) = split(raw)
                            if (host.isBlank()) null else host to port
                        }.map { (host, port) ->
                            async(Dispatchers.IO) {
                                if (probe(host, port, PROBE_TIMEOUT_MS) && found.putIfAbsent(host, port) == null) {
                                    onFound(encode(host, port))
                                }
                            }
                        }.awaitAll()
                    }
                    val hosts = prefixes.flatMap { prefix -> (1..254).map { "$prefix.$it" } }
                    for (ip in hosts) {
                        for (port in ADB_PORTS) {
                            launch(probeDispatcher) {
                                // A lower port already answered for this address: skip the rest.
                                if (found.containsKey(ip)) return@launch
                                if (probe(ip, port, PROBE_TIMEOUT_MS) && found.putIfAbsent(ip, port) == null) {
                                    onFound(encode(ip, port))
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            probePool.shutdown()
        }
        return found.entries
            .map { encode(it.key, it.value) }
            .distinct()
            .sortedBy { entry -> split(entry).first.substringAfterLast('.').toIntOrNull() ?: 0 }
    }

    private fun localPrefixes(): List<String> = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
        // Prefer the real LAN adapter; a VPN or mobile interface would add a second, useless /24.
        val preferred = interfaces.filter { n -> LAN_IFACE.any { n.name.lowercase().startsWith(it) } }
        val usable = if (preferred.isNotEmpty()) {
            preferred
        } else {
            interfaces.filter { n -> SKIP_IFACE.none { n.name.lowercase().startsWith(it) } }.ifEmpty { interfaces }
        }
        usable.flatMap { it.inetAddresses.toList() }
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
