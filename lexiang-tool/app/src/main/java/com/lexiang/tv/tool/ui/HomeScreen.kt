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
import com.lexiang.tv.tool.BuildConfig
import com.lexiang.tv.tool.R
import com.lexiang.tv.tool.core.DesktopCatalog
import com.lexiang.tv.tool.core.SavedDevice
import com.lexiang.tv.tool.core.TaskStage
import com.lexiang.tv.tool.core.ToolState
import com.lexiang.tv.tool.core.fmtBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The one name that matters on the home screen; tapping copies it verbatim. */
private const val DouyinId = "🌈XUEZHITONG"

@Composable
fun HomeScreen(
    state: ToolState,
    scope: CoroutineScope,
    onGuide: () -> Unit,
    onRemote: () -> Unit,
    onTab: (Int) -> Unit,
    onDesktop: (String) -> Unit,
    onOnlineDesktops: () -> Unit,
    onGithubApps: () -> Unit,
    onCandidates: () -> Unit,
    onReport: () -> Unit,
    onLogs: () -> Unit,
) {
    var ip by remember { mutableStateOf("") }
    val info = state.info
    val memory = state.memory
    val storage = state.storage

    LaunchedEffect(Unit) { state.checkUpdate() }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 8.dp, bottom = 26.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BrandMark()
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Label("乐享电视管家", size = 19.sp, weight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Label("LEXIANG TV MANAGER", size = 9.sp, color = Ink.faint, letterSpacing = 2.2.sp)
                Spacer(Modifier.height(3.dp))
                Label(
                    "电视清理 | 应用管理 | 桌面更换 一键操作",
                    size = 9.sp,
                    color = Ink.amberSoft,
                    maxLines = 1,
                )
            }
            Box(
                Modifier
                    .size(38.dp)
                    .background(Ink.cardHigh, CircleShape)
                    .border(1.dp, Ink.line, CircleShape)
                    .clickable(onClick = onGuide),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.Search, Ink.dim, 18.dp) }
        }

        Spacer(Modifier.height(16.dp))
        TaskPanel(state)

        Spacer(Modifier.height(14.dp))

        if (state.isConnected && info != null) {
            Card(Modifier.fillMaxWidth(), glow = true) {
                Column(Modifier.padding(17.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphBadge(Glyph.Tv, Ink.amber, 46.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Label(info.displayName, size = 18.sp, weight = FontWeight.SemiBold, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            Label(
                                "${state.session?.host}:${state.session?.port} · Android ${info.android}",
                                size = 11.sp,
                                color = Ink.dim,
                                maxLines = 1,
                            )
                        }
                        Pill("已连接", Ink.mint)
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Stat("可用内存", memory?.let { fmtBytes(it.availKb * 1024) } ?: "—", Modifier.weight(1f))
                        Stat("剩余空间", storage?.let { fmtBytes(it.freeKb * 1024) } ?: "—", Modifier.weight(1f))
                        Stat("当前桌面", if (info.desktopInstalled) info.homeName else "原厂桌面", Modifier.weight(1f))
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        PrimaryButton(
                            text = "智能装桌面",
                            modifier = Modifier.weight(1f),
                            onClick = { onDesktop("all") },
                        )
                        IconAction(Glyph.Remote, "遥控") { onRemote() }
                        IconAction(Glyph.Bolt, "加速") { scope.launch { state.boost() } }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label("断开连接", size = 11.sp, color = Ink.faint, modifier = Modifier.clickable { state.disconnect() })
                        Spacer(Modifier.weight(1f))
                        Label("管理电视 ›", size = 11.sp, color = Ink.amberSoft, modifier = Modifier.clickable { onTab(1) })
                    }
                }
            }
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(17.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphBadge(Glyph.Link, Ink.blue, 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Label("连接你的电视", size = 16.sp, weight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Label("手机与电视连同一个 Wi-Fi，打开电视的网络调试", size = 11.sp, color = Ink.dim, lineHeight = 15.sp)
                        }
                    }

                    Spacer(Modifier.height(15.dp))
                    IpField(ip) { ip = it }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        PrimaryButton(
                            text = if (state.connecting) "连接中…" else "连接",
                            modifier = Modifier.weight(1f),
                            busy = state.connecting,
                            enabled = ip.isNotBlank() || state.found.isNotEmpty(),
                            onClick = {
                                scope.launch { state.connect(ip.ifBlank { state.found.firstOrNull() ?: "" }) }
                            },
                        )
                        GhostButton(
                            text = if (state.scanningNetwork) "扫描中…" else "扫描局域网",
                            modifier = Modifier.width(118.dp),
                            enabled = !state.scanningNetwork,
                            onClick = { scope.launch { state.scanNetwork() } },
                        )
                    }

                    if (state.connecting) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spinner(size = 15.dp)
                            Spacer(Modifier.width(8.dp))
                            Label("电视上若弹出「允许调试」，请用遥控器点允许", size = 11.sp, color = Ink.dim, lineHeight = 15.sp)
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

        Spacer(Modifier.height(22.dp))
        SectionTitle("在线桌面", "GitHub 最新版本")
        Spacer(Modifier.height(8.dp))
        Card(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOnlineDesktops),
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphBadge(Glyph.Spark, Ink.amberSoft, 38.dp)
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Label("发现更多桌面", size = 13.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Label("GenTV · Quiet TV · Free My TV · Clean Your TV", size = 9.sp, color = Ink.faint, maxLines = 1)
                }
                GlyphIcon(Glyph.ArrowRight, Ink.faint, 15.dp)
            }
        }
        Spacer(Modifier.height(9.dp))
        DesktopCatalog.specs.forEach { spec ->
            val release = state.releases[spec.id]
            Card(
                Modifier
                    .fillMaxWidth()
                    .clickable { onDesktop(spec.id) },
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlyphBadge(Glyph.Git, if (spec.id == "aerial") Ink.blue else Ink.violet, 40.dp)
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Label(spec.label, size = 13.sp, weight = FontWeight.SemiBold)
                        Spacer(Modifier.height(3.dp))
                        Label(spec.note, size = 10.sp, color = Ink.faint, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        Label(
                            release?.let { "${it.tag} · ${it.assets.size} 个安装包" } ?: "点击检查最新版本",
                            size = 9.sp,
                            color = if (release == null) Ink.amberSoft else Ink.dim,
                        )
                    }
                    GlyphIcon(Glyph.ArrowRight, Ink.faint, 15.dp)
                }
            }
            Spacer(Modifier.height(9.dp))
        }
        if (state.releaseError != null) {
            Label(state.releaseError.orEmpty(), size = 9.sp, color = Ink.red, lineHeight = 13.sp)
        }

        Spacer(Modifier.height(13.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphBadge(Glyph.Shield, Ink.mint, 38.dp)
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Label("桌面守护", size = 13.sp, weight = FontWeight.SemiBold)
                        Spacer(Modifier.height(3.dp))
                        Label("主页被原厂桌面抢回时自动恢复", size = 10.sp, color = Ink.faint)
                    }
                    if (state.guard.enabled) {
                        GhostButton("关闭", Modifier.width(62.dp)) { state.stopGuard() }
                    } else {
                        GhostButton("开启", Modifier.width(62.dp)) { state.startGuard() }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("守护目标", size = 9.sp, color = Ink.faint)
                        Spacer(Modifier.height(2.dp))
                        Label(
                            state.guardTarget?.displayLabel ?: "未选择 · 支持任意第三方桌面",
                            size = 11.sp,
                            color = if (state.guardTarget == null) Ink.amberSoft else Ink.mint,
                        )
                    }
                    GhostButton("选桌面", Modifier.width(78.dp)) {
                        scope.launch { state.detectGuardTargets() }
                        onCandidates()
                    }
                }
                if (state.guard.enabled) {
                    Spacer(Modifier.height(10.dp))
                    Label(
                        "${state.guard.label} · ${state.guard.lastCheck} · 已恢复 ${state.guard.restores} 次",
                        size = 10.sp,
                        color = Ink.mint,
                    )
                    Spacer(Modifier.height(4.dp))
                    Label("工具保持打开且连接电视时生效；关闭工具后由电视端 guard 服务继续守护。", size = 9.sp, color = Ink.faint, lineHeight = 13.sp)
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(Ink.cardHigh, RoundedCornerShape(12.dp))
                        .border(1.dp, Ink.line, RoundedCornerShape(12.dp))
                        .clickable { scope.launch { state.openAccessibilitySettings() } }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Spark, Ink.amberSoft, 15.dp)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Label("打开电视无障碍设置", size = 11.sp, weight = FontWeight.Medium)
                            Spacer(Modifier.height(2.dp))
                            Label("手动启用桌面守护服务 · 国产电视兜底", size = 9.sp, color = Ink.faint)
                        }
                        GlyphIcon(Glyph.ArrowRight, Ink.faint, 14.dp)
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("设备与诊断", "只读信息 · 可复制")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile("桌面候选", "检测并切换主页", Glyph.Home, Ink.mint, Modifier.weight(1f)) {
                scope.launch { state.detectGuardTargets() }
                onCandidates()
            }
            ToolTile("设备报告", "一键复制留档", Glyph.Check, Ink.blue, Modifier.weight(1f)) { onReport() }
        }
        Spacer(Modifier.height(10.dp))
        ToolTile("运行日志", "最近 120 步操作", Glyph.Link, Ink.violet, Modifier.fillMaxWidth()) { onLogs() }

        Spacer(Modifier.height(22.dp))
        SectionTitle("常用工具", "连接后可用")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile("垃圾清理", "缓存 · 残留 · 安装包", Glyph.Trash, Ink.mint, Modifier.weight(1f)) { onTab(1) }
            ToolTile("推送壁纸", "手机相册直接换", Glyph.Picture, Ink.violet, Modifier.weight(1f)) { onTab(2) }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile("安装 APK", "从手机装到电视", Glyph.Box, Ink.blue, Modifier.weight(1f)) { onTab(2) }
            ToolTile("应用管理", "停用 · 卸载预装", Glyph.Grid, Ink.amberSoft, Modifier.weight(1f)) { onTab(3) }
        }
        Spacer(Modifier.height(10.dp))
        ToolTile("GitHub 应用搜索", "搜电视应用并直接安装", Glyph.Search, Ink.violet, Modifier.fillMaxWidth()) { onGithubApps() }

        if (state.saved.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            SectionTitle("最近连接")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.saved.forEach { device -> SavedChip(device) { scope.launch { state.connect(device.host, device.port) } } }
            }
        }

        Spacer(Modifier.height(22.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(Glyph.Spark, Ink.amberSoft, 16.dp)
                    Spacer(Modifier.width(8.dp))
                    Label("第一次使用？", size = 13.sp, weight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                Label(
                    "电视设置 → 关于 → 连点版本号 7 次 → 开发者选项 → 打开「网络调试 / ADB 调试」。\n电视和手机要在同一个 Wi-Fi 下。",
                    size = 11.sp,
                    color = Ink.dim,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(10.dp))
                Label("查看图文步骤 ›", size = 11.sp, color = Ink.amber, modifier = Modifier.clickable(onClick = onGuide))
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionTitle("应用更新", "检查 GitHub 最新版本")
        Spacer(Modifier.height(8.dp))
        UpdateCard(state, scope)

        Spacer(Modifier.height(16.dp))
        AuthorCard(state)
    }
}

/** Self-update card: checks the app's own GitHub release and installs the new APK in place. */
@Composable
private fun UpdateCard(state: ToolState, scope: CoroutineScope) {
    val u = state.update
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphBadge(Glyph.Download, Ink.blue, 36.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Label("在线更新", size = 13.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Label(
                        if (u == null) "当前版本 ${BuildConfig.VERSION_NAME} · 发现新版可直接升级"
                        else "发现新版本 ${u.version}",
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

/** The fixed box on the home screen: every operation writes its stage, progress and last lines here. */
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
                Label("任务进度", size = 12.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Pill(label, tint)
            }
            Spacer(Modifier.height(10.dp))
            if (task.stage == TaskStage.Idle) {
                Label("点任意功能后，这里会实时显示下载、推送、安装与清理的进度。", size = 10.sp, color = Ink.faint, lineHeight = 15.sp)
            } else {
                Label(task.title, size = 13.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.height(9.dp))
                UsageBar(task.progress, tint)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (task.running) {
                        Spinner(tint, 12.dp)
                        Spacer(Modifier.width(7.dp))
                    }
                    Label(task.detail, size = 10.sp, color = if (task.stage == TaskStage.Failed) Ink.red else Ink.dim, lineHeight = 15.sp)
                }
                if (task.log.isNotEmpty()) {
                    Spacer(Modifier.height(9.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
                    Spacer(Modifier.height(8.dp))
                    task.log.takeLast(3).forEach { line ->
                        Label(line, size = 9.sp, color = Ink.faint, lineHeight = 13.sp, maxLines = 2)
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
        }
    }
}

/** Credits: the Douyin handle is the way to more wallpapers, so it must be one tap to copy. */
@Composable
private fun AuthorCard(state: ToolState) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Card(Modifier.fillMaxWidth()) {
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
                Label("关注抖音领取壁纸", size = 10.sp, color = Ink.faint, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(4.dp))
                SelectionContainer {
                    Label(DouyinId, size = 16.sp, weight = FontWeight.SemiBold, letterSpacing = 0.3.sp)
                }
            }

            Spacer(Modifier.width(8.dp))
            Row(
                Modifier
                    .background(Ink.amber.copy(alpha = if (copied) 0.20f else 0.12f), RoundedCornerShape(50))
                    .border(1.dp, Ink.amber.copy(alpha = 0.26f), RoundedCornerShape(50))
                    .clickable {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("抖音号", DouyinId))
                        state.toast = "已复制抖音号 $DouyinId"
                        copied = true
                    }
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(if (copied) Glyph.Check else Glyph.Copy, Ink.amber, 13.dp)
                Spacer(Modifier.width(5.dp))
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
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Label(label, size = 10.sp, color = Ink.faint)
        Spacer(Modifier.height(4.dp))
        Label(value, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun IconAction(glyph: Glyph, hint: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(50.dp)
            .background(Ink.cardHigh, RoundedCornerShape(16.dp))
            .border(1.dp, Ink.line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, Ink.text, 21.dp)
    }
}

@Composable
private fun ToolTile(title: String, desc: String, glyph: Glyph, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(modifier.height(88.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphBadge(glyph, tint, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Label(title, size = 13.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Label(desc, size = 10.sp, color = Ink.faint, maxLines = 1)
            }
            GlyphIcon(Glyph.ArrowRight, Ink.faint, 15.dp)
        }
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
                if (value.isEmpty()) Label("电视 IP，例如 192.168.1.20", size = 13.sp, color = Ink.faint)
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
            Label(":5555", size = 10.sp, color = Ink.faint)
        }
    }
}
