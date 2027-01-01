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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.MarketApk
import com.lexiang.tv.tool.core.MarketCategory
import com.lexiang.tv.tool.core.MarketRank
import com.lexiang.tv.tool.core.MarketRepo
import com.lexiang.tv.tool.core.TaskStage
import com.lexiang.tv.tool.core.ToolState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

private val HOT_WORDS = listOf("桌面", "影视", "直播", "IPTV", "播放器", "清理", "浏览器", "YouTube", "网盘", "遥控器")

/**
 * Full-screen GitHub app market, laid out like a TVBee-style store: capsule tabs, a Top-3
 * spotlight, two-column 16:10 tiles with category shelves, an installed/update shelf and a
 * detail sheet with install / update actions.
 */
@Composable
fun MarketPage(
    state: ToolState,
    scope: CoroutineScope,
    onBack: () -> Unit,
) {
    var detailRepo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (state.marketRepos.isEmpty() && !state.marketLoading) state.loadMarket()
        state.refreshMarketInstalled()
    }
    val apps = state.visibleMarketRepos()
    val installedTab = state.marketInstalledOnly
    val rank = state.marketRank
    val updatable = state.marketInstalled.keys.count { state.marketHasUpdate(it) }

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
                Label("应用商城", size = 17.sp, weight = FontWeight.SemiBold)
                Label("GitHub 实时榜单 · 本周热度 / 按星排名 / 搜索 / 已安装", size = 10.sp, color = Ink.faint, maxLines = 1)
            }
            Box(
                Modifier
                    .size(38.dp)
                    .background(Ink.card, RoundedCornerShape(12.dp))
                    .border(1.dp, Ink.line, RoundedCornerShape(12.dp))
                    .clickable(enabled = !state.marketLoading) {
                        scope.launch {
                            state.loadMarket(force = true)
                            state.refreshMarketInstalled()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { if (state.marketLoading) Spinner(Ink.amber, 18.dp) else GlyphIcon(Glyph.Refresh, Ink.dim, 18.dp) }
        }

        // ---- capsule tabs ----
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MarketTab("本周热度", !installedTab && rank == MarketRank.WEEKLY, Ink.amber) {
                scope.launch { state.selectMarketRank(MarketRank.WEEKLY) }
            }
            MarketTab("按星排名", !installedTab && rank == MarketRank.STARS, Ink.amber) {
                scope.launch { state.selectMarketRank(MarketRank.STARS) }
            }
            MarketTab("搜索", !installedTab && rank == MarketRank.SEARCH, Ink.amber) {
                scope.launch { state.selectMarketRank(MarketRank.SEARCH) }
            }
            MarketTab(
                if (updatable > 0) "已安装 · 可更新 $updatable" else "已安装",
                installedTab,
                if (updatable > 0) Ink.mint else Ink.amber,
            ) {
                scope.launch { state.selectMarketInstalled() }
            }
        }
        Spacer(Modifier.height(10.dp))

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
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
                Spacer(Modifier.height(10.dp))
            }

            when {
                installedTab -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Shield, Ink.mint, 14.dp)
                        Spacer(Modifier.width(6.dp))
                        Label(
                            "已安装记录保存在本机；有新版本会标「可更新」，点卡片即可更新。",
                            size = 11.sp, color = Ink.dim,
                        )
                    }
                }
                rank == MarketRank.SEARCH -> {
                    MarketSearchBox(state, scope)
                    Spacer(Modifier.height(9.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        HOT_WORDS.forEach { word ->
                            MarketChip(word, state.marketQuery == word) {
                                scope.launch { state.submitMarketQuery(word) }
                            }
                        }
                    }
                }
                else -> {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        MarketCategory.filters.forEach { cat ->
                            MarketChip(cat.label, state.marketCategory == cat) {
                                state.selectMarketCategory(cat)
                            }
                        }
                        MarketChip("仅看可安装", state.marketOnlyInstallable, accent = Ink.mint) {
                            state.marketOnlyInstallable = !state.marketOnlyInstallable
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            if (apps.isEmpty()) {
                Card(Modifier.fillMaxWidth(), corner = 18.dp) {
                    Column(
                        Modifier.fillMaxWidth().padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when {
                            state.marketLoading -> Spinner(Ink.amber, 26.dp)
                            else -> GlyphBadge(
                                if (installedTab) Glyph.Shield else Glyph.Search,
                                Ink.amber, 42.dp,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Label(
                            when {
                                state.marketLoading -> "正在读取 GitHub 榜单…"
                                installedTab -> "还没有从这里安装过应用\u3000先去「本周热度」或「搜索」挑一个吧"
                                rank == MarketRank.SEARCH && state.marketQuery.isBlank() -> "输入关键词，或点上方热词开始搜索"
                                rank == MarketRank.SEARCH -> state.marketError ?: "没有找到相关项目，换个关键词试试"
                                state.marketError != null -> state.marketError.orEmpty()
                                state.marketOnlyInstallable -> "可安装的应用还在探测中，稍等片刻或关闭「仅看可安装」"
                                state.marketCategory != MarketCategory.ALL -> "这个分类下暂时没有应用，换个分类看看"
                                else -> "暂无应用"
                            },
                            size = 12.sp, color = Ink.dim, align = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 18.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        if (!state.marketLoading) {
                            GhostButton(
                                if (installedTab) "去看本周热度" else "重试",
                                Modifier.width(130.dp),
                            ) {
                                scope.launch {
                                    if (installedTab) state.selectMarketRank(MarketRank.WEEKLY) else state.loadMarket(force = true)
                                }
                            }
                        }
                    }
                }
            } else {
                val showHero = !installedTab && rank != MarketRank.SEARCH &&
                    state.marketCategory == MarketCategory.ALL && apps.size >= 3
                if (showHero) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Spark, Ink.amber, 15.dp)
                        Spacer(Modifier.width(6.dp))
                        Label(
                            if (rank == MarketRank.WEEKLY) "本周焦点 · Top 3" else "全站星标 · Top 3",
                            size = 13.sp, weight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(8.dp))
                        Label("点卡片查看详情并安装", size = 10.sp, color = Ink.faint)
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        apps.take(3).forEachIndexed { i, item ->
                            HeroCard(item, i + 1, state, scope) { detailRepo = item.repo }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                SectionTitle(
                    when {
                        installedTab -> "已安装的应用"
                        rank == MarketRank.SEARCH -> "搜索「${state.marketQuery}」"
                        state.marketCategory != MarketCategory.ALL -> state.marketCategory.label
                        rank == MarketRank.WEEKLY -> "本周热度"
                        else -> "按星排名"
                    },
                    "${apps.size} 个",
                )
                Spacer(Modifier.height(9.dp))
                apps.chunked(2).forEach { rowApps ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowApps.forEach { item ->
                            MarketTile(item, Modifier.weight(1f), state, scope, rank) { detailRepo = item.repo }
                        }
                        if (rowApps.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }

    detailRepo?.let { repo ->
        val item = state.findMarketRepo(repo)
        if (item != null) {
            MarketDetailSheet(state, item, scope) { detailRepo = null }
        } else {
            detailRepo = null
        }
    }
}

@Composable
private fun MarketTab(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .height(38.dp)
            .background(if (selected) accent else Ink.card, RoundedCornerShape(50))
            .border(1.dp, if (selected) accent else Ink.line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(
            text,
            size = 12.sp,
            weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else Ink.dim,
            maxLines = 1,
        )
    }
}

@Composable
private fun MarketChip(
    text: String,
    selected: Boolean,
    accent: Color = Ink.amber,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .background(if (selected) accent.copy(alpha = 0.20f) else Ink.cardHigh, RoundedCornerShape(50))
            .border(1.dp, if (selected) accent else Ink.line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Label(text, size = 11.sp, color = if (selected) accent else Ink.dim, weight = if (selected) FontWeight.Medium else FontWeight.Normal)
    }
}

@Composable
private fun MarketSearchBox(state: ToolState, scope: CoroutineScope) {
    val submit = { scope.launch { state.submitMarketQuery(state.marketQuery) } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .height(46.dp)
                .background(Ink.bgSoft, RoundedCornerShape(14.dp))
                .border(1.dp, Ink.line, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (state.marketQuery.isEmpty()) {
                Label("搜应用名 / 关键词，如 桌面、影视、直播", size = 12.sp, color = Ink.faint)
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
                .height(46.dp)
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

/** Top-3 spotlight card, 16:10-ish, horizontally scrollable on the phone. */
@Composable
private fun HeroCard(
    item: MarketRepo,
    rank: Int,
    state: ToolState,
    scope: CoroutineScope,
    onClick: () -> Unit,
) {
    val installed = state.isMarketInstalled(item.repo)
    val updatable = state.marketHasUpdate(item.repo)
    val accent = categoryColor(item.category)
    Column(
        Modifier
            .width(236.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.30f), Ink.cardHigh, Ink.card)))
            .border(1.dp, if (updatable) Ink.mint.copy(alpha = 0.5f) else Ink.line, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(24.dp).clip(RoundedCornerShape(50)).background(accent),
                contentAlignment = Alignment.Center,
            ) { Label("$rank", size = 11.sp, weight = FontWeight.Bold, color = Color.White) }
            Spacer(Modifier.width(8.dp))
            MarketIcon(state.marketIcons[item.repo], accent, 42.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Label(item.label, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                Label("★ ${item.starText}", size = 10.sp, color = Ink.amber, maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        Label(item.desc, size = 10.sp, color = Ink.dim, lineHeight = 14.sp, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        Label(
            when {
                updatable -> "可更新 → ${state.marketApks[item.repo]?.tag.orEmpty()}"
                installed -> "已安装"
                state.marketApks[item.repo] != null -> "可安装 · ${apkSizeText(state.marketApks[item.repo])}"
                item.repo in state.marketApks -> "暂无可安装 APK"
                else -> "正在检测 APK…"
            },
            size = 10.sp,
            weight = FontWeight.Medium,
            color = when {
                updatable || installed -> Ink.mint
                state.marketApks[item.repo] != null -> Ink.amberSoft
                else -> Ink.faint
            },
            maxLines = 1,
        )
    }
}

/** 16:10 banner tile with category tint, status line, progress bar and 已安装 / 可更新 badge. */
@Composable
private fun MarketTile(
    item: MarketRepo,
    modifier: Modifier = Modifier,
    state: ToolState,
    scope: CoroutineScope,
    rank: MarketRank,
    onClick: () -> Unit,
) {
    val apk: MarketApk? = state.marketApks[item.repo]
    val probed = item.repo in state.marketApks
    val installed = state.isMarketInstalled(item.repo)
    val updatable = state.marketHasUpdate(item.repo)
    val running = state.task.stage == TaskStage.Running && state.task.title.startsWith("安装 ${item.label}")
    val accent = categoryColor(item.category)
    val index = state.marketRepos.indexOfFirst { it.repo == item.repo }

    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.20f), Ink.cardHigh, Ink.card)))
            .border(1.dp, if (updatable) Ink.mint.copy(alpha = 0.55f) else Ink.line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MarketIcon(state.marketIcons[item.repo], accent, 38.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (rank != MarketRank.SEARCH && index >= 0 && state.marketCategory == MarketCategory.ALL && !state.marketInstalledOnly) {
                        Label("${index + 1}. ", size = 11.sp, weight = FontWeight.Bold, color = accent, maxLines = 1)
                    }
                    Label(item.label, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label("★ ${item.starText}", size = 9.sp, color = Ink.amber, maxLines = 1)
                    if (rank == MarketRank.WEEKLY && item.heat > 0 && !state.marketInstalledOnly) {
                        Spacer(Modifier.width(5.dp))
                        Label("热度 ${fmtHeat(item.heat)}", size = 9.sp, color = Ink.violet, maxLines = 1)
                    }
                    if (item.language != null) {
                        Spacer(Modifier.width(5.dp))
                        Label(item.language.orEmpty(), size = 9.sp, color = Ink.faint, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Label(item.desc, size = 10.sp, color = Ink.dim, lineHeight = 14.sp, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        Label(
            when {
                running -> state.task.detail
                updatable -> "可更新 → ${apk?.tag.orEmpty()}"
                installed -> "已安装${state.marketInstalled[item.repo]?.tag?.let { " · $it" }.orEmpty()}"
                apk != null -> "可安装 · ${apkSizeText(apk)} · ${apk.tag}"
                probed -> "暂无可安装 APK（仅源码）"
                else -> "正在检测 APK…"
            },
            size = 10.sp,
            weight = if (running || updatable || installed) FontWeight.Medium else FontWeight.Normal,
            color = when {
                running -> Ink.amberSoft
                updatable || installed -> Ink.mint
                apk != null -> Ink.amberSoft
                else -> Ink.faint
            },
            maxLines = 1,
        )
        if (running && state.task.progress > 0f) {
            Spacer(Modifier.height(6.dp))
            UsageBar(state.task.progress, Ink.amber, height = 4.dp)
        }
    }
}

@Composable
private fun MarketDetailSheet(
    state: ToolState,
    item: MarketRepo,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val apk = state.marketApks[item.repo]
    val probed = item.repo in state.marketApks
    val installed = state.isMarketInstalled(item.repo)
    val updatable = state.marketHasUpdate(item.repo)
    val running = state.task.stage == TaskStage.Running && state.task.title.startsWith("安装 ${item.label}")
    val accent = categoryColor(item.category)
    val actionText = when {
        running -> "处理中…"
        apk == null && probed -> "暂无可安装 APK"
        updatable -> "更新到 ${apk?.tag.orEmpty()}"
        installed -> "重新安装到电视"
        else -> "安装到电视"
    }
    val actionEnabled = !running && (apk != null || !probed) && state.isConnected

    Sheet(onDismiss = onDismiss) {
        SheetHeader(title = item.label, subtitle = item.repo, onClose = onDismiss)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MarketIcon(state.marketIcons[item.repo], accent, 62.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Label(item.label, size = 19.sp, weight = FontWeight.Bold, maxLines = 1)
                    Spacer(Modifier.height(3.dp))
                    Label("${item.category.label} · ${item.updatedText}", size = 10.sp, color = Ink.faint, maxLines = 1)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Pill("★ ${item.starText}", Ink.amber)
                Pill("Fork ${item.forkText}", Ink.blue)
                if (item.language != null) Pill(item.language.orEmpty(), Ink.violet)
                if (item.license != null) Pill(item.license.orEmpty(), Ink.mint)
                if (item.openIssues > 0) Pill("Issue ${item.openIssues}", Ink.dim)
            }
            Spacer(Modifier.height(12.dp))
            Label(item.desc, size = 12.sp, color = Ink.dim, lineHeight = 18.sp)
            if (item.topics.isNotEmpty()) {
                Spacer(Modifier.height(9.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item.topics.take(8).forEach { topic -> Pill("#$topic", Ink.faint) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Card(Modifier.fillMaxWidth(), corner = 16.dp) {
                Column(Modifier.padding(13.dp)) {
                    when {
                        apk != null -> {
                            Label(
                                "可安装版本：${apk.tag} · ${apkSizeText(apk)} · ${apk.asset.name}",
                                size = 12.sp, weight = FontWeight.Medium, maxLines = 2, lineHeight = 17.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Label(
                                when {
                                    updatable -> "已安装 ${state.marketInstalled[item.repo]?.tag.orEmpty()}，可更新到 ${apk.tag}"
                                    installed -> "已在电视上安装（${state.marketInstalled[item.repo]?.tag.orEmpty()}），可重新安装"
                                    else -> "已按电视芯片架构挑选合适的 APK，下载后推送并自动安装"
                                },
                                size = 11.sp, color = if (updatable) Ink.mint else Ink.dim, lineHeight = 16.sp,
                            )
                        }
                        probed -> Label("暂无可安装 APK（最近版本不含 APK，仅源码项目）", size = 12.sp, color = Ink.faint)
                        else -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Spinner(Ink.amber, 14.dp)
                            Spacer(Modifier.width(8.dp))
                            Label("正在检测可安装版本…", size = 12.sp, color = Ink.dim)
                        }
                    }
                    if (running && state.task.detail.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Label(state.task.detail, size = 11.sp, color = Ink.amberSoft, lineHeight = 16.sp)
                    }
                    if (running && state.task.progress > 0f) {
                        Spacer(Modifier.height(8.dp))
                        UsageBar(state.task.progress, Ink.amber, height = 5.dp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(
                    text = "GitHub",
                    modifier = Modifier.weight(0.7f),
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${item.repo}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }.onFailure { state.toast = "没有可用的浏览器" }
                    },
                )
                Box(Modifier.weight(1.3f)) {
                    PrimaryButton(
                        text = actionText,
                        enabled = actionEnabled,
                        busy = running,
                        onClick = { scope.launch { state.installMarket(item) } },
                    )
                }
            }
            if (!state.isConnected) {
                Spacer(Modifier.height(8.dp))
                Label("请先在首页连接电视，连接后即可一键安装到电视。", size = 10.sp, color = Ink.amberSoft)
            }
        }
    }
}

@Composable
private fun MarketIcon(icon: ImageBitmap?, tint: Color, size: androidx.compose.ui.unit.Dp) {
    if (icon != null) {
        Image(
            icon,
            contentDescription = null,
            modifier = Modifier.size(size).clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(Glyph.Git, tint, size * 0.5f) }
    }
}

private fun apkSizeText(apk: MarketApk?): String {
    val mb = apk?.asset?.sizeMb ?: 0.0
    return if (mb > 0) String.format(Locale.US, "%.1f MB", mb) else "TV 版"
}

private fun categoryColor(category: MarketCategory): Color = when (category) {
    MarketCategory.LAUNCHER -> Color(0xFF5CB8FF)
    MarketCategory.LIVE -> Color(0xFFFF8A65)
    MarketCategory.PLAYER -> Color(0xFFA78BFA)
    MarketCategory.VIDEO -> Color(0xFF3DDC97)
    MarketCategory.GAME -> Color(0xFFFFD166)
    MarketCategory.TOOL -> Color(0xFF6FA8FF)
    else -> Color(0xFFFFA94D)
}

private fun fmtHeat(heat: Int): String = when {
    heat >= 1000 -> String.format(Locale.US, "%.1fk", heat / 1000.0)
    else -> heat.toString()
}
