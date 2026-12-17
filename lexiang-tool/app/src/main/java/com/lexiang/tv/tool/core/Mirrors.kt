package com.lexiang.tv.tool.core

/**
 * Ways of reaching GitHub from a phone in China.
 *
 * Every mirror is just a prefix in front of the real address: `gh-proxy.com/https://github.com/…`
 * returns the same bytes through a server that is reachable from domestic networks. The API, the
 * release page and the APK download are three different hosts upstream, and a mirror that works
 * for one may fail for another, so each [Mirror] rewrites all three.
 */
data class Mirror(
    val id: String,
    val label: String,
    private val prefix: String,
) {
    fun api(repo: String): String = prefix + "https://api.github.com/repos/$repo/releases/latest"

    fun page(repo: String): String = prefix + "https://github.com/$repo/releases/latest"

    fun assets(repo: String, tag: String): String =
        prefix + "https://github.com/$repo/releases/expanded_assets/$tag"

    /** A `browser_download_url` from the API, routed through this mirror. */
    fun asset(url: String): String = prefix + url

    /** Any absolute GitHub URL (raw image, search API, release page) through this mirror. */
    fun wrap(url: String): String = prefix + url
}

object Mirrors {

    val direct = Mirror("direct", "GitHub 直连", "")

    /**
     * Ordered the way a domestic phone usually succeeds: public accelerators first, the real
     * github.com last. A user who picks a mirror gets it first, everything else stays as backup.
     */
    val all = listOf(
        Mirror("ghproxy", "gh-proxy", "https://gh-proxy.com/"),
        Mirror("imciel", "imciel", "https://ghproxy.imciel.com/"),
        Mirror("fastgit", "fastgit", "https://fastgit.cc/"),
        Mirror("xsadwsd", "xsadwsd", "https://xsadwsd.kdns.fr/"),
        Mirror("moeyy", "moeyy", "https://github.moeyy.xyz/"),
        Mirror("gitmirror", "gitmirror", "https://hub.gitmirror.com/"),
        direct,
    )

    const val AUTO = "auto"

    fun byId(id: String?): Mirror? = all.firstOrNull { it.id == id }

    /** What the owner picked, then the defaults, with no duplicates. */
    fun order(picked: String?, lastGood: String?): List<Mirror> {
        val out = linkedSetOf<Mirror>()
        byId(picked)?.let { out += it }
        byId(lastGood)?.let { out += it }
        out += all
        return out.toList()
    }
}
