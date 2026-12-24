package com.lexiang.tv.tv.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tv.core.TaskStage
import com.lexiang.tv.tv.core.TvState
import com.lexiang.tv.tv.core.fmtBytes
import kotlinx.coroutines.delay

private data class Tool(val title: String, val sub: String, val glyph: Glyph, val tint: Color)

@Composable
fun HomeScreen(state: TvState, onAbout: () -> Unit) {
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
        // ---- left: this TV, memory and storage ----
        Column(Modifier.width(288.dp).fillMaxHeight()) {
            DeviceHeroCard(state)
            Spacer(Modifier.height(12.dp))
            StatsCard(state, Modifier.weight(1f))
        }
        Spacer(Modifier.width(18.dp))

        // ---- right: tools grid + task strip ----
        Column(Modifier.weight(1f).fillMaxHeight()) {
            SectionTitle("常用工具", "方向键移动焦点 · 确定键进入")
            Spacer(Modifier.height(10.dp))
            val tools = listOf(
                Tool("一键加速", "清理缓存 · 结束后台进程", Glyph.Bolt, Tv.mint),
                Tool("垃圾清理", "安装包 · 缩略图 · 卸载残留", Glyph.Trash, Tv.amber),
                Tool("应用管理", "打开 · 卸载 · 应用详情", Glyph.Grid, Tv.blue),
                Tool("推送中心", "手机扫码上传安装包 / 壁纸", Glyph.Upload, Tv.violet),
                Tool("桌面管理", "默认桌面 · 在线桌面库", Glyph.Monitor, Tv.amberSoft),
                Tool("应用商店", "GitHub 热门 TV 应用 · 多通道安装", Glyph.Git, Tv.mint),
            )
            for (row in 0 until 2) {
                Row(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (col in 0 until 3) {
                        val tool = tools[row * 3 + col]
                        val focusModifier = if (row == 0 && col == 0) Modifier.focusRequester(firstFocus) else Modifier
                        ToolCard(
                            tool = tool,
                            modifier = Modifier.weight(1f).fillMaxHeight().then(focusModifier),
                        ) {
                            when (tool.title) {
                                "一键加速" -> state.boost()
                                "垃圾清理" -> state.tab = 1
                                "应用管理" -> state.tab = 2
                                "推送中心" -> state.tab = 4
                                "桌面管理" -> state.tab = 3
                                "应用商店" -> state.tab = 5
                            }
                        }
                    }
                }
                if (row == 0) Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(12.dp))
            TaskStrip(state)
        }
    }
}

@Composable
private fun DeviceHeroCard(state: TvState) {
    val d = state.device
    TvSurface(
        modifier = Modifier.fillMaxWidth().height(142.dp),
        onClick = null,
        shape = CardShape,
        brush = Brush.linearGradient(listOf(Tv.amber, Color(0xFFE2631A))),
        borderColor = Tv.amber,
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) { GlyphIcon(Glyph.Tv, Color.White, 20.dp) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Label(d?.displayName ?: "正在读取电视信息", size = 18.sp, weight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Label(
                        if (d != null) "Android ${d.android} · ${d.resolution}" else "请稍候…",
                        size = 11.sp,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1,
                    )
                }
                Pill("TV端 1.0", color = Color.White, modifier = Modifier.background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(50)))
            }
            Spacer(Modifier.height(11.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.22f)))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HeroStat("品牌", d?.brand?.ifBlank { "未知" } ?: "—")
                HeroStat("局域网 IP", d?.ip ?: "—")
                HeroStat("当前桌面", d?.homeLabel?.ifBlank { "未设置" } ?: "—")
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String) {
    Column {
        Label(label, size = 10.sp, color = Color.White.copy(alpha = 0.78f), maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Label(value, size = 13.sp, weight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun StatsCard(state: TvState, modifier: Modifier = Modifier) {
    val mem = state.memory
    val store = state.storage
    TvCard(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            SectionTitle("运行状态", "实时读取")
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Label("内存", size = 13.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Label("可用 ${mem?.let { fmtBytes(it.availKb * 1024) } ?: "…"}", size = 12.sp, color = Tv.mint, weight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Label("共 ${mem?.let { fmtBytes(it.totalKb * 1024) } ?: "…"}", size = 11.sp, color = Tv.faint)
            }
            Spacer(Modifier.height(8.dp))
            UsageBar(used = mem?.usedPercent ?: 0f, color = if ((mem?.usedPercent ?: 0f) > 0.85f) Tv.red else Tv.mint, height = 8.dp)
            Spacer(Modifier.height(5.dp))
            Label(
                mem?.let { "已用 ${fmtBytes(it.usedKb * 1024)} · ${(it.usedPercent * 100).toInt()}%" } ?: "读取中…",
                size = 10.sp, color = Tv.faint, maxLines = 1,
            )

            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Label("存储", size = 13.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Label("剩余 ${store?.let { fmtBytes(it.freeKb * 1024) } ?: "…"}", size = 12.sp, color = Tv.amberSoft, weight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Label("共 ${store?.let { fmtBytes(it.totalKb * 1024) } ?: "…"}", size = 11.sp, color = Tv.faint)
            }
            Spacer(Modifier.height(8.dp))
            UsageBar(used = store?.usedPercent ?: 0f, color = if ((store?.usedPercent ?: 0f) > 0.9f) Tv.red else Tv.amber, height = 8.dp)
            Spacer(Modifier.height(5.dp))
            Label(
                store?.let { "已用 ${fmtBytes(it.usedKb * 1024)} · ${(it.usedPercent * 100).toInt()}%" } ?: "读取中…",
                size = 10.sp, color = Tv.faint, maxLines = 1,
            )

            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Tv.bgSoft, RoundedCornerShape(12.dp))
                    .padding(horizontal = 11.dp, vertical = 8.dp),
            ) {
                Label("本应用直接运行在电视上，无需电脑和 ADB；推送壁纸和安装包时，用手机扫「推送」页二维码即可。", size = 10.sp, color = Tv.dim, lineHeight = 15.sp, maxLines = 3)
            }
        }
    }
}

@Composable
private fun ToolCard(tool: Tool, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvSurface(
        modifier = modifier,
        onClick = onClick,
        shape = CardShape,
        brush = Brush.verticalGradient(listOf(Tv.card, Tv.cardHigh)),
        borderColor = Tv.line,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphBadge(tool.glyph, if (focused) Tv.amber else tool.tint, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Label(tool.title, size = 16.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Label(tool.sub, size = 11.sp, color = if (focused) Tv.dim else Tv.faint, maxLines = 2, lineHeight = 15.sp)
            }
            GlyphIcon(Glyph.ChevronRight, if (focused) Tv.amber else Tv.line, 18.dp)
        }
    }
}

@Composable
fun TaskStrip(state: TvState) {
    val task = state.task
    val active = task.stage != TaskStage.Idle
    TvSurface(
        modifier = Modifier.fillMaxWidth().height(46.dp),
        onClick = null,
        shape = RoundedCornerShape(14.dp),
        bgColor = Tv.bgSoft,
        borderColor = when (task.stage) {
            TaskStage.Failed -> Tv.red.copy(alpha = 0.5f)
            TaskStage.Done -> Tv.mint.copy(alpha = 0.45f)
            TaskStage.Running -> Tv.amber.copy(alpha = 0.45f)
            else -> Tv.line
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (task.stage) {
                TaskStage.Running -> {
                    Spinner(color = Tv.amber, size = 16.dp)
                    Spacer(Modifier.width(10.dp))
                    Label(task.title, size = 12.sp, weight = FontWeight.SemiBold, color = Tv.amberSoft, maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                    Label(task.detail, size = 12.sp, color = Tv.dim, maxLines = 1, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.width(110.dp).height(6.dp).background(Tv.line, RoundedCornerShape(50))) {
                        Box(
                            Modifier
                                .fillMaxWidth(task.progress.coerceAtLeast(0.04f))
                                .height(6.dp)
                                .background(Tv.amber, RoundedCornerShape(50)),
                        )
                    }
                }
                TaskStage.Done -> {
                    GlyphIcon(Glyph.Check, Tv.mint, 16.dp)
                    Spacer(Modifier.width(9.dp))
                    Label(task.title.ifBlank { "完成" }, size = 12.sp, weight = FontWeight.SemiBold, color = Tv.mint, maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                    Label(task.detail, size = 12.sp, color = Tv.dim, maxLines = 1, modifier = Modifier.weight(1f))
                }
                TaskStage.Failed -> {
                    GlyphIcon(Glyph.Warning, Tv.red, 16.dp)
                    Spacer(Modifier.width(9.dp))
                    Label(task.title.ifBlank { "失败" }, size = 12.sp, weight = FontWeight.SemiBold, color = Tv.red, maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                    Label(task.detail, size = 12.sp, color = Tv.dim, maxLines = 1, modifier = Modifier.weight(1f))
                }
                else -> {
                    GlyphIcon(Glyph.Spark, Tv.faint, 14.dp)
                    Spacer(Modifier.width(9.dp))
                    Label("操作结果会显示在这里 · 按「返回」键回到首页或退出", size = 11.sp, color = Tv.faint, maxLines = 1)
                }
            }
        }
    }
}
