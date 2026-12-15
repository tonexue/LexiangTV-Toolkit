package com.lexiang.tv.tool.core

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Finds the newest release of a desktop project and fetches its APK.
 *
 * Two things made this fail on real phones before: `api.github.com` is often unreachable, and when
 * it is reachable through a shared accelerator its per-IP hourly quota is already spent, so it
 * answers 403. So version discovery now has two routes — the API, and the plain release page whose
 * HTML lists the same download links — and both are tried on every mirror before giving up.
 * The APK itself is also tried on every mirror, with the bytes checked before they are handed to
 * the TV.
 */
object Github {

    private const val UA = "Mozilla/5.0 (Linux; Android 12; TV) LexiangTV/1.0"
    private const val BUDGET_MS = 30_000L

    /** How many recent releases are searched for an APK when the newest one has none. */
    const val HISTORY_LIMIT = 8

    /** The mirror that last produced bytes; the caller remembers it for the next visit. */
    var lastGood: String? = null
        private set

    /** Mirrors that refused a connection in this process, keyed by route + mirror. */
    private val dead = mutableSetOf<String>()

    /** The owner changed the line and expects a fresh try, including ones written off earlier. */
    fun resetDead() {
        dead.clear()
    }

    fun latest(spec: DesktopSpec, picked: String?, lastGoodId: String?): DesktopRelease {
        val deadline = System.currentTimeMillis() + BUDGET_MS
        val order = Mirrors.order(picked, lastGoodId)
        var last: Exception? = null

        // The API answers with sizes and exact asset names, and fails fast when it fails.
        for (mirror in order.filter { "api:${it.id}" !in dead }) {
            if (System.currentTimeMillis() > deadline) break
            val attempt = runCatching { fromApi(spec, mirror) }
            attempt.getOrNull()?.let { return it }
            val error = attempt.exceptionOrNull()
            markDead("api", mirror, error)
            last = error as? Exception ?: last
        }

        // Then the plain release page. Tried on the real github.com first: the public accelerators
        // only forward release files, and answer an HTML request with nothing usable.
        val pages = order.filter { "page:${it.id}" !in dead }
            .sortedBy { if (it.id == Mirrors.direct.id) 0 else 1 }
        for (mirror in pages) {
            if (System.currentTimeMillis() > deadline) break
            val attempt = runCatching { fromPage(spec, mirror) }
            attempt.getOrNull()?.let { return it }
            val error = attempt.exceptionOrNull()
            markDead("page", mirror, error)
            last = error as? Exception ?: last
        }
        throw AdbException("读不到 ${spec.label} 的版本信息（${last?.message ?: "网络不可用"}）")
    }

    /**
     * Look for any APK in the recent releases, newest first. Many projects publish an APK only in
     * older tags (or ship source archives in the latest one); checking a handful of releases lets
     * the search page offer a real one-tap install instead of a dead "无 APK" button.
     */
    fun findApkInHistory(
        repo: String,
        picked: String?,
        lastGoodId: String?,
        limit: Int = HISTORY_LIMIT,
    ): Pair<String, ReleaseAsset>? {
        for (mirror in Mirrors.order(picked, lastGoodId)) {
            val text = runCatching { getText(mirror.wrap("https://api.github.com/repos/$repo/releases?per_page=$limit"), 12_000) }
                .getOrNull() ?: continue
            val parsed = runCatching { parseReleaseList(text, repo) }.getOrNull() ?: continue
            val found = parsed.firstNotNullOfOrNull { (tag, assets) ->
                assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }?.let { tag to it }
            }
            if (found != null) {
                lastGood = mirror.id
                return found
            }
        }
        return null
    }

    /** Parses `GET /releases` into (tag, apk-free asset list) pairs, newest first. */
    private fun parseReleaseList(text: String, repo: String): List<Pair<String, List<ReleaseAsset>>> {
        val root = JSONObject(text)
        val array = root.optJSONArray("items") ?: root.optJSONArray("releases") ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val tag = item.optString("tag_name")
            if (tag.isBlank()) return@mapNotNull null
            val assets = buildList {
                item.optJSONArray("assets")?.let { arr ->
                    for (j in 0 until arr.length()) {
                        val a = arr.getJSONObject(j)
                        val name = a.optString("name")
                        if (!name.endsWith(".apk", ignoreCase = true)) continue
                        add(
                            ReleaseAsset(
                                name = name,
                                url = a.optString("browser_download_url"),
                                sizeMb = a.optDouble("size", 0.0) / 1_048_576.0,
                                flavor = flavorOf(name),
                            ),
                        )
                    }
                }
            }
            tag to assets
        }
    }

    /** Only connection-level failures are worth remembering; an HTTP 403 says the host is alive. */
    private fun markDead(route: String, mirror: Mirror, error: Throwable?) {
        when (error) {
            is java.net.SocketTimeoutException,
            is java.net.ConnectException,
            is java.net.UnknownHostException,
            is javax.net.ssl.SSLException,
            -> dead += "$route:${mirror.id}"
            else -> Unit
        }
    }

    // ---- route 1: the JSON API ----

    private fun fromApi(spec: DesktopSpec, mirror: Mirror): DesktopRelease {
        val text = try {
            getText(mirror.api(spec.repo), 10_000)
        } catch (e: Exception) {
            throw IOException(
                when {
                    e.message?.contains("403") == true -> "GitHub 接口限流"
                    e.message?.contains("404") == true -> "仓库或版本不存在"
                    else -> e.message ?: "网络错误"
                },
            )
        }
        if (!text.trimStart().startsWith("{")) throw IOException("返回的不是版本信息")
        val json = JSONObject(text)
        val tag = json.optString("tag_name", "")
        val array = json.optJSONArray("assets")
        val assets = buildList {
            if (array != null) for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val name = item.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                add(
                    ReleaseAsset(
                        name = name,
                        url = item.optString("browser_download_url"),
                        sizeMb = item.optDouble("size", 0.0) / 1_048_576.0,
                        flavor = flavorOf(name),
                    ),
                )
            }
        }
        // A release with no APK is still a valid result: keep the tag/page so the UI can show the
        // version and offer a browser fallback. Throwing here made callers drop the whole card.
        lastGood = mirror.id
        return DesktopRelease(spec.id, spec.label, spec.repo, tag, spec.page, assets)
    }

    // ---- route 2: the release page, for when the API is blocked or rate limited ----

    private fun fromPage(spec: DesktopSpec, mirror: Mirror): DesktopRelease {
        val (finalUrl, html) = getTextAndUrl(mirror.page(spec.repo), 12_000)
        val tag = Regex("/releases/tag/([^\"'?#/]+)").find(finalUrl)?.groupValues?.get(1)
            ?: Regex("/releases/tag/([^\"'?#/]+)").find(html)?.groupValues?.get(1)
            ?: ""
        if (tag.isBlank() && apkLinks(html).isEmpty()) throw IOException("发布页打不开")

        var links = apkLinks(html)
        // GitHub renders the asset list in a separate fragment; the page alone may not carry it.
        if (links.isEmpty() && tag.isNotEmpty()) {
            links = apkLinks(getText(mirror.assets(spec.repo, tag), 12_000))
        }

        val assets = links.map { path ->
            ReleaseAsset(
                name = path.substringAfterLast('/'),
                url = if (path.startsWith("http")) path else "https://github.com$path",
                sizeMb = 0.0,
                flavor = flavorOf(path),
            )
        }.distinctBy { it.name }
        lastGood = mirror.id
        return DesktopRelease(spec.id, spec.label, spec.repo, tag, spec.page, assets)
    }

    /** Absolute and relative `/owner/repo/releases/download/tag/file.apk` links, in page order. */
    private fun apkLinks(html: String): List<String> =
        Regex("""(?:href="|["'(])((?:https://github\.com)?/[^"'()\s]+/releases/download/[^"'()\s]+\.apk)""")
            .findAll(html)
            .map { it.groupValues[1] }
            .distinct()
            .toList()

    private fun flavorOf(name: String): String = when {
        name.contains("guard", ignoreCase = true) -> "guard"
        name.contains("lite", ignoreCase = true) -> "lite"
        else -> "standard"
    }

    // ---- the bytes ----

    /**
     * Downloads [asset] into [dest], trying the direct address and then every mirror. Returns the
     * mirror that worked so the UI can say which line is alive.
     */
    fun download(
        asset: ReleaseAsset,
        dest: File,
        picked: String?,
        lastGoodId: String?,
        onProgress: (Long, Long) -> Unit,
    ): Mirror {
        val candidates = linkedMapOf<String, Mirror>()
        for (mirror in Mirrors.order(picked, lastGoodId)) {
            candidates[mirror.asset(asset.url)] = mirror
        }
        var last: Exception? = null
        for ((url, mirror) in candidates) {
            // A public accelerator often resets a transfer midway ("Software caused connection
            // abort" on Windows). That is transient: retry the same line before writing it off.
            repeat(3) { attempt ->
                if (attempt > 0) Thread.sleep(500L * attempt)
                try {
                    streamToFile(url, dest, onProgress)
                    verify(dest, asset)
                    lastGood = mirror.id
                    return mirror
                } catch (e: Exception) {
                    last = e
                    runCatching { dest.delete() }
                }
            }
        }
        val reason = when {
            last?.message?.contains("abort", ignoreCase = true) == true -> "线路中途断开，请重试或换条线路"
            last?.message?.contains("timeout", ignoreCase = true) == true -> "线路超时，请换条线路"
            else -> last?.message ?: "所有线路都不通，请换个网络或稍后再试"
        }
        throw AdbException("下载失败：$reason")
    }

    /** A truncated or HTML-error page would otherwise reach `pm install` and fail there. */
    private fun verify(file: File, asset: ReleaseAsset) {
        val length = file.length()
        if (length < 200_000) throw IOException("只下到 ${length / 1024} KB，线路中断")
        val head = ByteArray(4)
        file.inputStream().use { it.read(head) }
        if (!(head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte())) {
            throw IOException("线路返回的不是安装包")
        }
        // Some domestic mirrors re-pack the response or report a slightly different byte count.
        // Only reject a clear mismatch (>20%); a tolerant check avoids blocking valid installs.
        val expected = (asset.sizeMb * 1_048_576).toLong()
        if (expected > 200_000 && kotlin.math.abs(length - expected) > expected / 5) {
            throw IOException("大小不一致，线路可能改写了文件")
        }
    }

    private fun streamToFile(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
        val connection = open(url, 12_000, 45_000)
        val total = connection.contentLengthLong
        var written = 0L
        connection.inputStream.use { input ->
            dest.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    output.write(buffer, 0, n)
                    written += n
                    onProgress(written, total)
                }
            }
        }
    }

    private fun getText(url: String, timeoutMs: Int): String = getTextAndUrl(url, timeoutMs).second

    private fun getTextAndUrl(url: String, timeoutMs: Int): Pair<String, String> {
        val connection = open(url, 12_000, timeoutMs)
        val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val finalUrl = connection.url?.toString() ?: url
        return finalUrl to text
    }

    /** Read a release from any repository, not just the two bundled launchers. */
    fun latestAny(repo: String, label: String, picked: String?, lastGoodId: String?): DesktopRelease {
        val page = "https://github.com/$repo"
        return latest(DesktopSpec("_any", label, repo, page, ""), picked, lastGoodId)
    }

    /** Raw JSON from GitHub repository search, routed through the same mirrors as releases. */
    fun searchRepositories(query: String, picked: String?, lastGoodId: String?): String {
        val term = query.trim() + " android tv"
        val url = "https://api.github.com/search/repositories?q=" +
            URLEncoder.encode(term, "UTF-8") + "&sort=stars&per_page=8"
        var last: Exception? = null
        for (mirror in Mirrors.order(picked, lastGoodId)) {
            if ("api:${mirror.id}" in dead) continue
            val attempt = runCatching { getText(mirror.wrap(url), 15_000) }
            attempt.getOrNull()?.let {
                lastGood = mirror.id
                return it
            }
            last = attempt.exceptionOrNull() as? Exception ?: last
        }
        throw AdbException("搜索失败：${last?.message ?: "所有线路都不通"}")
    }

    /** Bytes from a raw URL (used for desktop thumbnails), through a mirror. */
    fun bytes(url: String, timeoutMs: Int = 20_000): ByteArray {
        val connection = open(url, 12_000, timeoutMs)
        return connection.inputStream.use { it.readBytes() }
    }

    private fun open(url: String, connectMs: Int, readMs: Int): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = connectMs
        connection.readTimeout = readMs
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", UA)
        connection.setRequestProperty("Accept", "application/vnd.github+json, text/html;q=0.8")
        // Without this some proxies answer gzip and `contentLength` stops matching the file.
        connection.setRequestProperty("Accept-Encoding", "identity")
        connection.connect()
        val code = connection.responseCode
        if (code !in 200..299) throw IOException("HTTP $code")
        return connection
    }
}
