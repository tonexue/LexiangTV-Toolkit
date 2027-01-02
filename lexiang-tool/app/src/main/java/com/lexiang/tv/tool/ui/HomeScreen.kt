package com.lexiang.tv.tool.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.R
import com.lexiang.tv.tool.core.Devices
import com.lexiang.tv.tool.core.SavedDevice
import com.lexiang.tv.tool.core.TaskStage
import com.lexiang.tv.tool.core.ToolState
import com.lexiang.tv.tool.core.fmtBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The one name that matters on the home screen; tapping copies it verbatim. */
private const val DouyinId = "🌈XUEZHITONG"

/** Deep slate used for the primary "install desktop" action in both themes. */
private val DeepAction = Color(0xFF20283B)

@Composable
fun HomeScreen(
    state: ToolState,
    scope: CoroutineScope,
    onGuide: () -> Unit,
    onRemote: () -> Unit,
    onTab: (Int) -> Unit,
    onDesktop: (String) -> Unit,
    onGithubApps: () -> Unit,
    onPush: () -> Unit,
    onTheme: () -> Unit,
    onReward: () -> Unit,
) {
    var ip by remember { mutableStateOf("") }
    val info = state.info
    val memory = state.memory
    val storage = state.storage

    // Pre-fill the last connected TV (with its port) so reconnecting is a single tap, even after
    // the link dropped or the app was restarted.
    LaunchedEffect(state.isConnected, state.saved, state.lastEndpoint) {
        if (!state.isConnected && ip.isBlank()) {
            val remembered = state.lastEndpoint.ifBlank {
                state.saved.firstOrNull()?.let { d ->
                    if (d.port == Devices.DEFAULT_PORT) d.host else "${d.host}:${d.port}"
                }.orEmpty()
            }
            if (remembered.isNotBlank()) ip = remembered
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp, bottom = 24.dp),
    ) {
        // Brand header with theme + guide shortcuts.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BrandMark()
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Label("乐享电视管家", size = 20.sp, weight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Label("桌面更换 | 电视清理 | 应用管理", size = 11.sp, color = Ink.faint)
            }
            Box(
                Modifier
                    .size(38.dp)
                    .background(Ink.cardHigh, CircleShape)
                    .border(1.dp, Ink.line, CircleShape)
                    .clickable(onClick = onTheme),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.Theme, Ink.dim, 19.dp) }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(38.dp)
                    .background(Ink.cardHigh, CircleShape)
                    .border(1.dp, Ink.line, CircleShape)
                    .clickable(onClick = onGuide),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.Search, Ink.dim, 18.dp) }
        }

        // Live task feedback only while something is running; keeps the default screen clean.
        if (state.task.stage != TaskStage.Idle) {
            Spacer(Modifier.height(16.dp))
            TaskPanel(state)
        }

        Spacer(Modifier.height(18.dp))
        if (state.isConnected && info != null) {
            DeviceCard(state, scope, info, memory, storage, onRemote, onTab, onDesktop)
        } else {
            ConnectCard(state, ip, { ip = it }, scope)
        }

        Spacer(Modifier.height(24.dp))
        SectionTitle("常用工具", "连接后可用")
        Spacer(Modifier.height(12.dp))
        ToolGrid(
            onClean = { onTab(1) },
            onPush = onPush,
            onApps = { onTab(3) },
            onGithub = onGithubApps,
            onGuard = { onTab(2) },
        )

        if (state.saved.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            SectionTitle("最近连接")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.saved.forEach { device ->
                    SavedChip(device) { scope.launch { state.connect(device.host, device.port) } }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        AuthorCard(state, onReward)
    }
}

/** Connected device hero card. */
@Composable
private fun DeviceCard(
    state: ToolState,
    scope: CoroutineScope,
    info: com.lexiang.tv.tool.core.TvInfo,
    memory: com.lexiang.tv.tool.core.Memory?,
    storage: com.lexiang.tv.tool.core.Storage?,
    onRemote: () -> Unit,
    onTab: (Int) -> Unit,
    onDesktop: (String) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(listOf(Ink.amber, Ink.amberSoft)),
                RoundedCornerShape(22.dp),
            )
            .padding(18.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) { GlyphIcon(Glyph.Tv, Color.White, 21.dp) }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Label(info.displayName, size = 18.sp, weight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
                    Spacer(Modifier.height(3.dp))
                    Label(
                        listOfNotNull(
                            "${state.session?.host}:${state.session?.port}",
                            info.android.takeIf { it.isNotBlank() }?.let { "Android $it" },
                        ).joinToString(" · "),
                        size = 10.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                }
                Box(
                    Modifier
                        .background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) { Label("已连接", size = 10.sp, color = Color.White, weight = FontWeight.Medium) }
            }

            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth()) {
                HeroStat("可用内存", memory?.let { fmtBytes(it.availKb * 1024) } ?: "—", Modifier.weight(1f))
                HeroStat("剩余空间", storage?.let { fmtBytes(it.freeKb * 1024) } ?: "—", Modifier.weight(1f))
                HeroStat(
                    "当前桌面",
                    when {
                        info.home.isBlank() && info.desktopPackages.isEmpty() -> "读取中…"
                        info.desktopInstalled -> info.homeName
                        else -> "原厂桌面"
                    },
                    Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(
                    Modifier
                        .weight(1.6f)
                        .height(62.dp)
                        .background(DeepAction, RoundedCornerShape(16.dp))
                        .clickable { onDesktop("all") },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Tv, Color.White, 19.dp)
                        Spacer(Modifier.width(8.dp))
                        Label("智能装桌面", size = 14.sp, weight = FontWeight.SemiBold, color = Color.White)
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(62.dp)
                        .background(Color.White, RoundedCornerShape(16.dp))
                        .clickable(onClick = onRemote),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphIcon(Glyph.Remote, Ink.amber, 19.dp)
                        Spacer(Modifier.height(3.dp))
                        Label("遥控", size = 11.sp, color = Ink.text, weight = FontWeight.Medium)
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(62.dp)
                        .background(Color.White, RoundedCornerShape(16.dp))
                        .clickable { scope.launch { state.boost() } },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphIcon(Glyph.Bolt, Ink.mint, 19.dp)
                        Spacer(Modifier.height(3.dp))
                        Label("加速", size = 11.sp, color = Ink.text, weight = FontWeight.Medium)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("断开连接", size = 11.sp, color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.clickable { state.disconnect() })
                Spacer(Modifier.weight(1f))
                Label("电视详情 ›", size = 11.sp, color = Color.White, weight = FontWeight.Medium,
                    modifier = Modifier.clickable { onTab(4) })
            }
        }
    }
}

/** The 6-tile tool grid from the spec: uniform square cards. */
@Composable
private fun ToolGrid(
    onClean: () -> Unit,
    onPush: () -> Unit,
    onApps: () -> Unit,
    onGithub: () -> Unit,
    onGuard: () -> Unit,
) {
    val tiles = listOf(
        ToolDef("垃圾清理", "缓存 · 残留", Glyph.Trash, Ink.mint, onClean),
        ToolDef("推送壁纸", "相册直接换", Glyph.Picture, Ink.violet, onPush),
        ToolDef("安装 APK", "从手机装到电视", Glyph.Box, Ink.blue, onPush),
        ToolDef("应用管理", "停用 · 卸载", Glyph.Grid, Ink.amberSoft, onApps),
        ToolDef("GitHub 商城", "热度 · 排名 · 搜索", Glyph.Git, Ink.violet, onGithub),
        ToolDef("桌面守护", "防止被抢回", Glyph.Shield, Ink.mint, onGuard),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(108.dp)
                            .background(Ink.card, RoundedCornerShape(18.dp))
                            .border(1.dp, Ink.line, RoundedCornerShape(18.dp))
                            .clickable(onClick = tile.onClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .background(tile.tint.copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) { GlyphIcon(tile.glyph, tile.tint, 20.dp) }
                            Spacer(Modifier.height(9.dp))
                            Label(tile.title, size = 12.sp, weight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

private data class ToolDef(
    val title: String,
    val desc: String,
    val glyph: Glyph,
    val tint: Color,
    val onClick: () -> Unit,
)

/** Not-connected card with IP entry + LAN scan. */
@Composable
private fun ConnectCard(
    state: ToolState,
    ip: String,
    onIp: (String) -> Unit,
    scope: CoroutineScope,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(42.dp)
                        .background(Ink.blue.copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) { GlyphIcon(Glyph.Link, Ink.blue, 21.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Label("连接你的电视", size = 16.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Label("同一 Wi-Fi，打开电视的网络调试 · 自动识别 5555–5559 端口", size = 11.sp, color = Ink.dim, lineHeight = 15.sp)
                }
            }
            Spacer(Modifier.height(15.dp))
            IpField(ip, onIp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                PrimaryButton(
                    text = when {
                        state.connecting -> "连接中…"
                        state.connectError != null && ip.isNotBlank() -> "重新连接"
                        else -> "连接"
                    },
                    modifier = Modifier.weight(1f),
                    busy = state.connecting,
                    enabled = ip.isNotBlank() || state.found.isNotEmpty(),
                    onClick = { scope.launch { state.connect(ip.ifBlank { state.found.firstOrNull() ?: "" }) } },
                )
                GhostButton(
                    text = if (state.scanningNetwork) "扫描中…" else "扫描局域网",
                    modifier = Modifier.width(118.dp),
                    enabled = !state.scanningNetwork,
                    onClick = { scope.launch { state.scanNetwork() } },
                )
            }
            if (state.connectAwaitingAuth) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Ink.amber.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .border(1.dp, Ink.amber.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spinner(Ink.amber, 14.dp)
                    Spacer(Modifier.width(9.dp))
                    Label(
                        "电视屏幕弹出了「允许 USB 调试」：请用遥控器勾选「一律允许」并点确定，手机这边会自动继续",
                        size = 11.sp,
                        color = Ink.text,
                        lineHeight = 16.sp,
                        weight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else if (state.connecting || state.scanningNetwork) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spinner(Ink.amber, 13.dp)
                    Spacer(Modifier.width(8.dp))
                    Label(
                        when {
                            state.connecting -> state.connectNote.ifBlank { "正在连接…" }
                            else -> "正在并行扫描局域网，发现电视会立即显示并自动连接"
                        },
                        size = 11.sp,
                        color = Ink.dim,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            state.connectError?.let { error ->
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Ink.red.copy(alpha = 0.09f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    GlyphIcon(Glyph.Warning, Ink.red, 15.dp)
                    Spacer(Modifier.width(8.dp))
                    Label(error, size = 11.sp, color = Ink.red, lineHeight = 16.sp)
                }
            }
            if (state.found.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Label("发现 ${state.found.size} 台设备", size = 11.sp, color = Ink.faint)
                Spacer(Modifier.height(6.dp))
                state.found.forEach { host ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { scope.launch { state.connect(host) } }
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlyphIcon(Glyph.Wifi, Ink.mint, 16.dp)
                        Spacer(Modifier.width(10.dp))
                        Label(host, size = 13.sp, color = Ink.text, modifier = Modifier.weight(1f))
                        Label("连接 ›", size = 12.sp, color = Ink.amber)
                    }
                }
            }
        }
    }
}

/** Compact live task strip shown only while a task is active. */
@Composable
private fun TaskPanel(state: ToolState) {
    val task = state.task
    val (label, tint) = when (task.stage) {
        TaskStage.Idle -> "空闲" to Ink.faint
        TaskStage.Running -> "进行中" to Ink.amber
        TaskStage.Done -> "已完成" to Ink.mint
        TaskStage.Failed -> "失败" to Ink.red
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.Bolt, tint, 15.dp)
                Spacer(Modifier.width(8.dp))
                Label(task.title.ifBlank { "任务进度" }, size = 12.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Pill(label, tint)
            }
            Spacer(Modifier.height(9.dp))
            UsageBar(task.progress, tint)
            Spacer(Modifier.height(7.dp))
            Label(task.detail, size = 10.sp, color = if (task.stage == TaskStage.Failed) Ink.red else Ink.dim, lineHeight = 14.sp)
        }
    }
}

/** Credits card; tapping the whole card opens the appreciation sheet. */
@Composable
private fun AuthorCard(state: ToolState, onReward: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Card(Modifier.fillMaxWidth().clickable(onClick = onReward)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.author_avatar),
                contentDescription = "抖音账号头像",
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, Ink.line, RoundedCornerShape(14.dp)),
            )
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Label("关注抖音领取壁纸", size = 10.sp, color = Ink.faint)
                Spacer(Modifier.height(4.dp))
                SelectionContainer {
                    Label(DouyinId, size = 16.sp, weight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .background(Ink.amber.copy(alpha = 0.12f), RoundedCornerShape(50))
                    .border(1.dp, Ink.amber.copy(alpha = 0.26f), RoundedCornerShape(50))
                    .clickable {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("抖音号", DouyinId))
                        state.toast = "已复制抖音号 $DouyinId"
                        copied = true
                    }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
            ) {
                Label(if (copied) "已复制" else "复制", size = 11.sp, color = Ink.amber, weight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun BrandMark() {
    Box(
        Modifier
            .size(42.dp)
            .background(
                Brush.linearGradient(listOf(Ink.amberSoft, Ink.amber)),
                RoundedCornerShape(13.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Label("乐", size = 19.sp, weight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Label(label, size = 10.sp, color = Color.White.copy(alpha = 0.85f))
        Spacer(Modifier.height(4.dp))
        Label(value, size = 14.sp, weight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun SavedChip(device: SavedDevice, onClick: () -> Unit) {
    Row(
        Modifier
            .background(Ink.card, RoundedCornerShape(50))
            .border(1.dp, Ink.line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(Glyph.Tv, Ink.dim, 15.dp)
        Spacer(Modifier.width(7.dp))
        Label(device.name.ifBlank { device.host }, size = 12.sp, color = Ink.dim)
    }
}

@Composable
private fun IpField(value: String, onChange: (String) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(Ink.bgSoft, RoundedCornerShape(14.dp))
            .border(1.dp, Ink.line, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(Glyph.Wifi, Ink.faint, 16.dp)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Label("电视 IP，可加端口 如 192.168.1.20:5557", size = 12.sp, color = Ink.faint)
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    singleLine = true,
                    textStyle = TextStyle(color = Ink.text, fontSize = 14.sp),
                    cursorBrush = SolidColor(Ink.amber),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
