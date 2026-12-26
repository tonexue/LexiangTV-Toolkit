package com.lexiang.tv.tool.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.BuildConfig
import com.lexiang.tv.tool.R
import com.lexiang.tv.tool.core.ToolState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** "Me" tab: author, appearance, self-update, diagnostics and help. */
@Composable
fun ProfileScreen(
    state: ToolState,
    scope: CoroutineScope,
    onTheme: () -> Unit,
    onReward: () -> Unit,
    onReport: () -> Unit,
    onLogs: () -> Unit,
    onGuide: () -> Unit,
    onGithubApps: () -> Unit,
    onTab: (Int) -> Unit,
) {
    val currentMode by ThemeSettings.mode
    val modeLabel = when (currentMode) {
        ThemeMode.SYSTEM -> "跟随系统"
        ThemeMode.LIGHT -> "方案 A · 焕新版"
        ThemeMode.DARK -> "方案 B · 沉浸版"
        else -> "跟随系统"
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 24.dp),
    ) {
        Label("我的", size = 26.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Label("设置、支持与关于", size = 12.sp, color = Ink.dim)

        Spacer(Modifier.height(20.dp))
        // Author appreciation hero.
        Box(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(listOf(Ink.amber, Ink.amberSoft)),
                    RoundedCornerShape(20.dp),
                )
                .clickable(onClick = onReward)
                .padding(17.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.author_avatar),
                    contentDescription = "作者头像",
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(15.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Label("支持作者", size = 17.sp, weight = FontWeight.SemiBold, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Label("随心赞赏 心意收下了", size = 11.sp, color = Color.White.copy(alpha = 0.9f))
                }
                GlyphIcon(Glyph.Heart, Color.White, 20.dp)
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionTitle("偏好设置")
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth()) {
            Column {
                ProfileRow(Glyph.Theme, Ink.violet, "外观主题", modeLabel, onTheme)
                Divider(Modifier.padding(start = 58.dp))
                ProfileRow(Glyph.Search, Ink.blue, "使用指南", "电视如何开启网络调试", onGuide)
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionTitle("在线更新", "GitHub 最新版本")
        Spacer(Modifier.height(10.dp))
        ProfileUpdateCard(state, scope)

        Spacer(Modifier.height(22.dp))
        SectionTitle("设备与诊断", "只读信息 · 可复制")
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth()) {
            Column {
                ProfileRow(Glyph.Check, Ink.blue, "设备报告", "一键复制留档", onReport)
                Divider(Modifier.padding(start = 58.dp))
                ProfileRow(Glyph.Link, Ink.violet, "运行日志", "最近 120 步操作", onLogs)
                Divider(Modifier.padding(start = 58.dp))
                ProfileRow(Glyph.Git, Ink.amberSoft, "GitHub 应用商城", "本周热度 · 按星排名 · 搜索安装", onGithubApps)
            }
        }

        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Label("乐享电视管家", size = 13.sp, weight = FontWeight.SemiBold, color = Ink.faint)
            Spacer(Modifier.height(4.dp))
            Label("版本 ${BuildConfig.VERSION_NAME} · 用心为电视而生", size = 10.sp, color = Ink.faint)
        }
    }
}

@Composable
private fun ProfileRow(
    glyph: Glyph,
    tint: Color,
    title: String,
    hint: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .background(tint.copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(glyph, tint, 19.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Label(title, size = 13.sp, weight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            Label(hint, size = 10.sp, color = Ink.faint, maxLines = 1)
        }
        GlyphIcon(Glyph.ChevronRight, Ink.faint, 15.dp)
    }
}

/** Self-update card for the profile tab. */
@Composable
private fun ProfileUpdateCard(state: ToolState, scope: CoroutineScope) {
    val u = state.update
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .background(Ink.blue.copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) { GlyphIcon(Glyph.Download, Ink.blue, 19.dp) }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Label("在线更新", size = 13.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Label(
                        if (u == null) "当前版本 ${BuildConfig.VERSION_NAME}" else "发现新版本 ${u.version}",
                        size = 10.sp,
                        color = if (u == null) Ink.faint else Ink.amberSoft,
                    )
                }
                if (u == null) {
                    GhostButton(
                        text = if (state.updateChecking) "检查中…" else "检查",
                        modifier = Modifier.width(72.dp),
                        enabled = !state.updateChecking,
                        onClick = { scope.launch { state.checkUpdate(true) } },
                    )
                }
            }
            u?.let { update ->
                Spacer(Modifier.height(10.dp))
                Label(update.notes, size = 10.sp, color = Ink.dim, lineHeight = 15.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        text = when {
                            state.updateDownloading -> "下载中…"
                            state.updateReady -> "安装"
                            else -> "下载更新"
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !state.updateDownloading,
                        busy = state.updateDownloading,
                        onClick = {
                            if (state.updateReady) state.installUpdate()
                            else scope.launch { state.downloadUpdate() }
                        },
                    )
                    GhostButton("跳过", Modifier.width(72.dp)) { state.skipUpdate() }
                }
            }
            state.updateError?.let { error ->
                Spacer(Modifier.height(8.dp))
                Label(error, size = 9.sp, color = Ink.red, lineHeight = 13.sp)
            }
        }
    }
}
