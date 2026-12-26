package com.lexiang.tv.tool.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.MarketApk
import com.lexiang.tv.tool.core.MarketRank
import com.lexiang.tv.tool.core.MarketRepo
import com.lexiang.tv.tool.core.TaskStage
import com.lexiang.tv.tool.core.ToolState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

private val HOT_WORDS = listOf("桌面", "影视", "直播", "IPTV", "播放器", "清理", "浏览器", "YouTube", "网盘", "遥控器")

/** Full-screen GitHub app market, matching the TV client's weekly / stars / search rankings. */
@Composable
fun MarketPage(
    state: ToolState,
    scope: CoroutineScope,
    onBack: () -> Unit,
) {
    LaunchedEffect(Unit) {
        if (state.marketRepos.isEmpty() && !state.marketLoading) state.loadMarket()
    }
    val apps = state.visibleMarketRepos()
    val installable = state.marketApks.values.count { it != null }

    Column(Modifier.fillMaxSize().background(Ink.bg)) {
        // ---- title bar ----
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .background(Ink.card, RoundedCornerShape(12.dp))
                    .border(1.dp, Ink.line, RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.ChevronLeft, Ink.text, 20.dp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Label("GitHub 应用商城", size = 16.sp, weight = FontWeight.SemiBold)
                Label("本周热度 · 按星排名 · 中文搜索", size = 10.sp, color = Ink.faint)
            }
            Box(
                Modifier
                    .size(38.dp)
                    .background(Ink.card, RoundedCornerShape(12.dp))
                    .border(1.dp, Ink.line, RoundedCornerShape(12.dp))
                    .clickable(enabled = !state.marketLoading) { scope.launch { state.loadMarket(force = true) } },
                contentAlignment = Alignment.Center,
            ) { if (state.marketLoading) Spinner(Ink.amber, 18.dp) else GlyphIcon(Glyph.Refresh, Ink.dim, 18.dp) }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
        ) {
            if (!state.isConnected) {
                Card(Modifier.fillMaxWidth(), corner = 16.dp) {
                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Warning, Ink.amberSoft, 16.dp)
                        Spacer(Modifier.width(9.dp))
                        Label("先连接电视，安装按钮才会生效；榜单和搜索可直接浏览", size = 11.sp, color = Ink.dim)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // ---- ranking switch ----
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(MarketRank.WEEKLY, MarketRank.STARS, MarketRank.SEARCH).forEach { rank ->
                    val selected = state.marketRank == rank
                    Box(
                        Modifier
                            .weight(1f)
                            .height(42.dp)
                            .background(if (selected) Ink.amber else Ink.card, RoundedCornerShape(14.dp))
                            .border(1.dp, if (selected) Ink.amber else Ink.line, RoundedCornerShape(14.dp))
                            .clickable { scope.launch { state.selectMarketRank(rank) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        Label(
                            rank.label,
                            size = 12.sp,
                            weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else Ink.dim,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Label(state.marketRank.hint, size = 10.sp, color = Ink.faint)

            // ---- search ----
            Spacer(Modifier.height(12.dp))
            MarketSearchBox(state, scope)
            if (state.marketRank == MarketRank.SEARCH) {
                Spacer(Modifier.height(9.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    HOT_WORDS.forEach { word ->
                        val active = state.marketQuery == word
                        Box(
                            Modifier
                                .background(if (active) Ink.amber.copy(alpha = 0.18f) else Ink.cardHigh, RoundedCornerShape(50))
                                .border(1.dp, if (active) Ink.amber else Ink.line, RoundedCornerShape(50))
                                .clickable { scope.launch { state.submitMarketQuery(word) } }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Label(word, size = 11.sp, color = if (active) Ink.amber else Ink.dim)
                        }
                    }
                }
            }

            // ---- filter + status ----
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .background(
                            if (state.marketOnlyInstallable) Ink.mint.copy(alpha = 0.14f) else Ink.cardHigh,
                            RoundedCornerShape(50),
                        )
                        .border(1.dp, if (state.marketOnlyInstallable) Ink.mint else Ink.line, RoundedCornerShape(50))
                        .clickable { state.marketOnlyInstallable = !state.marketOnlyInstallable }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CheckDot(state.marketOnlyInstallable, Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Label("仅看可安装", size = 11.sp, color = if (state.marketOnlyInstallable) Ink.mint else Ink.dim)
                }
                Spacer(Modifier.weight(1f))
                Label("榜单 ${state.marketRepos.size} · 可装 $installable", size = 10.sp, color = Ink.faint)
            }
            Spacer(Modifier.height(10.dp))
            Card(Modifier.fillMaxWidth(), corner = 16.dp) {
                Column(Modifier.padding(13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Wifi, Ink.mint, 14.dp)
                        Spacer(Modifier.width(6.dp))
                        Label(
                            "生效线路：${state.marketMirror ?: state.activeMirror ?: "自动探测中"}",
                            size = 11.sp,
                            color = Ink.mint,
                            weight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Label(
                        "「本周热度」取近 7 天有更新的 Android TV 项目，按 Star 与活跃度综合排序；「按星排名」为全时段总星榜。带 APK 的项目一键下载并推送到电视，仅源码项目会标注。",
                        size = 10.sp,
                        color = Ink.faint,
                        lineHeight = 15.sp,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            SectionTitle("应用列表", "${apps.size} 个")
            Spacer(Modifier.height(10.dp))

            when {
                apps.isEmpty() && state.marketLoading -> {
                    Card(Modifier.fillMaxWidth(), corner = 16.dp) {
                        Column(
                            Modifier.fillMaxWidth().padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spinner(Ink.amber, 26.dp)
                            Spacer(Modifier.height(12.dp))
                            Label("正在读取 GitHub 榜单…", size = 12.sp, color = Ink.dim)
                        }
                    }
                }
                apps.isEmpty() -> {
                    Card(Modifier.fillMaxWidth(), corner = 16.dp) {
                        Column(
                            Modifier.fillMaxWidth().padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            GlyphBadge(Glyph.Search, Ink.amber, 42.dp)
                            Spacer(Modifier.height(12.dp))
                            Label(
                                when {
                                    state.marketRank == MarketRank.SEARCH && state.marketQuery.isBlank() ->
                                        "输入关键词，或点上方热词开始搜索"
                                    state.marketOnlyInstallable && state.marketRepos.isNotEmpty() ->
                                        "APK 还在探测中，稍等片刻或关闭「仅看可安装」"
                                    else -> state.marketError ?: "暂无应用"
                                },
                                size = 12.sp,
                                color = Ink.dim,
                            )
                            Spacer(Modifier.height(14.dp))
                            GhostButton("重试", Modifier.width(110.dp)) {
                                scope.launch { state.loadMarket(force = true) }
                            }
                        }
                    }
                }
                else -> {
                    apps.forEach { item ->
                        MarketRepoCard(item, state, scope)
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketSearchBox(state: ToolState, scope: CoroutineScope) {
    val submit = { scope.launch { state.submitMarketQuery(state.marketQuery) } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .height(48.dp)
                .background(Ink.bgSoft, RoundedCornerShape(14.dp))
                .border(1.dp, Ink.line, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (state.marketQuery.isEmpty()) {
                Label("搜应用名 / 关键词，如 桌面、影视", size = 12.sp, color = Ink.faint)
            }
            BasicTextField(
                value = state.marketQuery,
                onValueChange = { state.changeMarketQuery(it) },
                singleLine = true,
                textStyle = TextStyle(color = Ink.text, fontSize = 13.sp),
                cursorBrush = SolidColor(Ink.amber),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .height(48.dp)
                .background(Ink.amber, RoundedCornerShape(14.dp))
                .clickable { submit() }
                .padding(horizontal = 15.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.Search, Color.White, 16.dp)
                Spacer(Modifier.width(5.dp))
                Label("搜索", size = 12.sp, weight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

@Composable
private fun MarketRepoCard(item: MarketRepo, state: ToolState, scope: CoroutineScope) {
    val apk: MarketApk? = state.marketApks[item.repo]
    val probed = item.repo in state.marketApks
    val installable = apk != null
    val running = state.task.stage == TaskStage.Running &&
        state.task.title.startsWith("安装 ${item.label}")
    val context = LocalContext.current

    Card(Modifier.fillMaxWidth(), corner = 18.dp) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = state.marketIcons[item.repo]
                if (icon != null) {
                    Image(
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    GlyphBadge(Glyph.Git, Ink.blue, 42.dp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Label(item.label, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.height(3.dp))
                    Label(item.repo, size = 9.sp, color = Ink.faint, maxLines = 1)
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("★ ${item.starText}", Ink.amber)
                Spacer(Modifier.width(6.dp))
                if (state.marketRank == MarketRank.WEEKLY) {
                    Pill("热度 ${fmtHeat(item.heat)}", Ink.violet)
                } else if (item.daysAgo <= 7) {
                    Pill("本周活跃", Ink.mint)
                }
                if (item.language != null) {
                    Spacer(Modifier.width(6.dp))
                    Label(item.language, size = 10.sp, color = Ink.faint, maxLines = 1)
                }
            }
            Spacer(Modifier.height(8.dp))
            Label(item.desc, size = 11.sp, color = Ink.dim, lineHeight = 15.sp, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            when {
                running -> Label(state.task.detail, size = 10.sp, color = Ink.amberSoft, maxLines = 1)
                installable -> Label(
                    "可安装 APK · ${apk.asset.sizeMb.let { if (it > 0) String.format(Locale.US, "%.1f MB", it) else "TV 版" }} · ${apk.tag}",
                    size = 10.sp,
                    color = Ink.mint,
                    maxLines = 1,
                )
                probed -> Label("暂无可安装 APK（仅源码或发布包不含 APK）", size = 10.sp, color = Ink.faint, maxLines = 1)
                else -> Label("正在检测 APK…", size = 10.sp, color = Ink.faint, maxLines = 1)
            }
            if (running && state.task.progress > 0f) {
                Spacer(Modifier.height(7.dp))
                UsageBar(state.task.progress, Ink.amber, height = 4.dp)
            }
            Spacer(Modifier.height(11.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(
                    text = "GitHub",
                    modifier = Modifier.weight(0.8f),
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${item.repo}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }.onFailure { state.toast = "没有可用的浏览器" }
                    },
                )
                Box(Modifier.weight(1.2f)) {
                    PrimaryButton(
                        text = "安装到电视",
                        enabled = state.isConnected && installable,
                        busy = running,
                        onClick = { scope.launch { state.installMarket(item) } },
                    )
                }
            }
        }
    }
}

private fun fmtHeat(heat: Int): String = when {
    heat >= 1000 -> String.format(Locale.US, "%.1fk", heat / 1000.0)
    else -> heat.toString()
}
