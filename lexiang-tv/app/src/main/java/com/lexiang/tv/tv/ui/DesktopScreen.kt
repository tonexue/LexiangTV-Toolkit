package com.lexiang.tv.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tv.core.LauncherInfo
import com.lexiang.tv.tv.core.TvState
import kotlinx.coroutines.delay

@Composable
fun DesktopScreen(state: TvState, onOpenOnline: () -> Unit) {
    var actionLauncher by remember { mutableStateOf<LauncherInfo?>(null) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { firstFocus.requestFocus() }
    }

    val launchers = state.launchers
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp)
            .padding(top = 6.dp, bottom = 16.dp),
    ) {
        Column(Modifier.width(288.dp).fillMaxHeight()) {
            TvCard(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    SectionTitle("当前默认桌面", "按主页键进入")
                    Spacer(Modifier.height(14.dp))
                    val def = launchers.firstOrNull { it.isDefault }
                    if (def != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (def.icon != null) {
                                Image(
                                    bitmap = def.icon,
                                    contentDescription = def.label,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                                )
                            } else {
                                GlyphBadge(Glyph.Monitor, Tv.amber, 48.dp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Label(def.displayName, size = 17.sp, weight = FontWeight.Bold, maxLines = 1)
                                Spacer(Modifier.height(3.dp))
                                Label(def.component, size = 9.sp, color = Tv.faint, maxLines = 1)
                            }
                        }
                    } else {
                        Label("未设置默认桌面", size = 16.sp, weight = FontWeight.Bold, color = Tv.amberSoft)
                        Spacer(Modifier.height(4.dp))
                        Label("按遥控器主页键时会弹出桌面选择", size = 11.sp, color = Tv.dim, maxLines = 2)
                    }
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Tv.line))
                    Spacer(Modifier.height(12.dp))
                    Label(
                        if (launchers.isEmpty()) "正在检测可用的桌面应用…" else "共检测到 ${launchers.size} 个可作桌面的应用",
                        size = 12.sp,
                        color = Tv.dim,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(8.dp))
                    Label(
                        "选中右侧任意桌面后，可将其设为默认或直接打开。部分品牌电视会再弹一次系统确认，用遥控器确认即可。",
                        size = 10.sp,
                        color = Tv.faint,
                        lineHeight = 15.sp,
                        maxLines = 4,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            TvButton(
                text = "系统桌面设置",
                onClick = { state.openSystemHomeSettings() },
                modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
                primary = true,
                glyph = Glyph.Monitor,
            )
            Spacer(Modifier.height(9.dp))
            TvButton(
                text = "在线桌面库（下载安装）",
                onClick = onOpenOnline,
                modifier = Modifier.fillMaxWidth(),
                primary = false,
                glyph = Glyph.Download,
            )
        }
        Spacer(Modifier.width(18.dp))

        Column(Modifier.weight(1f).fillMaxHeight()) {
            SectionTitle("已安装的桌面", if (state.launchersLoading) "检测中…" else "确定键选择操作")
            Spacer(Modifier.height(10.dp))
            when {
                launchers.isEmpty() && state.launchersLoading -> {
                    TvCard(Modifier.fillMaxWidth().weight(1f)) {
                        Column(
                            Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Spinner(color = Tv.amber, size = 28.dp)
                            Spacer(Modifier.height(10.dp))
                            Label("正在检测电视上的桌面应用…", size = 13.sp, color = Tv.dim)
                        }
                    }
                }
                launchers.isEmpty() -> {
                    TvCard(Modifier.fillMaxWidth().weight(1f)) {
                        Column(
                            Modifier.fillMaxSize().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            GlyphIcon(Glyph.Warning, Tv.amber, 30.dp)
                            Spacer(Modifier.height(10.dp))
                            Label("没有检测到可用的桌面应用", size = 14.sp, weight = FontWeight.SemiBold)
                            Spacer(Modifier.height(5.dp))
                            Label("可以到「在线桌面库」下载安装 Aerial TV / Halo TV 等桌面", size = 12.sp, color = Tv.faint, maxLines = 2)
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(launchers, key = { it.component }) { launcher ->
                            LauncherRow(launcher) { actionLauncher = launcher }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Label("安装新桌面后回到此页会自动刷新；设为默认后，按遥控器主页键即可验证。", size = 10.sp, color = Tv.faint, maxLines = 1)
        }
    }

    actionLauncher?.let { launcher ->
        LauncherDialog(launcher, state) { actionLauncher = null }
    }
}

@Composable
private fun LauncherRow(launcher: LauncherInfo, onClick: () -> Unit) {
    TvSurface(
        modifier = Modifier.fillMaxWidth().height(70.dp),
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        bgColor = Tv.card,
        borderColor = if (launcher.isDefault) Tv.mint.copy(alpha = 0.45f) else Tv.line,
        focusScale = 1.02f,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (launcher.icon != null) {
                Image(
                    bitmap = launcher.icon,
                    contentDescription = launcher.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)),
                )
            } else {
                GlyphBadge(Glyph.Monitor, if (focused) Tv.amber else Tv.blue, 42.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Label(launcher.displayName, size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                Label(launcher.component, size = 10.sp, color = Tv.faint, maxLines = 1)
            }
            if (launcher.isDefault) {
                Pill("当前默认", Tv.mint)
            } else {
                Label("点击操作", size = 11.sp, color = if (focused) Tv.amberSoft else Tv.faint, maxLines = 1)
            }
            Spacer(Modifier.width(8.dp))
            GlyphIcon(Glyph.ChevronRight, if (focused) Tv.amber else Tv.line, 18.dp)
        }
    }
}
