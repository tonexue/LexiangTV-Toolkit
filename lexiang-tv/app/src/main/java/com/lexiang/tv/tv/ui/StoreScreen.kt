package com.lexiang.tv.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tv.core.MarketApk
import com.lexiang.tv.tv.core.MarketCategory
import com.lexiang.tv.tv.core.MarketRank
import com.lexiang.tv.tv.core.MarketRepo
import com.lexiang.tv.tv.core.TvState
import kotlinx.coroutines.delay
import java.util.Locale

private val HOT_WORDS = listOf("桌面", "影视", "直播", "IPTV", "播放器", "清理", "浏览器", "YouTube", "网盘", "遥控器")

/**
 * GitHub app market laid out like a TVBee-style store: a capsule tab bar on top, a Top-3 spotlight
 * row, 16:10 banner tiles with category shelves, and a detail dialog with install / update actions.
 */
@Composable
fun StoreScreen(state: TvState) {
    val firstFocus = remember { FocusRequester() }
    var qrOpen by remember { mutableStateOf(false) }
    var detailRepo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.marketSearchSeq) {
        if (state.marketSearchSeq > 0) qrOpen = false
    }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { firstFocus.requestFocus() }
    }
    LaunchedEffect(state.marketInstalledOnly) {
        if (state.marketInstalledOnly) state.refreshMarketInstalled()
    }
    val apps = state.visibleMarketRepos()
    val installedTab = state.marketInstalledOnly
    val rank = state.marketRank
    val updatable = state.marketInstalled.keys.count { state.marketHasUpdate(it) }

    Column(Modifier.fillMaxSize().padding(horizontal = 26.dp).padding(top = 6.dp, bottom = 12.dp)) {
        // ---- top bar: brand + capsule tabs + quick actions ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphBadge(Glyph.Git, Tv.amber, 38.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Label("应用商城", size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
                Label("GitHub 实时榜单 · 本周热度 / 按星排名 / 搜索 / 已安装", size = 10.sp, color = Tv.dim, maxLines = 1)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                MarketTab("本周热度", !installedTab && rank == MarketRank.WEEKLY, Modifier.focusRequester(firstFocus)) {
                    state.selectMarketRank(MarketRank.WEEKLY)
                }
                MarketTab("按星排名", !installedTab && rank == MarketRank.STARS) { state.selectMarketRank(MarketRank.STARS) }
                MarketTab("搜索", !installedTab && rank == MarketRank.SEARCH) { state.selectMarketRank(MarketRank.SEARCH) }
                MarketTab(
                    if (updatable > 0) "已安装 · 可更新 $updatable" else "已安装",
                    installedTab,
                    accent = if (updatable > 0) Tv.mint else Tv.amber,
                ) { state.selectMarketInstalled() }
            }
            Spacer(Modifier.width(10.dp))
            TvSurface(
                modifier = Modifier.height(36.dp),
                onClick = { state.loadMarket(force = true) },
                shape = RoundedCornerShape(50),
                bgColor = Tv.card,
                borderColor = Tv.line,
                focusedBorder = Tv.amber,
                focusScale = 1.05f,
                contentAlignment = Alignment.Center,
            ) { focused ->
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (state.marketLoading) {
                        Spinner(Tv.amber, 14.dp)
                    } else {
                        GlyphIcon(Glyph.Refresh, if (focused) Tv.amber else Tv.dim, 14.dp)
                    }
                    Spacer(Modifier.width(5.dp))
                    Label("刷新", size = 11.sp, color = if (focused) Tv.text else Tv.dim, maxLines = 1)
                }
            }
            Spacer(Modifier.width(6.dp))
            TvSurface(
                modifier = Modifier.height(36.dp),
                onClick = { state.startMarketInput(); qrOpen = true },
                shape = RoundedCornerShape(50),
                bgColor = Tv.card,
                borderColor = Tv.line,
                focusedBorder = Tv.amber,
                focusScale = 1.05f,
                contentAlignment = Alignment.Center,
            ) { focused ->
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(Glyph.Link, if (focused) Tv.amber else Tv.amberSoft, 14.dp)
                    Spacer(Modifier.width(5.dp))
                    Label("手机输入", size = 11.sp, color = if (focused) Tv.text else Tv.dim, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        // ---- search row or category shelf ----
        if (!installedTab && rank == MarketRank.SEARCH) {
            MarketSearchBox(
                query = state.marketQuery,
                onQuery = { state.marketQuery = it },
                onSearch = { state.submitMarketQuery(it) },
                onQr = { state.startMarketInput(); qrOpen = true },
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                HOT_WORDS.take(8).forEach { word ->
                    MarketChip(word, state.marketQuery == word) { state.submitMarketQuery(word) }
                }
            }
        } else if (!installedTab) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MarketCategory.filters.forEach { cat ->
                        MarketChip(cat.label, state.marketCategory == cat) { state.selectMarketCategory(cat) }
                    }
                }
                Spacer(Modifier.width(8.dp))
                MarketChip("仅看可安装", state.marketOnlyInstallable, accent = Tv.mint) {
                    state.marketOnlyInstallable = !state.marketOnlyInstallable
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.Shield, Tv.mint, 14.dp)
                Spacer(Modifier.width(6.dp))
                Label(
                    "已安装的应用都记在这台电视上，有新版本会标出「可更新」；点卡片可查看详情并更新。",
                    size = 11.sp, color = Tv.dim, maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                Label("共 ${apps.size} 个", size = 11.sp, color = Tv.faint, maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))

        // ---- content: Top-3 spotlight + 16:10 tile grid ----
        val showHero = !installedTab && rank != MarketRank.SEARCH && state.marketCategory == MarketCategory.ALL &&
            apps.size >= 3 && state.marketQuery.isBlank()
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (apps.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphIcon(
                            when {
                                state.marketLoading -> Glyph.Refresh
                                installedTab -> Glyph.Shield
                                else -> Glyph.Search
                            },
                            Tv.amber, 34.dp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Label(
                            when {
                                state.marketLoading -> "正在读取 GitHub 榜单…"
                                installedTab -> "还没有从这里安装过应用；先去「本周热度」或「搜索」挑一个吧"
                                rank == MarketRank.SEARCH && state.marketQuery.isBlank() -> "输入关键词，或用手机扫码输入中文搜索"
                                rank == MarketRank.SEARCH -> state.marketError ?: "没有找到相关项目，换个关键词试试"
                                state.marketError != null -> state.marketError.orEmpty()
                                state.marketCategory != MarketCategory.ALL -> "这个分类下暂时没有应用，换个分类看看"
                                state.marketOnlyInstallable -> "可安装的应用还在探测中，稍等片刻或关闭「仅看可安装」"
                                else -> "暂无应用"
                            },
                            size = 13.sp, color = Tv.dim, align = TextAlign.Center, maxLines = 3,
                            lineHeight = 19.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        if (!state.marketLoading && (installedTab || rank != MarketRank.SEARCH)) {
                            TvButton(
                                if (installedTab) "去看本周热度" else "重试",
                                onClick = {
                                    if (installedTab) state.selectMarketRank(MarketRank.WEEKLY) else state.loadMarket(force = true)
                                },
                                primary = true, glyph = if (installedTab) Glyph.Bolt else Glyph.Refresh, height = 40.dp, fontSize = 12.sp,
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    GridCells.Fixed(3),
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (showHero) {
                        item(key = "hero-title", span = { GridItemSpan(3) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GlyphIcon(Glyph.Spark, Tv.amber, 15.dp)
                                Spacer(Modifier.width(6.dp))
                                Label(
                                    if (rank == MarketRank.WEEKLY) "本周焦点 · Top 3" else "全站星标 · Top 3",
                                    size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1,
                                )
                                Spacer(Modifier.width(8.dp))
                                Label("方向键浏览，点卡片看详情并安装", size = 10.sp, color = Tv.faint, maxLines = 1)
                            }
                        }
                        item(key = "hero-row", span = { GridItemSpan(3) }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                apps.take(3).forEachIndexed { index, item ->
                                    HeroCard(item, index + 1, state, Modifier.weight(1f)) { detailRepo = item.repo }
                                }
                            }
                        }
                        item(key = "grid-title", span = { GridItemSpan(3) }) {
                            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                GlyphIcon(Glyph.Grid, Tv.dim, 14.dp)
                                Spacer(Modifier.width(6.dp))
                                Label(
                                    if (rank == MarketRank.WEEKLY) "本周热度榜 ${apps.size}" else "按星排名 ${apps.size}",
                                    size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1,
                                )
                            }
                        }
                    } else {
                        item(key = "list-title", span = { GridItemSpan(3) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GlyphIcon(Glyph.Grid, Tv.dim, 14.dp)
                                Spacer(Modifier.width(6.dp))
                                Label(
                                    when {
                                        installedTab -> "已安装的应用 ${apps.size}"
                                        rank == MarketRank.SEARCH -> "搜索「${state.marketQuery}」· ${apps.size}"
                                        state.marketCategory != MarketCategory.ALL -> "${state.marketCategory.label} · ${apps.size}"
                                        else -> "应用列表 ${apps.size}"
                                    },
                                    size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1,
                                )
                            }
                        }
                    }
                    items(apps, key = { it.repo }) { item ->
                        MarketTile(item, state, rank) { detailRepo = item.repo }
                    }
                }
            }
        }
    }

    if (qrOpen) {
        MarketQrDialog(state) { qrOpen = false }
    }
    detailRepo?.let { repo ->
        val item = state.marketRepos.firstOrNull { it.repo == repo }
            ?: state.installedMarketRepos().firstOrNull { it.repo == repo }
        if (item != null) {
            MarketDetailDialog(state, item) { detailRepo = null }
        } else {
            detailRepo = null
        }
    }
}

@Composable
private fun MarketTab(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = Tv.amber,
    onClick: () -> Unit,
) {
    TvSurface(
        modifier = modifier.height(36.dp),
        onClick = onClick,
        shape = RoundedCornerShape(50),
        bgColor = if (selected) accent else Tv.card,
        borderColor = if (selected) accent else Tv.line,
        focusedBorder = if (selected) Color.White else accent,
        focusScale = 1.05f,
        contentAlignment = Alignment.Center,
    ) { focused ->
        Label(
            text,
            size = 11.sp,
            weight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else if (focused) Tv.text else Tv.dim,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    }
}

@Composable
private fun MarketChip(
    text: String,
    selected: Boolean,
    accent: Color = Tv.amber,
    onClick: () -> Unit,
) {
    TvSurface(
        modifier = Modifier.height(30.dp),
        onClick = onClick,
        shape = RoundedCornerShape(50),
        bgColor = if (selected) accent.copy(alpha = 0.9f) else Tv.card,
        borderColor = if (selected) accent else Tv.line,
        focusedBorder = if (selected) Color.White else accent,
        focusScale = 1.06f,
        contentAlignment = Alignment.Center,
    ) { focused ->
        Label(
            text,
            size = 10.sp,
            weight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else if (focused) Tv.text else Tv.dim,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

/** Top-3 spotlight card: rank badge, big icon, star count and a one-line pitch. Opens detail on OK. */
@Composable
private fun HeroCard(
    item: MarketRepo,
    rank: Int,
    state: TvState,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val installed = state.isMarketInstalled(item.repo)
    val updatable = state.marketHasUpdate(item.repo)
    val accent = categoryColor(item.category)
    TvSurface(
        modifier = modifier.height(148.dp),
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        brush = Brush.linearGradient(listOf(accent.copy(alpha = 0.32f), Tv.cardHigh, Tv.card)),
        borderColor = Tv.line,
        focusedBorder = Tv.amber,
        focusScale = 1.03f,
        contentAlignment = Alignment.TopStart,
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Label(
                "$rank",
                size = 78.sp,
                weight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.10f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 0.dp),
            )
            Column(Modifier.fillMaxSize().padding(13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Label("$rank", size = 12.sp, weight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                    MarketIcon(state.marketIcons[item.repo], accent, 44.dp)
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Label(item.label, size = 15.sp, weight = FontWeight.Bold, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Pill("★ ${item.starText}", Tv.amber)
                            if (item.language != null) {
                                Spacer(Modifier.width(5.dp))
                                Label(item.language.orEmpty(), size = 9.sp, color = Tv.faint, maxLines = 1)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Label(item.desc, size = 10.sp, color = Tv.dim, maxLines = 2, lineHeight = 14.sp)
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        updatable -> Label("可更新 → ${state.marketApks[item.repo]?.tag.orEmpty()}", size = 10.sp, color = Tv.mint, weight = FontWeight.SemiBold, maxLines = 1)
                        installed -> Label("已安装", size = 10.sp, color = Tv.mint, weight = FontWeight.SemiBold, maxLines = 1)
                        state.marketApks[item.repo] != null -> Label("可安装 · ${apkSizeText(state.marketApks[item.repo])}", size = 10.sp, color = Tv.amberSoft, maxLines = 1)
                        item.repo in state.marketApks -> Label("暂无可安装 APK", size = 10.sp, color = Tv.faint, maxLines = 1)
                        else -> Label("正在检测 APK…", size = 10.sp, color = Tv.faint, maxLines = 1)
                    }
                    Spacer(Modifier.weight(1f))
                    Label("详情 ›", size = 10.sp, color = Tv.faint, maxLines = 1)
                }
            }
        }
    }
}

/** 16:10-ish banner tile (TVBee style) with category tint, status line and progress bar. */
@Composable
private fun MarketTile(
    item: MarketRepo,
    state: TvState,
    rank: MarketRank,
    onClick: () -> Unit,
) {
    val apk: MarketApk? = state.marketApks[item.repo]
    val probed = item.repo in state.marketApks
    val st = state.marketStates[item.repo]
    val working = st?.working == true
    val installed = state.isMarketInstalled(item.repo)
    val updatable = state.marketHasUpdate(item.repo)
    val accent = categoryColor(item.category)
    val index = state.marketRepos.indexOfFirst { it.repo == item.repo }

    TvSurface(
        modifier = Modifier.fillMaxWidth().height(142.dp),
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        brush = Brush.linearGradient(listOf(accent.copy(alpha = 0.20f), Tv.cardHigh, Tv.card)),
        borderColor = if (updatable) Tv.mint.copy(alpha = 0.55f) else Tv.line,
        focusedBorder = Tv.amber,
        focusScale = 1.045f,
        contentAlignment = Alignment.TopStart,
    ) { _ ->
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MarketIcon(state.marketIcons[item.repo], accent, 38.dp)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (rank != MarketRank.SEARCH && index >= 0 && state.marketCategory == MarketCategory.ALL && !state.marketInstalledOnly) {
                            Label("${index + 1}. ", size = 12.sp, weight = FontWeight.Bold, color = accent, maxLines = 1)
                        }
                        Label(item.label, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label("★ ${item.starText}", size = 9.sp, color = Tv.amber, maxLines = 1)
                        Spacer(Modifier.width(6.dp))
                        if (rank == MarketRank.WEEKLY && item.heat > 0 && !state.marketInstalledOnly) {
                            Label("热度 ${fmtHeat(item.heat)}", size = 9.sp, color = Tv.violet, maxLines = 1)
                            Spacer(Modifier.width(6.dp))
                        } else if (item.daysAgo <= 7 && !state.marketInstalledOnly) {
                            Label("本周活跃", size = 9.sp, color = Tv.mint, maxLines = 1)
                            Spacer(Modifier.width(6.dp))
                        }
                        if (item.language != null) {
                            Label(item.language.orEmpty(), size = 9.sp, color = Tv.faint, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Label(item.desc, size = 10.sp, color = Tv.dim, maxLines = 2, lineHeight = 13.sp)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    working -> Label(st?.detail.orEmpty(), size = 9.sp, color = Tv.amberSoft, maxLines = 1, modifier = Modifier.weight(1f))
                    st?.failed == true -> Label(st.detail, size = 9.sp, color = Tv.red, maxLines = 1, modifier = Modifier.weight(1f))
                    updatable -> Label("可更新 → ${apk?.tag.orEmpty()}", size = 9.sp, color = Tv.mint, weight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
                    installed -> Label("已安装${state.marketInstalled[item.repo]?.tag?.let { " · $it" }.orEmpty()}", size = 9.sp, color = Tv.mint, maxLines = 1, modifier = Modifier.weight(1f))
                    apk != null -> Label("可安装 · ${apkSizeText(apk)} · ${apk.tag}", size = 9.sp, color = Tv.amberSoft, maxLines = 1, modifier = Modifier.weight(1f))
                    probed -> Label("暂无可安装 APK（仅源码）", size = 9.sp, color = Tv.faint, maxLines = 1, modifier = Modifier.weight(1f))
                    else -> Label("正在检测 APK…", size = 9.sp, color = Tv.faint, maxLines = 1, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.width(6.dp))
                Label("详情 ›", size = 9.sp, color = if (updatable) Tv.mint else Tv.faint, maxLines = 1)
            }
            if (working && (st?.progress ?: 0f) > 0f) {
                Spacer(Modifier.height(4.dp))
                UsageBar(st?.progress ?: 0f, Tv.amber, height = 3.dp)
            }
        }
    }
}

@Composable
private fun MarketDetailDialog(state: TvState, item: MarketRepo, onDismiss: () -> Unit) {
    val apk = state.marketApks[item.repo]
    val probed = item.repo in state.marketApks
    val st = state.marketStates[item.repo]
    val working = st?.working == true
    val installed = state.isMarketInstalled(item.repo)
    val updatable = state.marketHasUpdate(item.repo)
    val accent = categoryColor(item.category)
    val actionFocus = remember { FocusRequester() }
    LaunchedEffect(item.repo) {
        delay(140)
        runCatching { actionFocus.requestFocus() }
    }
    val actionText = when {
        working -> "处理中…"
        apk == null && probed -> "暂无可安装 APK"
        updatable -> "更新到 ${apk?.tag.orEmpty()}"
        installed -> "重新安装"
        else -> "安装到电视"
    }
    val actionEnabled = !working && (apk != null || !probed)

    TvDialog(onDismiss, width = 720.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MarketIcon(state.marketIcons[item.repo], accent, 68.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Label(item.label, size = 22.sp, weight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                Label("${item.repo} · ${item.category.label}", size = 11.sp, color = Tv.faint, maxLines = 1)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill("★ ${item.starText}", Tv.amber)
                    Pill("Fork ${item.forkText}", Tv.blue)
                    if (item.language != null) Pill(item.language.orEmpty(), Tv.violet)
                    if (item.license != null) Pill(item.license.orEmpty(), Tv.mint)
                    Pill(item.updatedText, if (item.daysAgo <= 7) Tv.mint else Tv.dim)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Label(item.desc, size = 13.sp, color = Tv.dim, lineHeight = 19.sp, maxLines = 5)
        if (item.topics.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                item.topics.take(5).forEach { topic -> Pill("#$topic", Tv.faint) }
            }
        }
        Spacer(Modifier.height(12.dp))
        TvCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(13.dp)) {
                when {
                    apk != null -> {
                        Label(
                            "可安装版本：${apk.tag} · ${apkSizeText(apk)} · ${apk.asset.name}",
                            size = 12.sp, color = Tv.text, weight = FontWeight.SemiBold, maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                        Label(
                            when {
                                updatable -> "已安装 ${state.marketInstalled[item.repo]?.tag.orEmpty()}，可更新到 ${apk.tag}"
                                installed -> "已在电视上安装（${state.marketInstalled[item.repo]?.tag.orEmpty()}），可重新安装"
                                else -> "已按电视芯片架构挑选合适的 APK，下载后自动打开系统安装器"
                            },
                            size = 11.sp, color = if (updatable) Tv.mint else Tv.dim, maxLines = 2,
                        )
                    }
                    probed -> Label("暂无可安装 APK（最近 ${com.lexiang.tv.tv.core.Github.HISTORY_LIMIT} 个版本不含 APK，仅源码）", size = 12.sp, color = Tv.faint, maxLines = 2)
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spinner(Tv.amber, 14.dp)
                            Spacer(Modifier.width(8.dp))
                            Label("正在检测可安装版本…", size = 12.sp, color = Tv.dim, maxLines = 1)
                        }
                    }
                }
                if (st != null && st.detail.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Label(
                        st.detail,
                        size = 11.sp,
                        color = when {
                            st.failed -> Tv.red
                            st.done -> Tv.mint
                            else -> Tv.amberSoft
                        },
                        maxLines = 2, lineHeight = 16.sp,
                    )
                }
                if (working && (st?.progress ?: 0f) > 0f) {
                    Spacer(Modifier.height(8.dp))
                    UsageBar(st?.progress ?: 0f, Tv.amber, height = 4.dp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TvButton(
                text = actionText,
                onClick = { state.installMarket(item) },
                modifier = Modifier.weight(1f).focusRequester(actionFocus),
                primary = actionEnabled,
                enabled = actionEnabled || working,
                glyph = if (working) null else Glyph.Download,
                height = 46.dp,
                fontSize = 13.sp,
                busy = working,
            )
            TvButton(
                text = "关闭",
                onClick = onDismiss,
                modifier = Modifier.width(110.dp),
                primary = false,
                height = 46.dp,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun MarketSearchBox(
    query: String,
    onQuery: (String) -> Unit,
    onSearch: (String) -> Unit,
    onQr: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val submit = { onSearch(query) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .weight(1f)
                .height(40.dp)
                .onFocusChanged { focused = it.isFocused }
                .focusable()
                .onKeyEvent { event ->
                    // Let D-pad up/down leave the field so focus can move to the chips below.
                    if (event.type == KeyEventType.KeyDown && (event.key == Key.DirectionUp || event.key == Key.DirectionDown)) {
                        return@onKeyEvent false
                    }
                    if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.DirectionCenter)) {
                        submit()
                        return@onKeyEvent true
                    }
                    false
                }
                .clip(RoundedCornerShape(12.dp))
                .background(Tv.cardHigh)
                .border(if (focused) 2.dp else 1.dp, if (focused) Tv.amber else Tv.line, RoundedCornerShape(12.dp))
                .padding(horizontal = 11.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) Label("搜应用名 / 关键词，如 桌面、影视、直播", size = 11.sp, color = Tv.faint, maxLines = 1)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = Tv.text, fontSize = 13.sp),
                cursorBrush = SolidColor(Tv.amber),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        TvSurface(
            modifier = Modifier.size(40.dp),
            onClick = submit,
            shape = RoundedCornerShape(12.dp),
            bgColor = Tv.amber,
            borderColor = Tv.amber,
            focusedBorder = Color.White,
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(Glyph.Search, Color.White, 18.dp) }
        TvSurface(
            modifier = Modifier.size(40.dp),
            onClick = onQr,
            shape = RoundedCornerShape(12.dp),
            bgColor = Tv.cardHigh,
            borderColor = Tv.line,
            focusedBorder = Tv.amber,
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(Glyph.Link, Tv.amberSoft, 18.dp) }
    }
}

@Composable
private fun MarketQrDialog(state: TvState, onDismiss: () -> Unit) {
    TvDialog(onDismiss, width = 560.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphBadge(Glyph.Search, Tv.amber, 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Label("手机输入中文搜索", size = 17.sp, weight = FontWeight.Bold)
                Label("用手机扫码，输入关键词后电视立即搜索", size = 11.sp, color = Tv.dim)
            }
        }
        Spacer(Modifier.height(16.dp))
        val qr = state.marketInputQr
        if (qr != null) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(qr, contentDescription = null, modifier = Modifier.size(230.dp).clip(RoundedCornerShape(14.dp)).background(Color.White))
            }
            Spacer(Modifier.height(12.dp))
            Label(state.marketInputUrl.orEmpty(), size = 12.sp, color = Tv.amberSoft, align = TextAlign.Center, maxLines = 2)
        } else {
            Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                Label("正在生成二维码…", size = 13.sp, color = Tv.dim)
            }
        }
        Spacer(Modifier.height(12.dp))
        Label("支持中文关键词，例如「桌面」「影视」「直播」「IPTV」。发送后电视会自动切到搜索结果，并标出能直接安装到电视的 APK 应用。", size = 11.sp, color = Tv.faint, lineHeight = 16.sp)
        Spacer(Modifier.height(16.dp))
        TvButton("完成", onDismiss, modifier = Modifier.fillMaxWidth(), primary = true, height = 44.dp, fontSize = 13.sp)
    }
}

@Composable
private fun MarketIcon(icon: ImageBitmap?, tint: Color, size: Dp) {
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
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
    else -> Tv.amber
}

private fun fmtHeat(heat: Int): String = when {
    heat >= 1000 -> String.format(Locale.US, "%.1fk", heat / 1000.0)
    else -> heat.toString()
}
