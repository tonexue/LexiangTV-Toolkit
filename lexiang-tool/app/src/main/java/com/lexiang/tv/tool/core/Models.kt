package com.lexiang.tv.tool.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** A TV the phone has connected to before, kept so the next visit is one tap. */
data class SavedDevice(val host: String, val port: Int, val name: String, val lastSeen: Long)

data class TvInfo(
    val model: String,
    val brand: String,
    val android: String,
    val sdk: Int,
    val abi: String,
    val home: String,
    val hasDesktop: Boolean,
    val desktopPackages: List<String> = emptyList(),
) {
    val desktopInstalled: Boolean get() = hasDesktop || desktopPackages.isNotEmpty()
    val homeName: String get() = home.substringBefore('/').ifBlank { "未知" }
    val displayName: String get() = model.ifBlank { brand }.ifBlank { "Android TV" }
}

data class Memory(val totalKb: Long, val availKb: Long) {
    val usedKb: Long get() = (totalKb - availKb).coerceAtLeast(0)
    val usedPercent: Float get() = if (totalKb <= 0) 0f else (usedKb.toFloat() / totalKb).coerceIn(0f, 1f)
}

data class Storage(val totalKb: Long, val freeKb: Long) {
    val usedKb: Long get() = (totalKb - freeKb).coerceAtLeast(0)
    val usedPercent: Float get() = if (totalKb <= 0) 0f else (usedKb.toFloat() / totalKb).coerceIn(0f, 1f)
}

/** Metadata the TV-side probe reads straight from PackageManager for one installed package. */
data class AppMeta(val label: String, val iconPng: ByteArray?)

data class TvApp(
    val pkg: String,
    val system: Boolean,
    val enabled: Boolean,
    /** Real application label from the TV; empty when the probe is unavailable. */
    val label: String = "",
    /** 64x64 PNG bytes of the real launcher icon; null when the probe is unavailable. */
    val iconPng: ByteArray? = null,
) {
    /** What the list shows: the real label, or a readable fallback built from the package name. */
    val displayName: String get() = label.ifBlank {
        pkg.substringAfterLast('.').replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

enum class JunkKind(val title: String, val note: String) {
    Cache("应用缓存", "各家应用攒下的图片、视频与临时文件，删了会自动重建"),
    Orphan("卸载残留", "应用卸掉了，数据文件夹还留在电视里"),
    Apks("安装包", "电视上留着的 APK，装完就没用了"),
    Thumbs("缩略图缓存", "相册和文件管理器生成的预览图"),
    Temp("系统临时文件", "系统与调试留下的临时目录"),
}

data class Junk(
    val kind: JunkKind,
    val bytes: Long,
    val paths: List<String>,
    val enabled: Boolean = true,
)

data class CleanResult(
    val freedStorage: Long,
    val freedMemory: Long,
    val removed: Int,
    val failed: Int,
    val beforeFree: Long,
    val afterFree: Long,
    val beforeAvail: Long,
    val afterAvail: Long,
    /** True for the one-tap memory boost, false for a cache clean. */
    val boost: Boolean = false,
)

enum class PushStage { Idle, Preparing, Sending, Installing, Done, Failed }

data class PushState(
    val stage: PushStage = PushStage.Idle,
    val title: String = "",
    val detail: String = "",
    val progress: Float = 0f,
    val log: List<String> = emptyList(),
    /** What the TV answered, verbatim, so a failure can be copied instead of guessed at. */
    val raw: String = "",
)

// ---- one progress box for the whole tool ----

enum class TaskStage { Idle, Running, Done, Failed }

data class TaskProgress(
    val title: String = "",
    val stage: TaskStage = TaskStage.Idle,
    val detail: String = "",
    val progress: Float = 0f,
    val log: List<String> = emptyList(),
) {
    val running: Boolean get() = stage == TaskStage.Running
}

// ---- smart install from GitHub releases ----

data class ReleaseAsset(
    val name: String,
    val url: String,
    val sizeMb: Double,
    val flavor: String, // guard / standard / lite
)

data class DesktopRelease(
    val id: String,
    val label: String,
    val repo: String,
    val tag: String,
    val page: String,
    val assets: List<ReleaseAsset>,
) {
    fun asset(flavor: String): ReleaseAsset? =
        assets.firstOrNull { it.flavor == flavor } ?: assets.firstOrNull()
}

data class DesktopTarget(
    val id: String,
    val label: String,
    val flavor: String,
    val pkg: String,
    val activity: String,
    val guardService: String?,
) {
    val component: String get() = "$pkg/$activity"
    val flavorLabel: String get() = when (flavor) {
        "guard" -> "守护版"
        "lite" -> "精简版"
        else -> "标准版"
    }
}

data class DesktopSpec(
    val id: String,
    val label: String,
    val repo: String,
    val page: String,
    val note: String,
)

object DesktopCatalog {
    val specs = listOf(
        DesktopSpec(
            "aerial", "Aerial TV", "pengchujin/aerial-tv",
            "https://github.com/pengchujin/aerial-tv",
            "航拍壁纸与屏保，标准 / 守护 / 精简三版",
        ),
        DesktopSpec(
            "halo", "Halo TV", "Null9797/halo-tv",
            "https://github.com/Null9797/halo-tv",
            "Aerial 的衍生桌面，带应用管理与守护服务",
        ),
    )

    fun spec(id: String): DesktopSpec = specs.first { it.id == id }

    fun target(id: String, flavor: String): DesktopTarget = when (id) {
        "aerial" -> when (flavor) {
            "lite" -> DesktopTarget(id, "Aerial TV", flavor, "app.orchard.tv.lite", "app.orchard.tv.lite.HomeActivity", null)
            "guard" -> DesktopTarget(id, "Aerial TV", flavor, "app.orchard.tv", "app.orchard.tv.MainActivity", "app.orchard.tv.guard.HomeGuardService")
            else -> DesktopTarget(id, "Aerial TV", flavor, "app.orchard.tv", "app.orchard.tv.MainActivity", null)
        }
        else -> when (flavor) {
            "lite" -> DesktopTarget(id, "Halo TV", flavor, "app.halotv.launcher.lite", "app.orchard.tv.lite.HomeActivity", null)
            "guard" -> DesktopTarget(id, "Halo TV", flavor, "app.halotv.launcher", "app.orchard.tv.MainActivity", "app.orchard.tv.guard.HomeGuardService")
            else -> DesktopTarget(id, "Halo TV", flavor, "app.halotv.launcher", "app.orchard.tv.MainActivity", null)
        }
    }
}

/** A curated GitHub desktop that gets its own detail page with a screenshot and introduction. */
data class OnlineDesktop(
    val id: String,
    val label: String,
    val repo: String,
    val page: String,
    val branch: String,
    val thumbPath: String,
    val intro: String,
    val tags: String,
    /** Real launcher icon paths inside the repo, tried in order before falling back to the owner avatar. */
    val iconPaths: List<String> = emptyList(),
    val ownerAvatar: String = "",
) {
    val thumbUrl: String get() = "https://raw.githubusercontent.com/$repo/$branch/$thumbPath"
    fun iconUrls(): List<String> = iconPaths.map { "https://raw.githubusercontent.com/$repo/$branch/$it" } + ownerAvatar
}

object OnlineDesktops {
    val all = listOf(
        OnlineDesktop(
            "gentv", "GenTV", "Elaine-Lynn/GenTV", "https://github.com/Elaine-Lynn/GenTV",
            "main", "docs/media/readme/screenshots/tv/01-alpine-lake.png",
            "无广告 Android TV 桌面，自带手机端遥控、应用管理、壁纸与桌面清理。",
            "无广告 · 手机遥控 · 壁纸",
            listOf("launcher/app/src/main/res/mipmap-nodpi/ic_launcher.png"),
            "https://avatars.githubusercontent.com/u/348848140?v=4",
        ),
        OnlineDesktop(
            "quiettv", "Quiet TV", "BeatsAD/quiet-tv", "https://github.com/BeatsAD/quiet-tv",
            "main", "docs/assets/home-1.3.0.png",
            "面向国内电视的轻量桌面，支持应用配置、可恢复精简与机型验证。",
            "国产适配 · 轻量 · 可恢复",
            listOf("app/src/main/res/drawable-nodpi/quiettv_launcher.png", "docs/assets/cover.png"),
            "https://avatars.githubusercontent.com/u/31951556?v=4",
        ),
        OnlineDesktop(
            "freemytv", "Free My TV", "simbasjungles/free-my-tv", "https://github.com/simbasjungles/free-my-tv",
            "main", "docs/assets/icon-512.png",
            "Google TV / webOS / Tizen 通用无广告桌面，一键还原原生界面。",
            "跨平台 · 无广告 · 一键还原",
            listOf("app/res/drawable-nodpi/icon.png", "docs/assets/icon-512.png"),
            "https://avatars.githubusercontent.com/u/192837953?v=4",
        ),
        OnlineDesktop(
            "cleanyourtv", "Clean Your TV", "Gathin23/cleanyourtv", "https://github.com/Gathin23/cleanyourtv",
            "main", "docs/focus-2-up-netflix.png",
            "通过 Wi-Fi 精简 Android / Google TV，并带来 Apple TV 风格桌面。",
            "精简 · Apple TV 风格 · 社区热门",
            emptyList(),
            "https://avatars.githubusercontent.com/u/94786511?v=4",
        ),
    )

    fun spec(id: String): OnlineDesktop = all.first { it.id == id }
}

/** One GitHub repository hit in the online app search. */
data class GithubRepoHit(
    val repo: String,
    val name: String,
    val desc: String,
    val url: String,
    val stars: Int,
)

data class GithubAppHit(
    val repo: String,
    val name: String,
    val desc: String,
    val url: String,
    val stars: Int,
    val tag: String,
    val asset: ReleaseAsset?,
    val fromHistory: Boolean = false,
)

/** The self-update offered by the app's own GitHub release. */
data class AppUpdate(
    val tag: String,
    val version: String,
    val notes: String,
    val asset: ReleaseAsset,
    val page: String,
)

/** Any launcher on the TV can be the guard target, not just the bundled desktops. */
data class GuardTarget(
    val pkg: String,
    val component: String,
    val label: String = "",
) {
    val displayLabel: String get() = label.ifBlank {
        pkg.substringAfterLast('.').replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

data class GuardState(
    val enabled: Boolean = false,
    val label: String = "",
    val pkg: String = "",
    val lastCheck: String = "",
    val restores: Int = 0,
)

// ---- live GitHub app market (weekly / stars / search) ----

enum class MarketRank(val label: String, val hint: String) {
    WEEKLY("本周热度", "近 7 天活跃 · 按 Star 与更新热度"),
    STARS("按星排名", "GitHub 全时段 Star 总榜"),
    SEARCH("搜索结果", "在 Android TV 开源项目中搜索"),
}

/** Coarse shelf category derived from a repo's topics + wording, similar to TVBee's channels. */
enum class MarketCategory(val label: String) {
    ALL("全部"), LAUNCHER("桌面"), LIVE("直播"), PLAYER("播放器"), VIDEO("影音"), GAME("游戏"), TOOL("工具"), OTHER("其他");

    companion object {
        /** Filter chips, in display order. */
        val filters: List<MarketCategory> get() = listOf(ALL, LAUNCHER, LIVE, PLAYER, VIDEO, GAME, TOOL, OTHER)

        fun of(item: MarketRepo): MarketCategory {
            val topics = item.topics.joinToString(" ").lowercase()
            val text = (item.label + " " + item.desc).lowercase()
            fun has(vararg keys: String) = keys.any { topics.contains(it) || text.contains(it) }
            return when {
                has("launcher", "桌面", "home screen", "homescreen", "leanback launcher") -> LAUNCHER
                has("iptv", "直播", "live tv", "livetv", "tvbox", "m3u", "电视直播") -> LIVE
                has("player", "播放器", "vlc", "mpv", "kodi", "exoplayer", "media player") -> PLAYER
                has("video", "movie", "film", "影音", "影视", "影院", "jellyfin", "emby", "plex", "bilibili", "youtube") -> VIDEO
                has("game", "游戏", "emulator", "模拟器", "retro", "arcade", "moonlight") -> GAME
                has("tool", "工具", "clean", "清理", "file manager", "文件管理", "browser", "浏览器", "remote", "遥控", "backup", "备份", "download", "下载", "screenshot", "截图") -> TOOL
                else -> OTHER
            }
        }
    }
}

/** A live GitHub repository returned by the market's weekly / stars / search queries. */
data class MarketRepo(
    val repo: String,
    val label: String,
    val desc: String,
    val stars: Int,
    val forks: Int,
    val updatedAt: String,
    val createdAt: String,
    val language: String?,
    val topics: List<String>,
    val iconUrl: String,
    val heat: Int = 0,
    val isNewThisWeek: Boolean = false,
    val openIssues: Int = 0,
    val license: String? = null,
    val defaultBranch: String = "",
    val homepage: String = "",
) {
    val starText: String get() = when {
        stars >= 1000 -> String.format(Locale.US, "%.1fk", stars / 1000.0)
        else -> stars.toString()
    }

    val forkText: String get() = when {
        forks >= 1000 -> String.format(Locale.US, "%.1fk", forks / 1000.0)
        else -> forks.toString()
    }

    /** Days since the last push, from ISO-8601 `updatedAt`. */
    val daysAgo: Int get() = runCatching {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val parsed = fmt.parse(updatedAt)?.time ?: return@runCatching 999
        val ms = System.currentTimeMillis() - parsed
        (ms / 86_400_000L).toInt().coerceAtLeast(0)
    }.getOrDefault(999)

    val updatedText: String get() = when {
        daysAgo <= 0 -> "今天更新"
        daysAgo < 30 -> "${daysAgo} 天前更新"
        daysAgo < 365 -> "${daysAgo / 30} 个月前更新"
        else -> "${daysAgo / 365} 年前更新"
    }

    val category: MarketCategory get() = MarketCategory.of(this)
}

/** The best TV-compatible APK found in a repository's releases, plus its tag. */
data class MarketApk(
    val asset: ReleaseAsset,
    val tag: String,
)

/** What the market last installed for a repo, so its card can show 已安装 / 可更新. */
data class MarketInstalled(val repo: String, val pkg: String, val tag: String) {
    companion object {
        fun encode(v: MarketInstalled): String = "${v.repo}|${v.pkg}|${v.tag}"

        fun decode(raw: String?): MarketInstalled? {
            val parts = raw?.split('|', limit = 3) ?: return null
            if (parts.size != 3 || parts[0].isBlank() || parts[1].isBlank()) return null
            return MarketInstalled(parts[0], parts[1], parts[2])
        }
    }
}

/** True when [candidate] (e.g. v1.2.0) names a newer version than [installed] (e.g. 1.1.9). */
fun newerTag(candidate: String, installed: String): Boolean {
    val a = Regex("\\d+").findAll(candidate).map { it.value.toIntOrNull() ?: 0 }.toList()
    val b = Regex("\\d+").findAll(installed).map { it.value.toIntOrNull() ?: 0 }.toList()
    if (a.isEmpty() || b.isEmpty()) return false
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}
