package com.lexiang.tv.tv.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tv.core.SysOps
import com.lexiang.tv.tv.core.TvState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class Tab(val label: String, val glyph: Glyph)

private val tabs = listOf(
    Tab("首页", Glyph.Tv),
    Tab("清理", Glyph.Trash),
    Tab("应用", Glyph.Grid),
    Tab("桌面", Glyph.Monitor),
    Tab("推送", Glyph.Upload),
    Tab("商城", Glyph.Git),
)

@Composable
fun TvApp(state: TvState) {
    val context = LocalContext.current
    var aboutOpen by remember { mutableStateOf(false) }
    var onlineOpen by remember { mutableStateOf(false) }
    var lastTab by remember { mutableStateOf(-1) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        state.refreshFileAccess()
    }
    val requestFileAccess: () -> Unit = {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            state.notify(SysOps.openAllFilesSettings(context))
        } else {
            permLauncher.launch(
                arrayOf(
                    android.Manifest.permission.READ_EXTERNAL_STORAGE,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ),
            )
        }
    }

    // Per-tab lazy loading and server lifetime. The upload server only runs while the push page is open.
    LaunchedEffect(state.tab) {
        if (lastTab == 4 && state.tab != 4) state.stopPushServer()
        if (lastTab == 5 && state.tab != 5) state.stopMarketInput()
        lastTab = state.tab
        when (state.tab) {
            1 -> {
                state.refreshFileAccess()
                if (!state.scannedOnce && !state.scanningJunk) state.scanJunk()
            }
            2 -> state.loadApps()
            3 -> state.loadLaunchers(force = true)
            4 -> state.startPushServer()
            5 -> state.loadMarket()
        }
    }

    BackHandler(enabled = state.tab != 0) { state.tab = 0 }

    Box(Modifier.fillMaxSize().background(Tv.bg)) {
        // Ambient warm glow behind the top-left corner, subtle on a big screen.
        Box(
            Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Tv.amber.copy(alpha = 0.10f), Tv.bg.copy(alpha = 0f)),
                    ),
                ),
        )

        Column(Modifier.fillMaxSize()) {
            TopBar(
                state = state,
                onAbout = {
                    aboutOpen = true
                    if (state.apps.isEmpty()) state.loadApps()
                    if (state.launchers.isEmpty()) state.loadLaunchers()
                },
            )
            Box(Modifier.weight(1f)) {
                when (state.tab) {
                    0 -> HomeScreen(
                        state = state,
                        onAbout = {
                            aboutOpen = true
                            if (state.apps.isEmpty()) state.loadApps()
                            if (state.launchers.isEmpty()) state.loadLaunchers()
                        },
                    )
                    1 -> CleanScreen(state = state, onRequestPermission = requestFileAccess)
                    2 -> AppsScreen(state)
                    3 -> DesktopScreen(state, onOpenOnline = { onlineOpen = true; state.fetchOnline() })
                    4 -> PushScreen(state)
                    5 -> StoreScreen(state)
                }
            }
        }

        // Toast
        state.toast?.let { text ->
            LaunchedEffect(text) {
                delay(2600)
                if (state.toast == text) state.toast = null
            }
            Box(Modifier.fillMaxSize().padding(bottom = 18.dp), contentAlignment = Alignment.BottomCenter) {
                Box(
                    Modifier
                        .background(Color(0xF21B2336), RoundedCornerShape(50))
                        .border(1.dp, Tv.amber.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Label(text, size = 13.sp, color = Tv.text, weight = FontWeight.Medium, maxLines = 2)
                }
            }
        }

        if (onlineOpen) {
            OnlineDesktopsDialog(state) { onlineOpen = false }
        }
        if (aboutOpen) {
            AboutDialog(state) { aboutOpen = false }
        }
        state.cleanResult?.let { result ->
            CleanResultDialog(result) { state.cleanResult = null }
        }
    }
}

@Composable
private fun TopBar(state: TvState, onAbout: () -> Unit) {
    var clock by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            delay(20_000)
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(Brush.linearGradient(listOf(Tv.amber, Color(0xFFD26316))), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.Tv, Color.White, 18.dp) }
            Spacer(Modifier.width(9.dp))
            Column {
                Label("乐享电视管家", size = 16.sp, weight = FontWeight.Bold, maxLines = 1)
                Label("TV端 1.0", size = 9.sp, color = Tv.amberSoft, letterSpacing = 0.8.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.width(18.dp))

        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = state.tab == index
                TvSurface(
                    modifier = Modifier.weight(1f).height(38.dp),
                    onClick = { state.tab = index },
                    shape = RoundedCornerShape(50),
                    bgColor = if (selected) Tv.amber else Tv.card,
                    borderColor = if (selected) Tv.amber else Tv.line,
                    focusedBorder = if (selected) Color.White else Tv.amber,
                    focusScale = 1.06f,
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(
                            tab.glyph,
                            if (selected) Color.White else if (focused) Tv.text else Tv.dim,
                            15.dp,
                        )
                        Spacer(Modifier.width(5.dp))
                        Label(
                            tab.label,
                            size = 13.sp,
                            weight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else if (focused) Tv.text else Tv.dim,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .background(Tv.card, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(Glyph.Wifi, if (state.device?.ip == "未联网") Tv.red else Tv.mint, 13.dp)
                Spacer(Modifier.width(5.dp))
                Label(state.device?.ip ?: "…", size = 11.sp, color = Tv.dim, maxLines = 1)
            }
            Spacer(Modifier.width(8.dp))
            Label(clock, size = 12.sp, color = Tv.faint, maxLines = 1)
            Spacer(Modifier.width(10.dp))
            TvButton("关于", onClick = onAbout, primary = false, glyph = Glyph.Info, height = 36.dp, fontSize = 12.sp)
        }
    }
}
