package com.lexiang.tv.tv.core

import java.net.Inet4Address
import java.net.NetworkInterface

/** Finds the address a phone on the same Wi-Fi / LAN should open in its browser. */
object NetUtil {

    private fun priority(name: String): Int {
        val n = name.lowercase()
        return when {
            n.startsWith("wlan") -> 0
            n.startsWith("eth") -> 1
            n.startsWith("en") -> 2
            n.startsWith("ap") || n.startsWith("swlan") || n.startsWith("softap") -> 3
            n.startsWith("br") -> 4
            else -> 9
        }
    }

    fun localIps(): List<String> {
        val found = mutableListOf<Pair<Int, String>>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList().orEmpty() }.getOrDefault(emptyList())
        for (ni in interfaces) {
            val up = runCatching { ni.isUp }.getOrDefault(false)
            val loop = runCatching { ni.isLoopback }.getOrDefault(true)
            if (!up || loop) continue
            val rank = priority(ni.name.orEmpty())
            for (addr in ni.inetAddresses.toList()) {
                if (addr !is Inet4Address) continue
                if (addr.isLoopbackAddress || addr.isLinkLocalAddress) continue
                val text = addr.hostAddress ?: continue
                // Prefer private LAN ranges over anything routable on the public internet.
                val score = if (addr.isSiteLocalAddress) rank else rank + 20
                found += score to text
            }
        }
        return found.sortedBy { it.first }.map { it.second }.distinct()
    }

    fun localIp(): String? = localIps().firstOrNull()
}
