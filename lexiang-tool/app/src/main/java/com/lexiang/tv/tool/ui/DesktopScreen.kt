package com.lexiang.tv.tool.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.DesktopCatalog
import com.lexiang.tv.tool.core.ToolState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Desktop centre: the current launcher + curated online desktops + guard, per the new UI spec. */
@Composable
fun DesktopScreen(
    state: ToolState,
    scope: CoroutineScope,
    onDesktop: (String) -> Unit,
    onOnlineDesktops: () -> Unit,
    onCandidates: () -> Unit,
    onTab: (Int) -> Unit,
) {
    val info = state.info
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 24.dp),
    ) {
        Label("桌面中心", size = 26.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Label("换一个顺手的桌面，换完自动守护", size = 12.sp, color = Ink.dim)

        Spacer(Modifier.height(20.dp))
        // Current launcher hero card.
        Box(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(listOf(Ink.violet, Ink.blue)),
                    RoundedCornerShape(20.dp),
                )
                .padding(17.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center,
                ) { GlyphIcon(Glyph.Monitor, Color.White, 22.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Label("当前桌面", size = 10.sp, color = Color.White.copy(alpha = 0.85f))
                    Spacer(Modifier.height(4.dp))
                    Label(
                        when {
                            info == null -> "未连接电视"
                            info.desktopInstalled -> info.homeName
                            info.home.isBlank() && info.desktopPackages.isEmpty() -> "读取中…"
                            else -> "原厂桌面"
                        },
                        size = 17.sp,
                        weight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Box(
                    Modifier
                        .background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Label(
                        if (state.guard.enabled) "守护中" else if (info?.desktopInstalled == true) "运行中" else "未启用",
                        size = 10.sp,
                        color = Color.White,
                        weight = FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionTitle("精选桌面", "GitHub 持续更新")
        Spacer(Modifier.height(12.dp))

        if (!state.isConnected) {
            Card(Modifier.fillMaxWidth().clickable { onTab(0) }) {
                Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GlyphIcon(Glyph.Link, Ink.faint, 26.dp)
                    Spacer(Modifier.height(10.dp))
                    Label("先连接电视", size = 13.sp, weight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Label("连上后即可一键安装桌面", size = 10.sp, color = Ink.faint)
                    Spacer(Modifier.height(12.dp))
                    GhostButton("去连接", Modifier.width(120.dp)) { onTab(0) }
                }
            }
        } else {
            // "Discover more" entry first.
            Card(Modifier.fillMaxWidth().clickable(onClick = onOnlineDesktops)) {
                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .background(Ink.amber.copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(Glyph.Spark, Ink.amber, 19.dp) }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Label("发现更多桌面", size = 13.sp, weight = FontWeight.SemiBold)
                        Spacer(Modifier.height(3.dp))
                        Label("GitHub 在线桌面库", size = 10.sp, color = Ink.faint, maxLines = 1)
                    }
                    GlyphIcon(Glyph.ArrowRight, Ink.faint, 15.dp)
                }
            }
            Spacer(Modifier.height(10.dp))

            DesktopCatalog.specs.forEach { spec ->
                val release = state.releases[spec.id]
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .background(
                                    (if (spec.id == "aerial") Ink.blue else Ink.violet).copy(alpha = 0.13f),
                                    RoundedCornerShape(12.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) { GlyphIcon(Glyph.Git, if (spec.id == "aerial") Ink.blue else Ink.violet, 19.dp) }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Label(spec.label, size = 13.sp, weight = FontWeight.SemiBold)
                            Spacer(Modifier.height(3.dp))
                            Label(spec.note, size = 10.sp, color = Ink.faint, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            Label(
                                release?.let { "${it.tag} · ${it.assets.size} 个安装包" } ?: "点击检查最新版本",
                                size = 9.sp,
                                color = if (release == null) Ink.amberSoft else Ink.dim,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .background(Ink.amber.copy(alpha = 0.14f), RoundedCornerShape(50))
                                .clickable { onDesktop(spec.id) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) { Label("安装", size = 11.sp, color = Ink.amberSoft, weight = FontWeight.Medium) }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            if (state.releaseError != null) {
                Label(state.releaseError.orEmpty(), size = 9.sp, color = Ink.red, lineHeight = 13.sp)
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionTitle("桌面守护", "防止被原厂桌面抢回")
        Spacer(Modifier.height(12.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(15.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .background(Ink.mint.copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(Glyph.Shield, Ink.mint, 19.dp) }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Label("主页被抢回时自动恢复", size = 13.sp, weight = FontWeight.SemiBold)
                        Spacer(Modifier.height(3.dp))
                        Label(
                            state.guardTarget?.displayLabel ?: "支持任意第三方桌面",
                            size = 10.sp,
                            color = if (state.guardTarget == null) Ink.amberSoft else Ink.mint,
                        )
                    }
                    GhostButton(
                        if (state.guard.enabled) "关闭" else "开启",
                        Modifier.width(62.dp),
                    ) { if (state.guard.enabled) state.stopGuard() else state.startGuard() }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    GhostButton("选择桌面", Modifier.weight(1f)) {
                        scope.launch { state.detectGuardTargets() }
                        onCandidates()
                    }
                    GhostButton("无障碍设置", Modifier.weight(1f)) {
                        scope.launch { state.openAccessibilitySettings() }
                    }
                }
                if (state.guard.enabled) {
                    Spacer(Modifier.height(10.dp))
                    Label(
                        "${state.guard.label} · ${state.guard.lastCheck} · 已恢复 ${state.guard.restores} 次",
                        size = 10.sp,
                        color = Ink.mint,
                    )
                }
            }
        }
    }
}
