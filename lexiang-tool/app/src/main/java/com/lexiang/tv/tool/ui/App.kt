package com.lexiang.tv.tool.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.R
import com.lexiang.tv.tool.core.ToolState

private data class Tab(val label: String, val glyph: Glyph)

/** The redesigned 5-tab information architecture from the new UI spec. */
private val tabs = listOf(
    Tab("首页", Glyph.Tv),
    Tab("清理", Glyph.Trash),
    Tab("桌面", Glyph.Monitor),
    Tab("应用", Glyph.Grid),
    Tab("我的", Glyph.Person),
)

@Composable
fun LexiangApp() {
    val context = LocalContext.current
    val state = remember { ToolState(context.applicationContext) }
    val scope = rememberCoroutineScope()

    // Sheet / overlay flags. Each maps to one capability of the original app.
    var guide by remember { mutableStateOf(false) }
    var remote by remember { mutableStateOf(false) }
    var desktopFocus by remember { mutableStateOf<String?>(null) }
    var showCandidates by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }
    var onlineDesktops by remember { mutableStateOf(false) }
    var marketOpen by remember { mutableStateOf(false) }
    var themeSheet by remember { mutableStateOf(false) }
    var rewardSheet by remember { mutableStateOf(false) }
    var pushOpen by remember { mutableStateOf(false) }

    // Keep OS night mode current so "follow system" reacts to live changes.
    val systemDark = isSystemInDarkTheme()
    SideEffect { ThemeSettings.setSystemDark(systemDark) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        state.pickWallpaper(uri)
    }
    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        state.pickApk(uri)
    }

    // Lazy-load on demand. Index 1 = clean, 3 = apps (unchanged from the original mapping).
    LaunchedEffect(state.tab, state.isConnected) {
        when (state.tab) {
            1 -> if (state.isConnected && !state.scannedOnce && !state.scanningJunk) state.scanJunk()
            3 -> if (state.isConnected && state.apps.isEmpty() && !state.appsLoading) state.loadApps()
        }
    }

    DisposableEffect(Unit) { onDispose { state.disconnect() } }

    // Resume an install that was paused while the owner granted "安装未知应用".
    val activity = context as? ComponentActivity
    DisposableEffect(activity, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) state.onResume()
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    Box(Modifier.fillMaxSize().background(Ink.bg)) {
        // Soft ambient glow behind the content.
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
                        onGithubApps = { marketOpen = true },
                        onPush = { pushOpen = true },
                        onTheme = { themeSheet = true },
                        onReward = { rewardSheet = true },
                    )
                    1 -> CleanScreen(state, scope) { state.tab = it }
                    2 -> DesktopScreen(
                        state = state,
                        scope = scope,
                        onDesktop = { desktopFocus = it },
                        onOnlineDesktops = { onlineDesktops = true },
                        onCandidates = { showCandidates = true },
                        onTab = { state.tab = it },
                    )
                    3 -> AppsScreen(state, scope) { state.tab = it }
                    4 -> ProfileScreen(
                        state = state,
                        scope = scope,
                        onTheme = { themeSheet = true },
                        onReward = { rewardSheet = true },
                        onReport = { showReport = true },
                        onLogs = { showLogs = true },
                        onGuide = { guide = true },
                        onGithubApps = { marketOpen = true },
                        onTab = { state.tab = it },
                    )
                }
            }
            BottomBar(state.tab) { state.tab = it }
        }

        Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.TopCenter) {
            ToastHost(state.toast) { state.toast = null }
        }

        // Push page: a full screen reached from the home tool grid, not a tab.
        if (pushOpen) {
            PushPage(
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
                onBack = { pushOpen = false },
            )
        }

        if (guide) GuideSheet { guide = false }
        if (remote) RemoteSheet(state, scope) { remote = false }
        desktopFocus?.let { focus -> DesktopSheet(state, scope, focus) { desktopFocus = null } }
        if (onlineDesktops) OnlineDesktopSheet(state, scope) { onlineDesktops = false }
        if (marketOpen) MarketPage(state, scope) { marketOpen = false }
        if (showCandidates) HomeCandidatesSheet(state, scope) { showCandidates = false }
        if (showReport) ReportSheet(state) { showReport = false }
        if (showLogs) LogsSheet(state) { showLogs = false }
        if (themeSheet) ThemeSheet { themeSheet = false }
        if (rewardSheet) RewardSheet { rewardSheet = false }

        state.cleanResult?.let { result -> CleanResultSheet(result) { state.cleanResult = null } }
    }
}

/** Full-screen wrapper so PushScreen stays reachable without occupying a tab. */
@Composable
private fun PushPage(
    state: ToolState,
    scope: kotlinx.coroutines.CoroutineScope,
    onPickImage: () -> Unit,
    onPickApk: () -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Ink.bg)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .background(Ink.card, RoundedCornerShape(12.dp))
                    .border(1.dp, Ink.line, RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.ChevronLeft, Ink.text, 20.dp) }
            Spacer(Modifier.width(12.dp))
            Label("推送到电视", size = 16.sp, weight = FontWeight.SemiBold)
        }
        Box(Modifier.weight(1f)) {
            PushScreen(state, scope, onPickImage, onPickApk)
        }
    }
}

/** Floating capsule bottom navigation, matching the new UI spec. */
@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(Ink.bg)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Ink.card, RoundedCornerShape(50))
                .border(1.dp, Ink.line, RoundedCornerShape(50))
                .padding(horizontal = 5.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, tab ->
                val active = selected == index
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(if (active) Ink.amber else Color.Transparent, RoundedCornerShape(50))
                        .clickable { onSelect(index) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GlyphIcon(tab.glyph, if (active) Color.White else Ink.faint, 19.dp)
                    Spacer(Modifier.height(3.dp))
                    Label(
                        tab.label,
                        size = 9.sp,
                        color = if (active) Color.White else Ink.faint,
                        weight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** Author appreciation sheet: the reward QR code with the requested caption. */
@Composable
fun RewardSheet(onDismiss: () -> Unit) {
    Sheet(onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SheetHeader("支持作者", "你的心意，是我继续更新的动力", onDismiss)
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White, RoundedCornerShape(18.dp))
            ) {
                Image(
                    painter = painterResource(R.drawable.author_reward_code),
                    contentDescription = "赞赏码",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(16.dp))
            Label("随心赞赏 心意收下了", size = 15.sp, weight = FontWeight.SemiBold, color = Ink.amber)
            Spacer(Modifier.height(6.dp))
            Label("微信赞赏码 · 长按图片保存，或截图后用微信扫一扫", size = 11.sp, color = Ink.faint)
            Spacer(Modifier.height(24.dp))
        }
    }
}
