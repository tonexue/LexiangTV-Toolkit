package com.lexiang.tv.tv.core

import androidx.compose.ui.graphics.ImageBitmap
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** A failure whose message is written for the viewer, not for a log file. */
class TvException(message: String) : Exception(message)

// ---- device ----

data class DeviceInfo(
    val model: String,
    val brand: String,
    val android: String,
    val sdk: Int,
    val abi: String,
    val resolution: String,
    val density: String,
    val homePkg: String,
    val homeLabel: String,
    val ip: String,
) {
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

// ---- apps ----

data class TvAppInfo(
    val pkg: String,
    val label: String,
    val system: Boolean,
    val enabled: Boolean,
    val launchable: Boolean,
    val icon: ImageBitmap?,
) {
    val displayName: String get() = label.ifBlank { pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() } }
}

data class LauncherInfo(
    val pkg: String,
    val activity: String,
    val label: String,
    val icon: ImageBitmap?,
    val isDefault: Boolean,
) {
    val component: String get() = "$pkg/$activity"
    val displayName: String get() = label.ifBlank { pkg.substringAfterLast('.') }
}

// ---- cleaning ----

enum class JunkKind(val title: String, val note: String, val defaultOn: Boolean) {
    Cache("本应用缓存", "本工具产生的临时文件与缓存，清理后自动重建", true),
    Temp("上传残留", "手机推送过的历史安装包与旧图片", true),
    Thumbs("缩略图缓存", "相册和文件管理器生成的预览图", true),
    Apks("安装包", "电视上留着的 APK 文件，装完就没用了（默认不勾选）", false),
    Orphan("卸载残留", "应用卸载后还留在存储里的数据文件夹", true),
}

data class JunkItem(
    val kind: JunkKind,
    val bytes: Long,
    val paths: List<String>,
    val enabled: Boolean = kind.defaultOn,
)

data class CleanSummary(
    val freedStorage: Long,
    val freedMemory: Long,
    val removed: Int,
    val beforeFree: Long,
    val afterFree: Long,
    val beforeAvail: Long,
    val afterAvail: Long,
    val boost: Boolean = false,
)

// ---- phone push ----

enum class PushKind(val label: String) { APK("安装包"), WALLPAPER("壁纸") }

enum class RecordState(val label: String) {
    RECEIVING("接收中"),
    WAITING("等待确认"),
    DONE("已完成"),
    FAILED("失败"),
}

data class PushRecord(
    val id: Long,
    val kind: PushKind,
    val name: String,
    val size: Long,
    val state: RecordState,
    val detail: String,
)

// ---- one progress box for the whole app ----

enum class TaskStage { Idle, Running, Done, Failed }

data class TaskProgress(
    val title: String = "",
    val stage: TaskStage = TaskStage.Idle,
    val detail: String = "",
    val progress: Float = 0f,
) {
    val running: Boolean get() = stage == TaskStage.Running
}

// ---- GitHub releases ----

data class ReleaseAsset(
    val name: String,
    val url: String,
    val sizeMb: Double,
    val flavor: String,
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

data class DesktopSpec(
    val id: String,
    val label: String,
    val repo: String,
    val page: String,
    val note: String,
)

object DesktopCatalog {
    val specs = listOf(
        DesktopSpec("aerial", "Aerial TV", "pengchujin/aerial-tv", "https://github.com/pengchujin/aerial-tv", "航拍壁纸与屏保，标准 / 守护 / 精简三版"),
        DesktopSpec("halo", "Halo TV", "Null9797/halo-tv", "https://github.com/Null9797/halo-tv", "Aerial 的衍生桌面，带应用管理与守护服务"),
    )

    fun spec(id: String): DesktopSpec = specs.first { it.id == id }
}

data class OnlineItem(
    val id: String,
    val label: String,
    val repo: String,
    val tags: String,
    val intro: String,
    val iconUrl: String,
)

/** Desktops the TV can fetch and install on its own, without a phone. */
object OnlineCatalog {
    val all = listOf(
        OnlineItem("aerial", "Aerial TV", "pengchujin/aerial-tv", "航拍壁纸 · 屏保", "航拍壁纸与屏保桌面，支持手机推送图片作为壁纸。", "https://github.com/pengchujin.png"),
        OnlineItem("halo", "Halo TV", "Null9797/halo-tv", "衍生桌面 · 应用管理", "Aerial 的衍生桌面，自带应用管理与守护服务。", "https://github.com/Null9797.png"),
        OnlineItem("gentv", "GenTV", "Elaine-Lynn/GenTV", "无广告 · 手机遥控", "无广告 Android TV 桌面，自带手机端遥控、应用管理、壁纸与桌面清理。", "https://avatars.githubusercontent.com/u/348848140?v=4"),
        OnlineItem("quiettv", "Quiet TV", "BeatsAD/quiet-tv", "国产适配 · 轻量", "面向国内电视的轻量桌面，支持应用配置、可恢复精简与机型验证。", "https://avatars.githubusercontent.com/u/31951556?v=4"),
        OnlineItem("freemytv", "Free My TV", "simbasjungles/free-my-tv", "跨平台 · 无广告", "Google TV / webOS / Tizen 通用无广告桌面，一键还原原生界面。", "https://avatars.githubusercontent.com/u/192837953?v=4"),
        OnlineItem("cleanyourtv", "Clean Your TV", "Gathin23/cleanyourtv", "精简 · Apple TV 风格", "通过 Wi-Fi 精简 Android / Google TV，并带来 Apple TV 风格桌面。", "https://avatars.githubusercontent.com/u/94786511?v=4"),
    )

    fun find(id: String): OnlineItem? = all.firstOrNull { it.id == id }
}

// ---- GitHub TV app store ----

enum class StoreCategory(val label: String) {
    ALL("全部"), LAUNCHER("桌面"), VIDEO("影视"), LIVE("直播"), TOOL("工具"),
}

data class StoreApp(
    val id: String,
    val label: String,
    val repo: String,
    val category: StoreCategory,
    val intro: String,
    val stars: Int,
    val tags: String,
    val iconUrl: String,
) {
    val starText: String get() = when {
        stars >= 1000 -> String.format(Locale.US, "%.1fk", stars / 1000.0)
        else -> stars.toString()
    }
}

/**
 * Curated, real GitHub projects that ship an Android TV APK in their Releases. Stars are a
 * snapshot used for the "popular" ranking; versions and APK links are always fetched live so the
 * store never serves a stale download. Every item is installed through the multi-mirror race in
 * [Github.download], which automatically falls back when github.com is slow or blocked.
 */
object StoreCatalog {
    private fun icon(owner: String) = "https://github.com/$owner.png"

    val all = listOf(
        StoreApp("clash", "Clash Meta", "MetaCubeX/ClashMetaForAndroid", StoreCategory.TOOL,
            "规则代理客户端，支持多协议与自定义规则；TV 上常配合网络环境使用。", 52142, "网络 · 开源", icon("MetaCubeX")),
        StoreApp("smarttube", "SmartTube", "yuliskov/SmartTube", StoreCategory.VIDEO,
            "Android TV 上最热门的开源 YouTube 客户端，无广告、支持 SponsorBlock 与 8K/HDR。", 37515, "YouTube · 无广告", icon("yuliskov")),
        StoreApp("aerial", "Aerial TV", "pengchujin/aerial-tv", StoreCategory.LAUNCHER,
            "参照 tvOS 设计的国产电视桌面，航拍壁纸与屏保，无广告、开机自动接管。", 15359, "航拍桌面 · 屏保", icon("pengchujin")),
        StoreApp("oktv", "OK影视", "FongMi/Release", StoreCategory.VIDEO,
            "FongMi 出品的 TV 影视播放器，支持自定义接口与 leanback 遥控操作。", 8137, "影视 · 自定义源", icon("FongMi")),
        StoreApp("freemytv", "Free My TV", "simbasjungles/free-my-tv", StoreCategory.LAUNCHER,
            "跨平台无广告桌面，支持 Google TV / webOS / Tizen，一键还原原生界面。", 7338, "无广告 · 跨平台", icon("simbasjungles")),
        StoreApp("mytv", "我的电视·〇", "lizongying/my-tv-0", StoreCategory.VIDEO,
            "可自定义视频源的电视播放软件，轻量、遥控器友好。", 4649, "影视 · 自定义源", icon("lizongying")),
        StoreApp("projectivy", "Projectivy Launcher", "spocky/miproja1", StoreCategory.LAUNCHER,
            "高度可定制的 Android TV 桌面，支持后台应用保活、自定义底栏与外观。", 2573, "桌面 · 可定制", icon("spocky")),
        StoreApp("tvbro", "TV Bro", "truefedex/tv-bro", StoreCategory.TOOL,
            "专为遥控器优化的 Android TV 浏览器，支持书签与鼠标模式。", 2057, "浏览器 · 遥控器", icon("truefedex")),
        StoreApp("halo", "Halo TV", "Null9797/halo-tv", StoreCategory.LAUNCHER,
            "基于 Aerial 的电视桌面，提供标准/守护/轻量三版，支持自定义底栏与山海一日。", 1939, "衍生桌面 · 守护", icon("Null9797")),
        StoreApp("gentv", "GenTV", "Elaine-Lynn/GenTV", StoreCategory.LAUNCHER,
            "无广告 Android TV 桌面，自带手机遥控、应用管理、壁纸与桌面清理。", 1440, "无广告 · 手机遥控", icon("Elaine-Lynn")),
        StoreApp("owntv", "OwnTV", "ahXN00/OwnTV", StoreCategory.LIVE,
            "原生 Android TV IPTV 播放器，Compose for TV + ExoPlayer/mpv，支持 Xtream/M3U 与 EPG。", 1025, "IPTV · EPG", icon("ahXN00")),
        StoreApp("avbox", "AVBox", "XiaochangXu/AVBox", StoreCategory.VIDEO,
            "Material Design 3 风格的多平台 TVBox 影视客户端。", 976, "影视 · MD3", icon("XiaochangXu")),
        StoreApp("twitch", "SmartTwitchTV", "fgl27/SmartTwitchTV", StoreCategory.LIVE,
            "面向智能电视与 Web 系统的 Twitch 客户端，让电视也能看直播。", 711, "Twitch · 直播", icon("fgl27")),
        StoreApp("quiettv", "Quiet TV", "BeatsAD/quiet-tv", StoreCategory.LAUNCHER,
            "面向国产电视的轻量桌面，支持应用配置、可恢复精简与机型验证。", 349, "轻量桌面 · 国产适配", icon("BeatsAD")),
        StoreApp("tvbox", "TVBox", "ZxxXinI/tvbox", StoreCategory.VIDEO,
            "面向 Android 9+ 电视的影视播放应用，支持直播点播与遥控器操作。", 342, "影视 · 直播", icon("ZxxXinI")),
        StoreApp("opentv", "OpenTV", "opentvproject/opentv", StoreCategory.LIVE,
            "免费开源 IPTV 播放器，覆盖 Android TV / Fire TV / 手机，无需账号与订阅。", 297, "IPTV · 免费", icon("opentvproject")),
        StoreApp("tiviate", "Tiviate", "Amitk2108/tiviate", StoreCategory.LIVE,
            "免费开源 IPTV / TiviMate 替代，支持 M3U、Xtream Codes、XMLTV 与 41 种语言。", 239, "IPTV · 开源", icon("Amitk2108")),
        StoreApp("once", "ONCE", "fk0u/once-home", StoreCategory.LAUNCHER,
            "干净无广告的 Android TV 桌面与直播应用，含 DVR、EPG 与多端同步。", 234, "桌面 · 无广告", icon("fk0u")),
        StoreApp("couchy", "Couchy Launcher", "conreo/couchy-launcher", StoreCategory.LAUNCHER,
            "快速、私密的一屏式 Android TV 桌面，无广告、无追踪、无账号。", 180, "桌面 · 极简", icon("conreo")),
        StoreApp("meetube", "MeeTube TV", "yashoncode/meetube-tv", StoreCategory.VIDEO,
            "界面精美的 YouTube TV 客户端，无广告、支持 SponsorBlock 与玻璃拟态 UI。", 170, "YouTube · 无广告", icon("yashoncode")),
    )

    val categories = StoreCategory.entries.toList()
}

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
        val ms = System.currentTimeMillis() - fmt.parse(updatedAt).time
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

/** The self-update offered by the project's GitHub release (TV asset only). */
data class AppUpdate(
    val tag: String,
    val version: String,
    val notes: String,
    val asset: ReleaseAsset,
    val page: String,
)

fun fmtBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${kb.toInt()} KB"
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
