package com.lexiang.tv.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lexiang.tv.tv.BuildConfig
import com.lexiang.tv.tv.R
import com.lexiang.tv.tv.core.CleanSummary
import com.lexiang.tv.tv.core.LauncherInfo
import com.lexiang.tv.tv.core.OnlineCatalog
import com.lexiang.tv.tv.core.OnlineItem
import com.lexiang.tv.tv.core.TvAppInfo
import com.lexiang.tv.tv.core.TvState
import com.lexiang.tv.tv.core.fmtBytes
import kotlinx.coroutines.delay

/** A centred dark dialog that dims the TV screen; Back closes it through onDismissRequest. */
@Composable
fun TvDialog(
    onDismiss: () -> Unit,
    width: Dp = 440.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Box(
            Modifier.fillMaxSize().background(Color(0xC8060912)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .width(width)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(Tv.card, Tv.cardHigh)))
                    .border(1.5.dp, Tv.line, RoundedCornerShape(22.dp))
                    .padding(20.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun DialogIcon(icon: androidx.compose.ui.graphics.ImageBitmap?, fallback: Glyph, tint: Color, size: Dp = 54.dp) {
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.26f)),
        )
    } else {
        GlyphBadge(fallback, tint, size)
    }
}

// ---- app actions ----

@Composable
fun AppActionDialog(app: TvAppInfo, state: TvState, onDismiss: () -> Unit) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { firstFocus.requestFocus() }
    }
    TvDialog(onDismiss, width = 440.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DialogIcon(app.icon, Glyph.Box, Tv.blue)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Label(app.displayName, size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                Label(app.pkg, size = 11.sp, color = Tv.faint, maxLines = 1)
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(if (app.system) "系统应用" else "第三方应用", if (app.system) Tv.blue else Tv.violet)
                    if (!app.enabled) Pill("已停用", Tv.red)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (app.launchable) {
            TvButton(
                text = "打开应用",
                onClick = { state.openApp(app); onDismiss() },
                modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
                primary = true,
                glyph = Glyph.Play,
                height = 44.dp,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (!app.system) {
            TvButton(
                text = "卸载应用",
                onClick = { state.uninstallApp(app); onDismiss() },
                modifier = Modifier.fillMaxWidth().then(if (!app.launchable) Modifier.focusRequester(firstFocus) else Modifier),
                primary = false,
                glyph = Glyph.Trash,
                tone = Tv.red,
                height = 44.dp,
            )
            Spacer(Modifier.height(8.dp))
        }
        TvButton(
            text = "应用信息（系统设置）",
            onClick = { state.openAppDetails(app); onDismiss() },
            modifier = Modifier.fillMaxWidth().then(if (!app.launchable && app.system) Modifier.focusRequester(firstFocus) else Modifier),
            primary = false,
            glyph = Glyph.Info,
            height = 44.dp,
        )
        Spacer(Modifier.height(8.dp))
        TvButton(
            text = "取消",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            primary = false,
            height = 44.dp,
        )
    }
}

// ---- launcher actions ----

@Composable
fun LauncherDialog(launcher: LauncherInfo, state: TvState, onDismiss: () -> Unit) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { firstFocus.requestFocus() }
    }
    TvDialog(onDismiss, width = 440.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DialogIcon(launcher.icon, Glyph.Monitor, Tv.amber)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Label(launcher.displayName, size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                Label(launcher.component, size = 11.sp, color = Tv.faint, maxLines = 1)
                Spacer(Modifier.height(5.dp))
                if (launcher.isDefault) Pill("当前默认桌面", Tv.mint) else Pill("可设为默认桌面", Tv.amber)
            }
        }
        Spacer(Modifier.height(16.dp))
        if (!launcher.isDefault) {
            TvButton(
                text = "设为默认桌面",
                onClick = { state.setDefaultLauncher(launcher); onDismiss() },
                modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
                primary = true,
                glyph = Glyph.Home,
                height = 44.dp,
            )
            Spacer(Modifier.height(8.dp))
        }
        TvButton(
            text = "打开此桌面",
            onClick = { state.openLauncher(launcher); onDismiss() },
            modifier = Modifier.fillMaxWidth().then(if (launcher.isDefault) Modifier.focusRequester(firstFocus) else Modifier),
            primary = launcher.isDefault,
            glyph = Glyph.Play,
            height = 44.dp,
        )
        Spacer(Modifier.height(8.dp))
        TvButton(
            text = "应用信息（系统设置）",
            onClick = { state.openDetails(launcher.pkg); onDismiss() },
            modifier = Modifier.fillMaxWidth(),
            primary = false,
            glyph = Glyph.Info,
            height = 44.dp,
        )
        Spacer(Modifier.height(8.dp))
        TvButton(text = "取消", onClick = onDismiss, modifier = Modifier.fillMaxWidth(), primary = false, height = 44.dp)
    }
}

// ---- clean / boost result ----

@Composable
fun CleanResultDialog(result: CleanSummary, onDismiss: () -> Unit) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { firstFocus.requestFocus() }
    }
    TvDialog(onDismiss, width = 420.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphBadge(if (result.boost) Glyph.Bolt else Glyph.Trash, if (result.boost) Tv.mint else Tv.amber, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Label(if (result.boost) "一键加速完成" else "清理完成", size = 18.sp, weight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Label(if (result.boost) "已清理缓存并结束后台进程" else "已删除选中的垃圾项目", size = 11.sp, color = Tv.faint)
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Tv.bgSoft)
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Label(
                    if (result.boost) "+${fmtBytes(result.freedMemory)}" else fmtBytes(result.freedStorage),
                    size = 34.sp,
                    weight = FontWeight.Bold,
                    color = if (result.boost) Tv.mint else Tv.amber,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Label(if (result.boost) "可用内存增加" else "释放存储空间", size = 12.sp, color = Tv.dim)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (result.boost) {
            InfoRow("加速前可用内存", fmtBytes(result.beforeAvail))
            InfoRow("加速后可用内存", fmtBytes(result.afterAvail))
            InfoRow("处理后应用", "${result.removed} 个")
        } else {
            InfoRow("清理前剩余空间", fmtBytes(result.beforeFree))
            InfoRow("清理后剩余空间", fmtBytes(result.afterFree))
            InfoRow("已清理项目", "${result.removed} 项")
        }
        Spacer(Modifier.height(16.dp))
        TvButton(
            text = "好的",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
            primary = true,
            height = 44.dp,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Label(label, size = 12.sp, color = Tv.dim)
        Spacer(Modifier.weight(1f))
        Label(value, size = 12.sp, color = Tv.text, weight = FontWeight.SemiBold)
    }
}

// ---- online desktops ----

@Composable
fun OnlineDesktopsDialog(state: TvState, onDismiss: () -> Unit) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(150)
        runCatching { firstFocus.requestFocus() }
    }
    TvDialog(onDismiss, width = 860.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphBadge(Glyph.Download, Tv.amber, 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Label("在线桌面库", size = 18.sp, weight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Label("点「下载并安装」后会自动下载并打开系统安装器，用遥控器确认即可", size = 11.sp, color = Tv.faint, maxLines = 1)
            }
            TvButton("刷新", { state.fetchOnline(true) }, primary = false, glyph = Glyph.Refresh, height = 36.dp, fontSize = 12.sp, busy = state.onlineLoading)
            Spacer(Modifier.width(8.dp))
            TvButton("关闭", onDismiss, primary = false, height = 36.dp, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        when {
            state.onlineLoading && state.onlineReleases.isEmpty() -> {
                Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spinner(color = Tv.amber, size = 28.dp)
                        Spacer(Modifier.height(10.dp))
                        Label("正在读取各桌面项目的最新版本…", size = 13.sp, color = Tv.dim)
                    }
                }
            }
            state.onlineReleases.isEmpty() && state.onlineError != null -> {
                Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphIcon(Glyph.Warning, Tv.amber, 30.dp)
                        Spacer(Modifier.height(8.dp))
                        Label(state.onlineError.orEmpty(), size = 12.sp, color = Tv.dim, align = TextAlign.Center, maxLines = 3)
                        Spacer(Modifier.height(12.dp))
                        TvButton("重试", { state.fetchOnline(true) }, primary = true, glyph = Glyph.Refresh, height = 40.dp, fontSize = 12.sp)
                    }
                }
            }
            else -> {
                LazyColumn(
                    Modifier.fillMaxWidth().height(324.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(OnlineCatalog.all, key = { it.id }) { item ->
                        OnlineCard(
                            item = item,
                            state = state,
                            buttonModifier = if (item.id == OnlineCatalog.all.first().id) Modifier.focusRequester(firstFocus) else Modifier,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Label("桌面均来自 GitHub 开源项目；本工具只负责下载与打开系统安装器，不会修改系统文件。", size = 10.sp, color = Tv.faint, maxLines = 1)
    }
}

@Composable
private fun OnlineCard(item: OnlineItem, state: TvState, buttonModifier: Modifier = Modifier) {
    val release = state.onlineReleases[item.repo]
    val st = state.onlineStates[item.id]
    val icon = state.onlineIcons[item.id]
    val working = st?.working == true
    TvSurface(
        modifier = Modifier.fillMaxWidth().height(96.dp),
        onClick = null,
        shape = RoundedCornerShape(16.dp),
        bgColor = Tv.card,
        borderColor = Tv.line,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DialogIcon(icon, Glyph.Monitor, Tv.amber, 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(item.label, size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    Pill(item.tags, Tv.blue)
                    if (release != null) {
                        Spacer(Modifier.width(8.dp))
                        Label("最新 ${release.tag}", size = 10.sp, color = Tv.faint, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Label(item.intro, size = 11.sp, color = Tv.dim, maxLines = 2, lineHeight = 15.sp)
                if (st != null && st.detail.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Label(
                        st.detail,
                        size = 10.sp,
                        color = when {
                            st.failed -> Tv.red
                            st.done -> Tv.mint
                            else -> Tv.amberSoft
                        },
                        maxLines = 1,
                    )
                    if (working && st.progress > 0f) {
                        Spacer(Modifier.height(4.dp))
                        UsageBar(st.progress, Tv.amber, height = 4.dp)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            TvButton(
                text = when {
                    working -> "处理中"
                    st?.done == true -> "再次安装"
                    st?.failed == true -> "重试"
                    else -> "下载并安装"
                },
                onClick = { state.installOnline(item) },
                modifier = buttonModifier.width(148.dp),
                primary = true,
                glyph = if (working) null else Glyph.Download,
                height = 40.dp,
                fontSize = 13.sp,
                busy = working,
            )
        }
    }
}

// ---- about / help / reward ----

private val GUIDES = listOf(
    "遥控器操作：方向键移动焦点，确定键进入或确认，返回键回到首页或关闭弹窗。",
    "一键加速：清理本应用缓存并结束后台第三方应用进程，完成后对比可用内存变化。",
    "垃圾清理：建议先点「授权存储访问」，可扫描安装包、缩略图缓存和卸载残留；「安装包」默认不勾选，按需勾选后再清理。",
    "推送中心：进入页面即启动局域网服务，电视上显示二维码和地址；手机连接同一个 Wi-Fi，扫码或用浏览器输入地址，即可选择安装包或壁纸图片上传。",
    "推送安装包：上传完成后电视会弹出系统安装确认，用遥控器选择「安装」即可；首次使用需要在弹窗中允许本应用「安装未知应用」。",
    "推送壁纸：电视会自动把图片保存到相册壁纸目录并尝试设为系统壁纸；使用 Aerial 桌面时会直接收到并换好壁纸。",
    "应用管理：可打开应用、卸载第三方应用，或跳转到系统应用信息页；系统应用不提供卸载。",
    "桌面管理：选中任意桌面可将其设为默认（系统会再弹一次确认），也可在「在线桌面库」下载安装 Aerial TV、Halo TV、GenTV 等开源桌面。",
    "应用商店：收录 GitHub 上 20 款热门开源 TV 应用（SmartTube、Projectivy、OK影视、TV Bro 等），按 Stars 热门排名并支持分类筛选。点「安装」会自动匹配芯片架构，官网与 6 条加速线路同时下载、自动切换，下载完成后调起系统安装器，用遥控器确认即可；首次使用需允许本应用「安装未知应用」。",
    "网络说明：推送服务只监听局域网，文件不经过外网；如果手机打不开电视地址，请确认路由器未开启「AP 隔离」，或让手机和电视连接同一个热点。",
    "权限说明：存储访问、安装未知应用、默认桌面等敏感操作都会跳到系统页面由你确认，本工具不会静默修改系统。",
)

@Composable
fun AboutDialog(state: TvState, onDismiss: () -> Unit) {
    var page by remember { mutableStateOf(0) }
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(150)
        runCatching { closeFocus.requestFocus() }
    }
    TvDialog(onDismiss, width = 860.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphBadge(Glyph.Info, Tv.amber, 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Label("关于与帮助", size = 18.sp, weight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Label("乐享电视管家 TV端 ${BuildConfig.VERSION_NAME} · 直接运行在电视上的管理工具", size = 11.sp, color = Tv.faint, maxLines = 1)
            }
            FilterChip("设备诊断", page == 0) { page = 0 }
            Spacer(Modifier.width(6.dp))
            FilterChip("使用指南", page == 1) { page = 1 }
            Spacer(Modifier.width(6.dp))
            FilterChip("支持作者", page == 2) { page = 2 }
        }
        Spacer(Modifier.height(14.dp))

        Box(Modifier.fillMaxWidth().height(322.dp)) {
            when (page) {
                0 -> {
                    Column(Modifier.fillMaxSize()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Tv.bgSoft)
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                        ) {
                            Label(state.report(), size = 12.sp, color = Tv.dim, lineHeight = 19.sp)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TvButton(
                                text = "刷新报告",
                                onClick = { state.refreshStats(); state.loadApps(); state.loadLaunchers(true) },
                                primary = false,
                                glyph = Glyph.Refresh,
                                height = 40.dp,
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.width(10.dp))
                            when {
                                state.updateDownloading -> TvButton("下载中…", {}, primary = true, busy = true, height = 40.dp, fontSize = 12.sp)
                                state.updateReady -> TvButton(
                                    "安装更新 ${state.update?.version.orEmpty()}",
                                    { state.installUpdate() },
                                    primary = true,
                                    glyph = Glyph.Download,
                                    height = 40.dp,
                                    fontSize = 12.sp,
                                )
                                state.update != null -> TvButton(
                                    "下载更新 ${state.update?.version.orEmpty()}",
                                    { state.downloadUpdate() },
                                    primary = true,
                                    glyph = Glyph.Download,
                                    height = 40.dp,
                                    fontSize = 12.sp,
                                )
                                else -> TvButton(
                                    if (state.updateChecking) "检查中…" else "检查更新",
                                    { state.checkUpdate(true) },
                                    primary = false,
                                    glyph = Glyph.Refresh,
                                    height = 40.dp,
                                    fontSize = 12.sp,
                                    busy = state.updateChecking,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.weight(1f)) {
                                val err = state.updateError
                                val note = state.updateNote
                                when {
                                    err != null -> Label(err, size = 11.sp, color = Tv.red, maxLines = 1)
                                    note != null -> Label(
                                        note,
                                        size = 11.sp,
                                        color = if (state.update != null) Tv.amberSoft else Tv.mint,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            TvButton(
                                text = "关闭",
                                onClick = onDismiss,
                                modifier = Modifier.focusRequester(closeFocus),
                                primary = false,
                                height = 40.dp,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
                1 -> {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Tv.bgSoft)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        GUIDES.forEachIndexed { index, text ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Box(
                                    Modifier
                                        .size(18.dp)
                                        .background(Tv.amber.copy(alpha = 0.16f), RoundedCornerShape(50)),
                                    contentAlignment = Alignment.Center,
                                ) { Label("${index + 1}", size = 10.sp, color = Tv.amberSoft, weight = FontWeight.Bold) }
                                Spacer(Modifier.width(9.dp))
                                Label(text, size = 12.sp, color = Tv.dim, lineHeight = 18.sp, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                else -> {
                    Row(
                        Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Tv.bgSoft)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .height(278.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .padding(6.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.author_reward_code),
                                contentDescription = "微信赞赏码",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.height(266.dp),
                            )
                        }
                        Spacer(Modifier.width(20.dp))
                        Column(Modifier.weight(1f)) {
                            Label("支持作者", size = 18.sp, weight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Label("乐享电视管家 TV端 · 版本 ${BuildConfig.VERSION_NAME}", size = 12.sp, color = Tv.dim)
                            Spacer(Modifier.height(4.dp))
                            Label("如果这个工具帮你把电视收拾得更顺手，欢迎扫码赞赏支持，你的心意是我继续更新的动力。", size = 12.sp, color = Tv.dim, lineHeight = 19.sp)
                            Spacer(Modifier.height(14.dp))
                            Label("作者抖音：🌈XUEZHITONG", size = 12.sp, color = Tv.amberSoft, weight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            Label("项目地址：github.com/tonexue/LexiangTV-Toolkit", size = 11.sp, color = Tv.faint)
                            Spacer(Modifier.height(14.dp))
                            Label("用手机微信扫左侧赞赏码即可；本页面不会自动跳转或联网。", size = 10.sp, color = Tv.faint, lineHeight = 15.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label("乐享电视管家 TV端 1.0.0 · 抖音ID：🌈XUEZHITONG", size = 10.sp, color = Tv.faint, maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (page != 0) {
                TvButton("关闭", onDismiss, modifier = Modifier.focusRequester(closeFocus), primary = false, height = 36.dp, fontSize = 12.sp)
            }
        }
    }
}
