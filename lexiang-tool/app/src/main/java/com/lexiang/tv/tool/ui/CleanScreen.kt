package com.lexiang.tv.tool.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.Junk
import com.lexiang.tv.tool.core.ToolState
import com.lexiang.tv.tool.core.fmtBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun CleanScreen(state: ToolState, scope: CoroutineScope, onTab: (Int) -> Unit) {
    val storage = state.storage
    val memory = state.memory
    val selectedBytes = state.junk.filter { it.enabled && it.bytes > 0 }.sumOf { it.bytes }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 10.dp, bottom = 26.dp),
    ) {
        Label("清理加速", size = 24.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Label("扫描电视里真正占地方的东西，一键腾出空间", size = 11.sp, color = Ink.dim)

        Spacer(Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GaugeCard(
                title = "存储空间",
                value = storage?.let { fmtBytes(it.freeKb * 1024) } ?: "—",
                caption = storage?.let { "可用 / 共 ${fmtBytes(it.totalKb * 1024)}" } ?: "未连接",
                ratio = storage?.usedPercent ?: 0f,
                color = Ink.amberSoft,
                modifier = Modifier.weight(1f),
            )
            GaugeCard(
                title = "运行内存",
                value = memory?.let { fmtBytes(it.availKb * 1024) } ?: "—",
                caption = memory?.let { "可用 / 共 ${fmtBytes(it.totalKb * 1024)}" } ?: "未连接",
                ratio = memory?.usedPercent ?: 0f,
                color = Ink.mint,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(14.dp))

        Card(Modifier.fillMaxWidth(), glow = true) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphBadge(Glyph.Bolt, Ink.amber, 38.dp)
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Label("一键加速", size = 15.sp, weight = FontWeight.SemiBold)
                        Spacer(Modifier.height(3.dp))
                        Label("结束后台进程，清掉所有应用缓存", size = 10.sp, color = Ink.dim)
                    }
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    text = if (state.boosting) "正在加速…" else "立即加速",
                    modifier = Modifier.fillMaxWidth(),
                    busy = state.boosting,
                    enabled = state.isConnected,
                    onClick = { scope.launch { state.boost() } },
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("可清理项目", if (state.scannedOnce) null else "尚未扫描")
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.clickable { scope.launch { state.scanJunk() } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(Glyph.Refresh, Ink.amberSoft, 14.dp)
                Spacer(Modifier.width(5.dp))
                Label(if (state.scannedOnce) "重新扫描" else "扫描", size = 11.sp, color = Ink.amberSoft)
            }
        }
        Spacer(Modifier.height(10.dp))

        when {
            !state.isConnected -> EmptyHint("先连接电视", "回到首页连上电视，就能看到它占了多少地方")
            state.scanningJunk -> Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spinner(size = 18.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Label("正在扫描…", size = 13.sp, weight = FontWeight.Medium)
                        Spacer(Modifier.height(3.dp))
                        Label("应用多、视频多的电视需要十几秒", size = 10.sp, color = Ink.faint)
                    }
                }
            }
            state.scannedOnce && state.junk.all { it.bytes == 0L } -> EmptyHint("电视很干净", "没有找到可清理的缓存与残留")
            !state.scannedOnce -> EmptyHint("还没有扫描", "点右上角「扫描」，看看电视里有什么可以清")
            else -> Card(Modifier.fillMaxWidth()) {
                Column {
                    state.junk.forEachIndexed { index, item ->
                        JunkRow(item, onToggle = { state.toggleJunk(item.kind) })
                        if (index != state.junk.lastIndex) Divider(Modifier.padding(start = 44.dp))
                    }
                }
            }
        }

        if (state.junk.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("已选 ${state.junk.count { it.enabled && it.bytes > 0 }} 项", size = 11.sp, color = Ink.faint)
                Spacer(Modifier.weight(1f))
                Label("共 ${fmtBytes(selectedBytes)}", size = 11.sp, color = Ink.amberSoft, weight = FontWeight.Medium)
            }
            Spacer(Modifier.height(9.dp))
            PrimaryButton(
                text = if (state.cleaning) "正在清理…" else "清理所选 · ${fmtBytes(selectedBytes)}",
                modifier = Modifier.fillMaxWidth(),
                busy = state.cleaning,
                enabled = state.isConnected && selectedBytes > 0,
                onClick = { scope.launch { state.clean() } },
            )
            Spacer(Modifier.height(9.dp))
            Label(
                "清理只删缓存、卸载残留、缩略图和电视上的 APK，不碰应用数据和登录信息。",
                size = 10.sp,
                color = Ink.faint,
                lineHeight = 15.sp,
            )
        }
    }
}

@Composable
private fun GaugeCard(
    title: String,
    value: String,
    caption: String,
    ratio: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Card(modifier) {
        Column(Modifier.padding(14.dp)) {
            Label(title, size = 10.sp, color = Ink.faint)
            Spacer(Modifier.height(6.dp))
            Label(value, size = 19.sp, weight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.height(3.dp))
            Label(caption, size = 9.sp, color = Ink.faint, maxLines = 1)
            Spacer(Modifier.height(10.dp))
            UsageBar(ratio, color)
        }
    }
}

@Composable
private fun JunkRow(item: Junk, onToggle: () -> Unit) {
    val has = item.bytes > 0
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = has, onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckDot(checked = item.enabled && has)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(item.kind.title, size = 13.sp, weight = FontWeight.Medium, color = if (has) Ink.text else Ink.faint)
                if (item.paths.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Label("${item.paths.size} 项", size = 9.sp, color = Ink.faint)
                }
            }
            Spacer(Modifier.height(3.dp))
            Label(item.kind.note, size = 10.sp, color = Ink.faint, lineHeight = 14.sp)
        }
        Spacer(Modifier.width(8.dp))
        Label(fmtBytes(item.bytes), size = 12.sp, color = if (has) Ink.text else Ink.faint, weight = FontWeight.Medium)
    }
}

@Composable
private fun EmptyHint(title: String, note: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(46.dp)
                    .background(Ink.cardHigh, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.Trash, Ink.faint, 21.dp) }
            Spacer(Modifier.height(12.dp))
            Label(title, size = 13.sp, weight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Label(note, size = 10.sp, color = Ink.faint)
        }
    }
}
