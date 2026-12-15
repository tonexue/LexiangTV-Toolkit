package com.lexiang.tv.tool.core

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
