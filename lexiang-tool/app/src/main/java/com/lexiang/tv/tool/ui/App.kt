package com.lexiang.tv.tool.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.ToolState

private data class Tab(val label: String, val glyph: Glyph)

private val tabs = listOf(
    Tab("首页", Glyph.Tv),
    Tab("清理", Glyph.Trash),
    Tab("推送", Glyph.Picture),
    Tab("应用", Glyph.Grid),
)

@Composable
fun LexiangApp() {
    val context = LocalContext.current
    val state = remember { ToolState(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var guide by remember { mutableStateOf(false) }
    var remote by remember { mutableStateOf(false) }
    var desktopFocus by remember { mutableStateOf<String?>(null) }
    var showCandidates by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }
    var onlineDesktops by remember { mutableStateOf(false) }
    var githubApps by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        state.pickWallpaper(uri)
    }
    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        state.pickApk(uri)
    }

    LaunchedEffect(state.tab, state.isConnected) {
        when (state.tab) {
            1 -> if (state.isConnected && !state.scannedOnce && !state.scanningJunk) state.scanJunk()
            3 -> if (state.isConnected && state.apps.isEmpty() && !state.appsLoading) state.loadApps()
        }
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { state.disconnect() }
    }

    Box(Modifier.fillMaxSize().background(Ink.bg)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(280.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Ink.amber.copy(alpha = 0.10f), Ink.bg.copy(alpha = 0f)),
                    ),
                ),
        )

        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (state.tab) {
                    0 -> HomeScreen(
                        state = state,
                        scope = scope,
                        onGuide = { guide = true },
                        onRemote = { remote = true },
                        onTab = { state.tab = it },
                        onDesktop = { desktopFocus = it },
                        onOnlineDesktops = { onlineDesktops = true },
                        onGithubApps = { githubApps = true },
                        onCandidates = { showCandidates = true },
                        onReport = { showReport = true },
                        onLogs = { showLogs = true },
                    )
                    1 -> CleanScreen(state, scope) { state.tab = it }
                    2 -> PushScreen(
                        state = state,
                        scope = scope,
                        onPickImage = { imagePicker.launch(arrayOf("image/*")) },
                        onPickApk = {
                            apkPicker.launch(
                                arrayOf(
                                    "application/vnd.android.package-archive",
                                    "application/octet-stream",
                                ),
                            )
                        },
                    )
                    else -> AppsScreen(state, scope) { state.tab = it }
                }
            }
            BottomBar(state.tab) { state.tab = it }
        }

        Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.TopCenter) {
            ToastHost(state.toast) { state.toast = null }
        }

        if (guide) GuideSheet { guide = false }
        if (remote) RemoteSheet(state, scope) { remote = false }
        desktopFocus?.let { focus -> DesktopSheet(state, scope, focus) { desktopFocus = null } }
        if (onlineDesktops) OnlineDesktopSheet(state, scope) { onlineDesktops = false }
        if (githubApps) GithubAppSearchSheet(state, scope) { githubApps = false }
        if (showCandidates) HomeCandidatesSheet(state, scope) { showCandidates = false }
        if (showReport) ReportSheet(state) { showReport = false }
        if (showLogs) LogsSheet(state) { showLogs = false }

        state.cleanResult?.let { result ->
            CleanResultSheet(result) { state.cleanResult = null }
        }
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Ink.line.copy(alpha = 0.7f)),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .background(Ink.bg)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            tabs.forEachIndexed { index, tab ->
                val active = selected == index
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { onSelect(index) }
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GlyphIcon(tab.glyph, if (active) Ink.amber else Ink.faint, 20.dp)
                    Spacer(Modifier.height(4.dp))
                    Label(
                        tab.label,
                        size = 9.sp,
                        color = if (active) Ink.amber else Ink.faint,
                        weight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .size(if (active) 4.dp else 0.dp)
                            .background(Ink.amber, CircleShape),
                    )
                }
            }
        }
    }
}
