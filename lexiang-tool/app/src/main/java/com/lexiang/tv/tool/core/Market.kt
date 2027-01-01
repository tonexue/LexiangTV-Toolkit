package com.lexiang.tv.tool.core

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.exp

/**
 * Live GitHub market for Android TV apps, mirrored from the TV client so both ends show the same
 * rankings and search results.
 *
 * GitHub's public Trending page ("N stars this week") is HTML-only and unreachable from domestic
 * networks through the APK mirrors, so "本周热度" is derived from the official Search API instead:
 * repositories tagged `android-tv` pushed within the last 7 days, ranked by a heat score that
 * blends total stars with how recently the project was updated. Every number is live from GitHub,
 * while dormant high-star repos drop and actively maintained ones rise.
 *
 * Every request goes through [Github.searchRaw], which races all mirrors.
 */
object Market {

    private const val PAGE_SIZE = 30

    private fun weekAgoUtc(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return fmt.format(Date(System.currentTimeMillis() - 7L * 86_400_000L))
    }

    /** URL for a GitHub Search API query, sorted by stars. */
    private fun searchUrl(query: String, perPage: Int = PAGE_SIZE): String =
        "https://api.github.com/search/repositories?q=" +
            java.net.URLEncoder.encode(query.trim(), "UTF-8") +
            "&sort=stars&order=desc&per_page=$perPage"

    /** Weekly heat: active `android-tv` repos in the last 7 days, re-ranked by star × freshness. */
    fun weekly(picked: String?, lastGoodId: String?): List<MarketRepo> {
        val query = "topic:android-tv pushed:>${weekAgoUtc()}"
        val list = parse(Github.searchRaw(searchUrl(query), picked, lastGoodId))
        val now = System.currentTimeMillis()
        return list.map { item ->
            val days = runCatching {
                val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                val parsed = fmt.parse(item.updatedAt)?.time ?: return@runCatching 3f
                ((now - parsed) / 86_400_000L).toFloat().coerceIn(0f, 7f)
            }.getOrDefault(3f)
            // Stars dominate; a recent push gives up to ~2x boost so this week's active projects rise.
            val heat = (item.stars * (0.5f + 1.5f * exp(-days / 7f))).toInt()
            item.copy(heat = heat, isNewThisWeek = item.daysAgo <= 7)
        }.sortedByDescending { it.heat }
    }

    /** All-time star chart of `android-tv` projects. */
    fun byStars(picked: String?, lastGoodId: String?): List<MarketRepo> =
        parse(Github.searchRaw(searchUrl("topic:android-tv"), picked, lastGoodId))
            .sortedByDescending { it.stars }

    /**
     * Keyword search inside the Android TV ecosystem. Tries `<keyword> topic:android-tv` first;
     * if that yields too few hits, falls back to `<keyword> android tv` so a niche query still
     * returns something useful.
     */
    fun search(keyword: String, picked: String?, lastGoodId: String?): List<MarketRepo> {
        val term = keyword.trim()
        if (term.isEmpty()) return emptyList()
        val scoped = parse(Github.searchRaw(searchUrl("$term topic:android-tv", 24), picked, lastGoodId))
        if (scoped.size >= 6) return scoped.sortedByDescending { it.stars }
        val broad = runCatching {
            parse(Github.searchRaw(searchUrl("$term android tv", 24), picked, lastGoodId))
        }.getOrDefault(emptyList())
        // Merge, de-duplicate by repo, keep the union ranked by stars.
        return (scoped + broad).distinctBy { it.repo }.sortedByDescending { it.stars }
    }

    /** Parses `GET /search/repositories` JSON into market entries. */
    fun parse(text: String): List<MarketRepo> {
        val root = JSONObject(text)
        val array = root.optJSONArray("items") ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val repo = item.optString("full_name").ifBlank { return@mapNotNull null }
            val owner = item.optJSONObject("owner")?.optString("login").orEmpty()
            val topics = buildList {
                item.optJSONArray("topics")?.let { arr ->
                    for (j in 0 until arr.length()) add(arr.optString(j))
                }
            }
            MarketRepo(
                repo = repo,
                label = item.optString("name").ifBlank { repo.substringAfterLast('/') },
                desc = item.optString("description").ifBlank { "暂无项目介绍" },
                stars = item.optInt("stargazers_count", 0),
                forks = item.optInt("forks_count", 0),
                updatedAt = item.optString("pushed_at").ifBlank { item.optString("updated_at") },
                createdAt = item.optString("created_at"),
                language = item.optString("language").ifBlank { null },
                topics = topics,
                iconUrl = "https://github.com/$owner.png",
                openIssues = item.optInt("open_issues_count", 0),
                license = item.optJSONObject("license")?.optString("spdx_id").orEmpty()
                    .takeIf { it.isNotBlank() && it != "NOASSERTION" },
                defaultBranch = item.optString("default_branch"),
                homepage = item.optString("homepage"),
            )
        }
    }

    /**
     * Finds the best TV-installable APK in a repository's releases, or null if none of the recent
     * releases ships an APK. Uses the connected TV's ABI list so a phone build or wrong-arch
     * build is not offered.
     */
    fun bestApk(
        repo: String,
        label: String,
        picked: String?,
        lastGoodId: String?,
        supportedAbis: Array<String>,
    ): MarketApk? = runCatching {
        val release = Github.latestAny(repo, label, picked, lastGoodId)
        Github.pickApk(release.assets, supportedAbis)?.let { return MarketApk(it, release.tag) }
        val found = Github.findApkInHistory(repo, picked, lastGoodId, limit = 5)
        if (found != null) {
            val fromHistory = Github.pickApk(listOf(found.second), supportedAbis) ?: found.second
            MarketApk(fromHistory, found.first)
        } else null
    }.getOrNull()
}
