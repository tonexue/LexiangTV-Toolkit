package com.lexiang.tv.tv.core

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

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

    /**
     * A download is a race now: every usable line starts at once and the first one that lands a
     * verified APK wins. Slow mirrors can no longer make the user wait minutes — they simply lose
     * the race. This budget only bounds the losers; a winner returns immediately.
     */
    private const val RACE_BUDGET_MS = 45_000L
    private const val RACE_POLL_MS = 20L

    /** How many recent releases are searched for an APK when the newest one has none. */
    const val HISTORY_LIMIT = 8

    /** The mirror that last produced bytes; the caller remembers it for the next visit. */
    @Volatile
    var lastGood: String? = null
        private set

    /** Mirrors that refused a connection in this process, keyed by route + mirror. */
    private val dead: MutableSet<String> = Collections.synchronizedSet(mutableSetOf<String>())

    /** Mirrors whose host cannot be resolved right now; leave them out of later races. */
    private val dnsDead: MutableSet<String> = Collections.synchronizedSet(mutableSetOf<String>())

    /** A dead domain is reported in English by Android; recognise both forms of that error. */
    private fun isDnsFailure(e: Throwable?): Boolean {
        val message = e?.message.orEmpty()
        return e is java.net.UnknownHostException ||
            message.contains("Unable to resolve host", ignoreCase = true) ||
            message.contains("No address associated", ignoreCase = true)
    }

    /** All lines except the ones already known to be unreachable in this process. */
    fun usable(picked: String?, lastGoodId: String?): List<Mirror> =
        Mirrors.order(picked, lastGoodId).filter { it.id !in dnsDead }

    /** The owner changed the line and expects a fresh try, including ones written off earlier. */
    fun resetDead() {
        dead.clear()
        dnsDead.clear()
    }

    /**
     * Runs every [tasks] line in parallel and returns the first non-null result. One slow or
     * throttled mirror can no longer hold up the whole lookup; whichever answers first wins.
     */
    private fun <T> firstOf(tasks: List<Pair<String, () -> T?>>, budgetMs: Long): T? {
        if (tasks.isEmpty()) return null
        val result = AtomicReference<T?>(null)
        val latch = java.util.concurrent.CountDownLatch(1)
        val done = java.util.concurrent.CountDownLatch(tasks.size)
        for ((name, task) in tasks) {
            Thread({
                try {
                    val value = try {
                        task()
                    } catch (e: Throwable) {
                        null
                    }
                    if (value != null && result.compareAndSet(null, value)) latch.countDown()
                } finally {
                    done.countDown()
                }
            }, "lx-probe-$name").apply { isDaemon = true }.start()
        }
        latch.await(budgetMs, TimeUnit.MILLISECONDS)
        // Every line failed or is still slow; give the stragglers a short grace period so a
        // response that was in flight still counts instead of throwing a false failure.
        if (result.get() == null) {
            val tail = System.currentTimeMillis() + Math.min(budgetMs, 8_000L)
            while (result.get() == null && done.count > 0 && System.currentTimeMillis() < tail) {
                Thread.sleep(RACE_POLL_MS * 5)
            }
        }
        return result.get()
    }

    fun latest(spec: DesktopSpec, picked: String?, lastGoodId: String?): DesktopRelease {
        val order = usable(picked, lastGoodId)

        // The API answers with sizes and exact asset names. Race all lines at once and take the
        // first that answers; a 403 or a dead mirror simply loses instead of costing 10 seconds.
        val api = firstOf(order.filter { "api:${it.id}" !in dead }.map { mirror ->
            mirror.id to {
                try {
                    fromApi(spec, mirror)
                } catch (e: Throwable) {
                    markDead("api", mirror, e)
                    throw e
                }
            }
        }, BUDGET_MS)
        if (api != null) return api

        // Then the plain release page. The public accelerators only forward files, so the real
        // github.com is tried first among the page routes.
        val pages = order.filter { "page:${it.id}" !in dead }
            .sortedBy { if (it.id == Mirrors.direct.id) 0 else 1 }
        val page = firstOf(pages.map { mirror ->
            mirror.id to {
                try {
                    fromPage(spec, mirror)
                } catch (e: Throwable) {
                    markDead("page", mirror, e)
                    throw e
                }
            }
        }, BUDGET_MS)
        if (page != null) return page
        throw TvException("读不到 ${spec.label} 的版本信息（网络不可用或被限流）")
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
    ): Pair<String, ReleaseAsset>? = firstOf(usable(picked, lastGoodId).map { mirror ->
        mirror.id to {
            val text = getText(mirror.wrap("https://api.github.com/repos/$repo/releases?per_page=$limit"), 12_000)
            val parsed = parseReleaseList(text, repo)
            val found = parsed.firstNotNullOfOrNull { (tag, assets) ->
                assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }?.let { tag to it }
            }
            if (found != null) lastGood = mirror.id
            found
        }
    }, BUDGET_MS)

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
        if (isDnsFailure(error)) dnsDead += mirror.id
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

    /** A losing line is asked to stop as soon as another one has already delivered the APK. */
    private class LineLost : IOException("另一条线路已完成下载")

    /**
     * Downloads [asset] into [dest] by racing every usable line at the same time. The first one
     * that lands a verified APK wins and the rest are stopped; a slow mirror therefore costs
     * nothing but a few idle bytes instead of holding the user for the whole transfer. Returns the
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
        for (mirror in usable(picked, lastGoodId)) {
            val url = mirror.asset(asset.url)
            if (url !in candidates) candidates[url] = mirror
        }
        if (candidates.isEmpty()) throw TvException("下载失败：没有可用线路")

        val stop = AtomicBoolean(false)
        val claimed = AtomicBoolean(false)
        val winner = AtomicReference<Mirror?>(null)
        val errors = Collections.synchronizedList(mutableListOf<Pair<String, Throwable>>())
        val highest = AtomicLong(0L)
        val winLatch = java.util.concurrent.CountDownLatch(1)
        val finishLatch = java.util.concurrent.CountDownLatch(candidates.size)

        // Progress must never run backwards when several lines report at different rates.
        fun report(sent: Long, total: Long) {
            while (true) {
                val seen = highest.get()
                if (sent <= seen) return
                if (highest.compareAndSet(seen, sent)) {
                    onProgress(sent, if (total > 0) total else sent)
                    return
                }
            }
        }

        candidates.entries.forEachIndexed { index, (url, mirror) ->
            val part = File(dest.parentFile, "${dest.name}.part$index")
            Thread({
                try {
                    streamToFile(url, part, { stop.get() }) { sent, total -> report(sent, total) }
                    verify(part, asset)
                    if (claimed.compareAndSet(false, true)) {
                        // Promote this line's file to the real destination, then let everyone go.
                        if (!part.renameTo(dest)) part.copyTo(dest, overwrite = true)
                        winner.set(mirror)
                        lastGood = mirror.id
                        winLatch.countDown()
                        stop.set(true)
                    }
                } catch (e: LineLost) {
                    // Another line won; nothing to report.
                } catch (e: Throwable) {
                    errors += mirror.id to e
                    if (isDnsFailure(e)) dnsDead += mirror.id
                } finally {
                    runCatching { part.delete() }
                    finishLatch.countDown()
                }
            }, "lx-download-$index").apply { isDaemon = true }.start()
        }

        val fast = winLatch.await(RACE_BUDGET_MS, TimeUnit.MILLISECONDS)
        if (!fast) {
            // Keep waiting a while for a slow-but-working network instead of failing outright;
            // this only runs when nobody has won the first, generous race window.
            val deadline = System.currentTimeMillis() + 255_000L
            while (winner.get() == null && finishLatch.count > 0 && System.currentTimeMillis() < deadline) {
                Thread.sleep(RACE_POLL_MS * 5)
            }
        }
        stop.set(true)
        finishLatch.await(2_000, TimeUnit.MILLISECONDS)

        val won = winner.get()
        if (won != null) {
            onProgress(dest.length(), dest.length())
            return won
        }
        throw TvException("下载失败：${explain(errors)}")
    }

    /**
     * Turns a pile of low-level network errors into one actionable line. A DNS failure arrives
     * almost instantly and used to win the "first error" slot, so the owner was shown a raw
     * Android "Unable to resolve host …" message from a dead mirror even when other lines were
     * still downloading. Prefer a concrete HTTP error, and never leak the English exception.
     */
    private fun explain(errors: List<Pair<String, Throwable>>): String {
        if (errors.isEmpty()) return "所有线路都不通，请换个网络或稍后再试"
        val error = errors.firstOrNull { !isDnsFailure(it.second) }?.second ?: errors.first().second
        val message = error.message.orEmpty()
        return when {
            message.contains("403", ignoreCase = true) -> "线路被限流，请稍后再试或换条线路"
            message.contains("404", ignoreCase = true) -> "安装包已被移除，请换一个版本"
            error is java.net.SocketTimeoutException ||
                message.contains("timeout", ignoreCase = true) -> "线路超时，请换条线路"
            message.contains("abort", ignoreCase = true) -> "线路中途断开，请重试"
            isDnsFailure(error) -> "当前网络解析不了加速线路，请切换网络或选 GitHub 直连"
            message.contains("SSL", ignoreCase = true) -> "线路证书异常，请换条线路"
            else -> "所有线路都下载失败，请换个网络或稍后再试"
        }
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

    private fun streamToFile(
        url: String,
        dest: File,
        shouldStop: () -> Boolean,
        onProgress: (Long, Long) -> Unit,
    ) {
        val connection = open(url, 12_000, 45_000)
        val total = connection.contentLengthLong
        var written = 0L
        connection.inputStream.use { input ->
            dest.outputStream().use { output ->
                // A 256 KB buffer halves the number of writes/reads on slow lines.
                val buffer = ByteArray(256 * 1024)
                while (!shouldStop()) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    output.write(buffer, 0, n)
                    written += n
                    onProgress(written, total)
                }
            }
        }
        if (shouldStop()) throw LineLost()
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
        return searchRaw(url, picked, lastGoodId)
    }

    /**
     * Raw JSON from any GitHub Search API URL, raced across every usable mirror. The market's
     * weekly / stars / search lists all go through here so a blocked or rate-limited line simply
     * loses the race instead of failing the whole page.
     */
    fun searchRaw(url: String, picked: String?, lastGoodId: String?): String {
        val text = firstOf(usable(picked, lastGoodId)
            .filter { "api:${it.id}" !in dead }
            .map { mirror ->
                mirror.id to {
                    val value = getText(mirror.wrap(url), 15_000)
                    lastGood = mirror.id
                    value
                }
            }, BUDGET_MS)
        return text ?: throw TvException("读取 GitHub 列表失败：所有线路都不通或被限流")
    }

    /**
     * Picks the APK that best fits this TV from a release's assets. A single release often ships
     * several ABI builds plus phone variants and oversized browser bundles; installing the wrong one
     * gives an opaque "app not installed" error on the TV. Prefers a build matching the device's
     * supported ABIs, penalises `mobile`/`phone`/`geckoIncluded`/`guard`/`lite` variants, and lightly
     * favours a moderate size.
     */
    fun pickApk(assets: List<ReleaseAsset>, supportedAbis: Array<String>): ReleaseAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        val abis = supportedAbis.toList()
        val isX86Device = abis.firstOrNull()?.startsWith("x86", ignoreCase = true) == true
        fun norm(s: String) = s.lowercase().replace(Regex("[_-]"), "")
        fun score(a: ReleaseAsset): Int {
            val n = norm(a.name)
            var s = 0
            val abiIdx = abis.indexOfFirst { abi ->
                val k = norm(abi)
                n.contains(k) || (k.startsWith("x86") && n.contains("x86"))
            }
            if (abiIdx >= 0) s += 120 - abiIdx * 12
            if (n.contains("universal")) s += 65
            if (n.contains("leanback") || n.contains("tv")) s += 35
            if (n.contains("standard")) s += 25
            if (n.contains("release")) s += 10
            if (n.contains("mobile") || n.contains("phone")) s -= 140
            if (n.contains("gecoincluded")) s -= 140
            if (n.contains("guard") || n.contains("lite")) s -= 30
            if (n.contains("x86") && !isX86Device) s -= 90
            if ((n.contains("arm64") || n.contains("armeabi")) && isX86Device) s -= 30
            s += when {
                a.sizeMb <= 0.0 -> 0
                a.sizeMb < 8.0 -> 15
                a.sizeMb < 45.0 -> 10
                a.sizeMb < 90.0 -> 0
                else -> -20
            }
            return s
        }
        return apks.maxByOrNull { score(it) }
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
