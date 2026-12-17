package com.lexiang.tv.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tv.core.JunkItem
import com.lexiang.tv.tv.core.JunkKind
import com.lexiang.tv.tv.core.TvState
import com.lexiang.tv.tv.core.fmtBytes
import kotlinx.coroutines.delay

@Composable
fun CleanScreen(state: TvState, onRequestPermission: () -> Unit) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { firstFocus.requestFocus() }
    }
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp)
            .padding(top = 6.dp, bottom = 16.dp),
    ) {
        // ---- left: memory / storage + main actions ----
        Column(Modifier.width(288.dp).fillMaxHeight()) {
            TvCard(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    SectionTitle("内存与存储", "实时")
                    Spacer(Modifier.height(13.dp))
                    val mem = state.memory
                    Row(verticalAlignment = Alignment.Bottom) {
                        Label("内存", size = 13.sp, weight = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        Label("可用 ${mem?.let { fmtBytes(it.availKb * 1024) } ?: "…"}", size = 12.sp, color = Tv.mint, weight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                        Label("共 ${mem?.let { fmtBytes(it.totalKb * 1024) } ?: "…"}", size = 11.sp, color = Tv.faint)
                    }
                    Spacer(Modifier.height(8.dp))
                    UsageBar(state.memory?.usedPercent ?: 0f, if ((state.memory?.usedPercent ?: 0f) > 0.85f) Tv.red else Tv.mint, height = 8.dp)

                    Spacer(Modifier.height(15.dp))
                    val store = state.storage
                    Row(verticalAlignment = Alignment.Bottom) {
                        Label("存储", size = 13.sp, weight = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        Label("剩余 ${store?.let { fmtBytes(it.freeKb * 1024) } ?: "…"}", size = 12.sp, color = Tv.amberSoft, weight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                        Label("共 ${store?.let { fmtBytes(it.totalKb * 1024) } ?: "…"}", size = 11.sp, color = Tv.faint)
                    }
                    Spacer(Modifier.height(8.dp))
                    UsageBar(state.storage?.usedPercent ?: 0f, if ((state.storage?.usedPercent ?: 0f) > 0.9f) Tv.red else Tv.amber, height = 8.dp)

                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(Tv.bgSoft, RoundedCornerShape(12.dp))
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                    ) {
                        Label(
                            if (state.fileAccess) "存储访问已授权，可扫描电视上的安装包和残留文件夹。"
                            else "未授权存储访问：暂时只能清理本应用缓存。授权后可扫描安装包、缩略图和残留。",
                            size = 10.sp,
                            color = if (state.fileAccess) Tv.dim else Tv.amberSoft,
                            lineHeight = 15.sp,
                            maxLines = 3,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvButton(
                    text = "一键加速",
                    onClick = { state.boost() },
                    modifier = Modifier.weight(1f).focusRequester(firstFocus),
                    primary = true,
                    glyph = Glyph.Bolt,
                    tone = Tv.mint,
                    busy = state.boosting,
                )
                TvButton(
                    text = "重新扫描",
                    onClick = { state.scanJunk() },
                    modifier = Modifier.weight(1f),
                    primary = false,
                    glyph = Glyph.Refresh,
                    busy = state.scanningJunk,
                )
            }
            if (!state.fileAccess) {
                Spacer(Modifier.height(9.dp))
                TvButton(
                    text = "授权存储访问（扫描更全面）",
                    onClick = onRequestPermission,
                    modifier = Modifier.fillMaxWidth(),
                    primary = false,
                    glyph = Glyph.Lock,
                    height = 40.dp,
                    fontSize = 12.sp,
                )
            }
        }
        Spacer(Modifier.width(18.dp))

        // ---- right: junk categories ----
        Column(Modifier.weight(1f).fillMaxHeight()) {
            SectionTitle("垃圾扫描", if (state.scanningJunk) "正在扫描…" else "确定键勾选 / 取消勾选")
            Spacer(Modifier.height(10.dp))

            if (state.junk.isEmpty()) {
                TvCard(Modifier.fillMaxWidth().weight(1f)) {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (state.scanningJunk) {
                            Spinner(color = Tv.amber, size = 30.dp)
                            Spacer(Modifier.height(12.dp))
                            Label("正在扫描电视上的缓存与残留…", size = 13.sp, color = Tv.dim)
                        } else {
                            GlyphIcon(Glyph.Check, Tv.mint, 34.dp)
                            Spacer(Modifier.height(10.dp))
                            Label("暂时没有可清理的项目", size = 14.sp, weight = FontWeight.SemiBold)
                            Spacer(Modifier.height(5.dp))
                            Label("点左侧「重新扫描」再检查一次", size = 12.sp, color = Tv.faint)
                        }
                    }
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    items(state.junk, key = { it.kind }) { item ->
                        JunkRow(item) { state.toggleJunk(item.kind) }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            val selected = state.junk.filter { it.enabled && it.bytes > 0 }
            val total = selected.sumOf { it.bytes }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TvButton(
                    text = if (state.cleaning) "正在清理…" else "清理所选（${fmtBytes(total)}）",
                    onClick = { state.cleanSelected() },
                    modifier = Modifier.width(220.dp),
                    primary = true,
                    glyph = Glyph.Trash,
                    enabled = total > 0 && !state.cleaning && !state.scanningJunk,
                    busy = state.cleaning,
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Label(
                        "已勾选 ${selected.size} 项 · 共 ${state.junk.size} 类",
                        size = 12.sp,
                        color = Tv.dim,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Label("「安装包」默认不勾选，避免误删还要用的安装包", size = 10.sp, color = Tv.faint, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun JunkRow(item: JunkItem, onToggle: () -> Unit) {
    val empty = item.bytes <= 0
    TvSurface(
        modifier = Modifier.fillMaxWidth().height(64.dp),
        onClick = onToggle,
        enabled = !empty || item.kind == JunkKind.Apks,
        shape = RoundedCornerShape(16.dp),
        bgColor = if (item.enabled && !empty) Tv.card else Tv.bgSoft,
        borderColor = if (item.enabled && !empty) Tv.amber.copy(alpha = 0.35f) else Tv.line,
        focusScale = 1.02f,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckSquare(checked = item.enabled && !empty, focused = focused, tint = Tv.amber)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(item.kind.title, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    if (!empty && item.paths.isNotEmpty()) {
                        Spacer(Modifier.width(7.dp))
                        Label("${item.paths.size} 项", size = 10.sp, color = Tv.faint, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Label(item.kind.note, size = 11.sp, color = Tv.faint, maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
            Label(
                if (empty) "0 B" else fmtBytes(item.bytes),
                size = 15.sp,
                weight = FontWeight.SemiBold,
                color = if (empty) Tv.faint else if (item.enabled) Tv.amberSoft else Tv.dim,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun CheckSquare(checked: Boolean, focused: Boolean = false, tint: Color = Tv.amber) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        Modifier
            .size(22.dp)
            .background(if (checked) tint else Color.Transparent, shape)
            .border(1.5.dp, if (checked) tint else if (focused) Tv.amber else Tv.faint, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) GlyphIcon(Glyph.Check, Color.White, 13.dp, strokeWidth = 2.2f)
    }
}
