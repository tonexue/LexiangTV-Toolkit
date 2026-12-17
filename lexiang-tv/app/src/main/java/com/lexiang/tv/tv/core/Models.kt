package com.lexiang.tv.tv.core

import androidx.compose.ui.graphics.ImageBitmap
import java.util.Locale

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
