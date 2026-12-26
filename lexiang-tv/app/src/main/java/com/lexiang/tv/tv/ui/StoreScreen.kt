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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tv.core.MarketApk
import com.lexiang.tv.tv.core.MarketRank
import com.lexiang.tv.tv.core.MarketRepo
import com.lexiang.tv.tv.core.TvState
import kotlinx.coroutines.delay
import java.util.Locale

private val HOT_WORDS = listOf("桌面", "影视", "直播", "IPTV", "播放器", "清理", "浏览器", "YouTube", "网盘", "遥控器")

@Composable
fun StoreScreen(state: TvState) {
    val firstFocus = remember { FocusRequester() }
    var qrOpen by remember { mutableStateOf(false) }
    LaunchedEffect(state.marketSearchSeq) {
        if (state.marketSearchSeq > 0) qrOpen = false
    }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { firstFocus.requestFocus() }
    }
    val apps = state.visibleMarketRepos()

    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp)
            .padding(top = 6.dp, bottom = 16.dp),
    ) {
        // ---- left: ranking switch, search, mirror status ----
        Column(Modifier.width(292.dp).fillMaxHeight()) {
            TvCard(Modifier.fillMaxWidth().height(132.dp)) {
                Column(Modifier.fillMaxSize().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphBadge(Glyph.Git, Tv.amber, 36.dp)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Label("GitHub 应用商城", size = 14.sp, weight = FontWeight.Bold, maxLines = 1)
                            Label("本周热度 · 按星排名 · 中文搜索", size = 10.sp, color = Tv.amberSoft, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Label(
                        "实时读取 GitHub 的 Android TV 开源项目，自动检测带 APK、能装到电视的版本；多通道竞速下载，遥控器确认即可安装。",
                        size = 10.sp, color = Tv.dim, lineHeight = 14.sp, maxLines = 3,
                    )
                }
            }
            Spacer(Modifier.height(11.dp))
            SectionTitle("榜单", "实时 GitHub 数据")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val ranks = listOf(MarketRank.WEEKLY, MarketRank.STARS, MarketRank.SEARCH)
                ranks.forEachIndexed { i, rank ->
                    val selected = state.marketRank == rank
                    TvSurface(
                        modifier = Modifier.weight(1f).height(36.dp)
                            .then(if (i == 0) Modifier.focusRequester(firstFocus) else Modifier),
                        onClick = { state.selectMarketRank(rank) },
                        shape = RoundedCornerShape(50),
                        bgColor = if (selected) Tv.amber else Tv.card,
                        borderColor = if (selected) Tv.amber else Tv.line,
                        focusedBorder = if (selected) Color.White else Tv.amber,
                        focusScale = 1.05f,
                        contentAlignment = Alignment.Center,
                    ) { focused ->
                        Label(
                            rank.label,
                            size = 11.sp,
                            weight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else if (focused) Tv.text else Tv.dim,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionTitle("搜索", "遥控输入或手机扫码")
            Spacer(Modifier.height(8.dp))
            MarketSearchBox(
                query = state.marketQuery,
                onQuery = { state.marketQuery = it },
                onSearch = { state.submitMarketQuery(it) },
                onQr = {
                    state.startMarketInput()
                    qrOpen = true
                },
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                FilterChip("仅看可安装", state.marketOnlyInstallable, Modifier.weight(1f)) {
                    state.marketOnlyInstallable = !state.marketOnlyInstallable
                }
                FilterChip("刷新榜单", false, Modifier.weight(1f)) {
                    state.loadMarket(force = true)
                }
            }
            Spacer(Modifier.height(10.dp))
            TvCard(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxSize().padding(15.dp)) {
                    SectionTitle("下载线路", "自动切换代理")
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Wifi, Tv.mint, 16.dp)
                        Spacer(Modifier.width(6.dp))
                        Label("当前生效：${state.marketMirror ?: state.storeMirror ?: "自动探测中"}", size = 12.sp, color = Tv.mint, weight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Spacer(Modifier.height(8.dp))
                    Label("榜单 ${state.marketRepos.size} 个 · 已探测 APK ${state.marketApks.size} 个", size = 11.sp, color = Tv.dim, maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Tv.line))
                    Spacer(Modifier.height(8.dp))
                    Label(
                        "「本周热度」取近 7 天有更新的 Android TV 项目，按 Star 与更新活跃度综合排序；「按星排名」为全时段总星榜。带 APK 的项目可直接装到电视，仅源码项目会标注。",
                        size = 10.sp, color = Tv.faint, lineHeight = 15.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    TvButton(
                        "手机输入中文搜索",
                        onClick = { state.startMarketInput(); qrOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                        primary = false,
                        glyph = Glyph.Search,
                        height = 42.dp,
                        fontSize = 12.sp,
                    )
                }
            }
        }
        Spacer(Modifier.width(16.dp))

        // ---- right: market list ----
        Column(Modifier.weight(1f).fillMaxHeight()) {
            val rank = state.marketRank
            SectionTitle(
                when (rank) {
                    MarketRank.WEEKLY -> "本周热度 ${apps.size}"
                    MarketRank.STARS -> "按星排名 ${apps.size}"
                    MarketRank.SEARCH -> "搜索「${state.marketQuery}」· ${apps.size}"
                },
                rank.hint,
            )
            Spacer(Modifier.height(6.dp))
            if (rank == MarketRank.SEARCH) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HOT_WORDS.take(6).forEach { word ->
                        FilterChip(word, state.marketQuery == word, Modifier) { state.submitMarketQuery(word) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (apps.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphIcon(Glyph.Search, Tv.amber, 32.dp)
                        Spacer(Modifier.height(8.dp))
                        Label(
                            when {
                                state.marketLoading -> "正在读取 GitHub 榜单…"
                                rank == MarketRank.SEARCH && state.marketQuery.isBlank() -> "输入关键词，或用手机扫码输入中文搜索"
                                else -> state.marketError ?: "暂无应用"
                            },
                            size = 13.sp, color = Tv.dim, align = TextAlign.Center, maxLines = 3,
                        )
                        Spacer(Modifier.height(12.dp))
                        if (rank != MarketRank.SEARCH || state.marketQuery.isNotBlank()) {
                            TvButton("重试", { state.loadMarket(true) }, primary = true, glyph = Glyph.Refresh, height = 40.dp, fontSize = 12.sp)
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    GridCells.Fixed(2),
                    Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(apps, key = { it.repo }) { item ->
                        MarketRepoCard(item, state, rank)
                    }
                }
            }
        }
    }

    if (qrOpen) {
        MarketQrDialog(state) { qrOpen = false }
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
                .height(42.dp)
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
            if (query.isEmpty()) Label("搜应用名 / 关键词", size = 11.sp, color = Tv.faint, maxLines = 1)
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
            modifier = Modifier.size(42.dp),
            onClick = submit,
            shape = RoundedCornerShape(12.dp),
            bgColor = Tv.amber,
            borderColor = Tv.amber,
            focusedBorder = Color.White,
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(Glyph.Search, Color.White, 18.dp) }
        TvSurface(
            modifier = Modifier.size(42.dp),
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
private fun MarketRepoCard(item: MarketRepo, state: TvState, rank: MarketRank) {
    val apk: MarketApk? = state.marketApks[item.repo]
    val probed = item.repo in state.marketApks
    val st = state.marketStates[item.repo]
    val working = st?.working == true
    val installable = apk != null

    TvCard(Modifier.fillMaxWidth().height(128.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarketIcon(state.marketIcons[item.repo], Tv.blue, 48.dp)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Label(item.label, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill("★ ${item.starText}", Tv.amber)
                    Spacer(Modifier.width(5.dp))
                    if (rank == MarketRank.WEEKLY) {
                        Pill("热度 ${fmtHeat(item.heat)}", Tv.violet)
                    } else if (item.daysAgo <= 7) {
                        Pill("本周活跃", Tv.mint)
                    }
                    if (item.language != null) {
                        Spacer(Modifier.width(5.dp))
                        Label(item.language, size = 9.sp, color = Tv.faint, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Label(item.desc, size = 10.sp, color = Tv.dim, maxLines = 2, lineHeight = 13.sp)
                Spacer(Modifier.height(3.dp))
                when {
                    st != null && st.detail.isNotBlank() -> Label(
                        st.detail,
                        size = 9.sp,
                        color = when {
                            st.failed -> Tv.red
                            st.done -> Tv.mint
                            else -> Tv.amberSoft
                        },
                        maxLines = 1,
                    )
                    installable -> Label("可安装 APK · ${apk.asset.sizeMb.let { if (it > 0) String.format(Locale.US, "%.1f MB", it) else "TV 版" }} · ${apk.tag}", size = 9.sp, color = Tv.mint, maxLines = 1)
                    probed -> Label("暂无可安装 APK（仅源码或发布包不含 APK）", size = 9.sp, color = Tv.faint, maxLines = 1)
                    else -> Label("正在检测 APK…  ·  ${item.repo}", size = 9.sp, color = Tv.faint, maxLines = 1)
                }
                if (working && st.progress > 0f) {
                    Spacer(Modifier.height(3.dp))
                    UsageBar(st.progress, Tv.amber, height = 3.dp)
                }
            }
            Spacer(Modifier.width(10.dp))
            TvButton(
                text = when {
                    working -> "处理中"
                    st?.done == true -> "再次安装"
                    st?.failed == true -> "重试"
                    !probed -> "安装"
                    installable -> "安装"
                    else -> "查看"
                },
                onClick = {
                    if (installable || !probed) state.installMarket(item)
                    else state.notify("${item.repo} 最近版本没有 APK，可在 GitHub 查看源码")
                },
                modifier = Modifier.width(96.dp),
                primary = installable || !probed,
                tone = if (installable || !probed) Tv.amber else Tv.cardHigh,
                glyph = if (working) null else if (installable || !probed) Glyph.Download else Glyph.Info,
                height = 38.dp,
                fontSize = 12.sp,
                busy = working,
            )
        }
    }
}

private fun fmtHeat(heat: Int): String = when {
    heat >= 1000 -> String.format(Locale.US, "%.1fk", heat / 1000.0)
    else -> heat.toString()
}

@Composable
private fun MarketIcon(icon: ImageBitmap?, tint: Color, size: androidx.compose.ui.unit.Dp) {
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(Glyph.Git, tint, size * 0.5f) }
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
