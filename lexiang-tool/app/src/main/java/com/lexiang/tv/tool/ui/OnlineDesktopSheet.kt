package com.lexiang.tv.tool.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.Github
import com.lexiang.tv.tool.core.OnlineDesktops
import com.lexiang.tv.tool.core.ToolState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Secondary page under 「在线桌面」: curated GitHub launchers with screenshots and intros. */
@Composable
fun OnlineDesktopSheet(
    state: ToolState,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
) {
    Sheet(onDismiss) {
        SheetHeader("在线桌面库", "GenTV / Quiet TV / Free My TV / Clean Your TV", onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            LaunchedEffect(Unit) {
                if (state.onlineReleases.isEmpty() && !state.onlineLoading) state.fetchOnlineDesktops()
            }
            InstallTaskStrip(state)

            if (!state.isConnected) {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Warning, Ink.amberSoft, 16.dp)
                        Spacer(Modifier.width(9.dp))
                        Label("先连接电视，安装按钮才会生效", size = 11.sp, color = Ink.dim)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            OnlineDesktops.all.forEach { desktop ->
                val release = state.onlineReleases[desktop.repo]
                val hasApk = release?.assets?.any { it.name.endsWith(".apk", ignoreCase = true) } == true
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Prefer the project's real launcher icon; fall back to a generic badge.
                            val icon = state.appIcons[desktop.id]
                            if (icon != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = icon,
                                    contentDescription = "${desktop.label} 应用图标",
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .border(1.dp, Ink.line, RoundedCornerShape(13.dp)),
                                )
                            } else {
                                GlyphBadge(Glyph.Tv, Ink.blue, 58.dp)
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Label(desktop.label, size = 14.sp, weight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                Label(desktop.intro, size = 10.sp, color = Ink.dim, lineHeight = 15.sp)
                                Spacer(Modifier.height(5.dp))
                                Label(desktop.tags, size = 9.sp, color = Ink.amberSoft)
                            }
                        }
                        // Screenshot preview below the icon/title row, only when it loaded.
                        state.thumbnails[desktop.id]?.let { thumb ->
                            Spacer(Modifier.height(9.dp))
                            androidx.compose.foundation.Image(
                                bitmap = thumb,
                                contentDescription = "${desktop.label} 界面截图",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, Ink.line, RoundedCornerShape(10.dp)),
                            )
                        }
                        Spacer(Modifier.height(9.dp))
                        Label(
                            when {
                                release == null -> "版本读取失败 · 安装时会自动重试"
                                release.tag.isNotBlank() -> "最新版本 ${release.tag}${if (!hasApk) " · 将查找历史 APK" else ""}"
                                else -> "点击安装时自动检查版本"
                            },
                            size = 9.sp,
                            color = if (release == null) Ink.faint else Ink.mint,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton(
                                text = "GitHub",
                                modifier = Modifier.weight(1f),
                                onClick = { openUrl(state, desktop.page) },
                            )
                            PrimaryButton(
                                text = "安装到电视",
                                modifier = Modifier.weight(1.2f),
                                enabled = state.isConnected && !state.task.running,
                                onClick = { scope.launch { state.installOnlineDesktop(desktop.id) } },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(11.dp))
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(13.dp)) {
                    Label("说明", size = 11.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(7.dp))
                    Label(
                        "· 这里只安装 APK，不会改动电视的默认桌面。\n" +
                            "· 装好后到首页「桌面候选」选它作为守护目标，再设为主页。\n" +
                            "· 最新版若没带 APK，会自动到最近 ${Github.HISTORY_LIMIT} 个历史版本里查找。\n" +
                            "· 都没有 APK 的项目（如 Clean Your TV 只发布脚本），请点 GitHub 到页面手动下载。",
                        size = 10.sp,
                        color = Ink.dim,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}

private fun openUrl(state: ToolState, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { state.context.startActivity(intent) }
        .onFailure { state.toast = "没有可用的浏览器" }
}
