package com.lexiang.tv.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.lexiang.tv.tv.core.StoreApp
import com.lexiang.tv.tv.core.StoreCatalog
import com.lexiang.tv.tv.core.StoreCategory
import com.lexiang.tv.tv.core.TvState
import kotlinx.coroutines.delay

@Composable
fun StoreScreen(state: TvState) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { firstFocus.requestFocus() }
    }
    val apps = state.visibleStoreApps()

    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp)
            .padding(top = 6.dp, bottom = 16.dp),
    ) {
        // ---- left: categories, sort, multi-channel mirror status ----
        Column(Modifier.width(292.dp).fillMaxHeight()) {
            TvCard(Modifier.fillMaxWidth().height(142.dp)) {
                Column(Modifier.fillMaxSize().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphBadge(Glyph.Git, Tv.amber, 36.dp)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Label("GitHub TV 应用商店", size = 14.sp, weight = FontWeight.Bold, maxLines = 1)
                            Label("热门排名 · 多通道自动安装", size = 10.sp, color = Tv.amberSoft, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Label(
                        "收录 GitHub 热门开源电视应用，点「安装」自动匹配芯片架构；官网与 6 条代理同时下载，自动切换不卡住。",
                        size = 10.sp, color = Tv.dim, lineHeight = 14.sp, maxLines = 3,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            SectionTitle("分类", "按类型筛选")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                StoreCatalog.categories.forEachIndexed { i, cat ->
                    val selected = state.storeCategory == cat
                    TvSurface(
                        modifier = Modifier.weight(1f).height(36.dp)
                            .then(if (i == 0) Modifier.focusRequester(firstFocus) else Modifier),
                        onClick = { state.storeCategory = cat },
                        shape = RoundedCornerShape(50),
                        bgColor = if (selected) Tv.amber else Tv.card,
                        borderColor = if (selected) Tv.amber else Tv.line,
                        focusedBorder = if (selected) Color.White else Tv.amber,
                        focusScale = 1.05f,
                        contentAlignment = Alignment.Center,
                    ) { focused ->
                        Label(
                            cat.label,
                            size = 11.sp,
                            weight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else if (focused) Tv.text else Tv.dim,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            SectionTitle("排序", "默认按 Stars 热门")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip("热门排名", state.storeSort == 0, Modifier.weight(1f)) { state.storeSort = 0 }
                FilterChip("名称 A-Z", state.storeSort == 1, Modifier.weight(1f)) { state.storeSort = 1 }
            }
            Spacer(Modifier.height(12.dp))
            TvCard(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxSize().padding(15.dp)) {
                    SectionTitle("下载线路", "自动切换代理")
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Wifi, Tv.mint, 16.dp)
                        Spacer(Modifier.width(6.dp))
                        Label("当前生效：${state.storeMirror ?: "自动探测中"}", size = 12.sp, color = Tv.mint, weight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Spacer(Modifier.height(8.dp))
                    Label("已加载 ${state.storeReleases.size}/${StoreCatalog.all.size} 款应用版本", size = 11.sp, color = Tv.dim, maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Tv.line))
                    Spacer(Modifier.height(8.dp))
                    Label("多通道竞速：github.com 直连与 gh-proxy、imciel、fastgit、moeyy、gitmirror 等代理同时发起，任一线路先下到完整且校验通过的 APK 即刻采用，避开时好时坏的单个官网。", size = 10.sp, color = Tv.faint, lineHeight = 15.sp)
                    Spacer(Modifier.weight(1f))
                    TvButton(
                        "刷新版本 / 重置线路",
                        onClick = { state.fetchStore(force = true) },
                        modifier = Modifier.fillMaxWidth(),
                        primary = false,
                        glyph = Glyph.Refresh,
                        height = 42.dp,
                        fontSize = 12.sp,
                        busy = state.storeLoading,
                    )
                }
            }
        }
        Spacer(Modifier.width(16.dp))

        // ---- right: app grid ----
        Column(Modifier.weight(1f).fillMaxHeight()) {
            SectionTitle(
                "精选应用 ${apps.size}",
                "★ 为 GitHub Stars 热门排名 · 均为开源项目，仅负责下载并打开系统安装器",
            )
            Spacer(Modifier.height(10.dp))
            if (apps.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphIcon(Glyph.Warning, Tv.amber, 32.dp)
                        Spacer(Modifier.height(8.dp))
                        Label(state.storeError ?: "暂无应用", size = 13.sp, color = Tv.dim, align = TextAlign.Center, maxLines = 3)
                        Spacer(Modifier.height(12.dp))
                        TvButton("重试", { state.fetchStore(true) }, primary = true, glyph = Glyph.Refresh, height = 40.dp, fontSize = 12.sp)
                    }
                }
            } else {
                LazyVerticalGrid(
                    GridCells.Fixed(2),
                    Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(apps, key = { it.id }) { item ->
                        StoreAppCard(item, state)
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreAppCard(item: StoreApp, state: TvState) {
    val release = state.storeReleases[item.repo]
    val st = state.storeStates[item.id]
    val icon = state.storeIcons[item.id]
    val working = st?.working == true
    TvCard(Modifier.fillMaxWidth().height(128.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StoreIcon(icon, categoryTint(item.category), 48.dp)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Label(item.label, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill("★ ${item.starText}", Tv.amber)
                    Spacer(Modifier.width(5.dp))
                    Pill(item.category.label, Tv.blue)
                    if (release != null) {
                        Spacer(Modifier.width(5.dp))
                        Label("最新 ${release.tag}", size = 9.sp, color = Tv.faint, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Label(item.intro, size = 10.sp, color = Tv.dim, maxLines = 2, lineHeight = 13.sp)
                if (st != null && st.detail.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Label(
                        st.detail,
                        size = 9.sp,
                        color = when {
                            st.failed -> Tv.red
                            st.done -> Tv.mint
                            else -> Tv.amberSoft
                        },
                        maxLines = 1,
                    )
                    if (working && st.progress > 0f) {
                        Spacer(Modifier.height(3.dp))
                        UsageBar(st.progress, Tv.amber, height = 3.dp)
                    }
                } else {
                    Spacer(Modifier.height(3.dp))
                    Label(item.tags, size = 9.sp, color = Tv.faint, maxLines = 1)
                }
            }
            Spacer(Modifier.width(10.dp))
            TvButton(
                text = when {
                    working -> "处理中"
                    st?.done == true -> "再次安装"
                    st?.failed == true -> "重试"
                    else -> "安装"
                },
                onClick = { state.installStore(item) },
                modifier = Modifier.width(96.dp),
                primary = true,
                glyph = if (working) null else Glyph.Download,
                height = 38.dp,
                fontSize = 12.sp,
                busy = working,
            )
        }
    }
}

private fun categoryTint(cat: StoreCategory): Color = when (cat) {
    StoreCategory.LAUNCHER -> Tv.amber
    StoreCategory.VIDEO -> Tv.violet
    StoreCategory.LIVE -> Tv.mint
    StoreCategory.TOOL -> Tv.blue
    StoreCategory.ALL -> Tv.amber
}

@Composable
private fun StoreIcon(icon: ImageBitmap?, tint: Color, size: androidx.compose.ui.unit.Dp) {
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = Modifier.size(size).clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(Glyph.Git, tint, size * 0.5f) }
    }
}
