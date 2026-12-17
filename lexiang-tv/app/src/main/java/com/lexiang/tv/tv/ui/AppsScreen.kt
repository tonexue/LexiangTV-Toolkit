package com.lexiang.tv.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tv.core.TvAppInfo
import com.lexiang.tv.tv.core.TvState
import kotlinx.coroutines.delay

@Composable
fun AppsScreen(state: TvState) {
    var actionApp by remember { mutableStateOf<TvAppInfo?>(null) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { firstFocus.requestFocus() }
    }

    val all = state.apps
    val third = all.count { !it.system }
    val system = all.count { it.system }
    val shown = remember(all, state.appFilter) {
        when (state.appFilter) {
            1 -> all.filter { !it.system }
            2 -> all.filter { it.system }
            else -> all
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp)
            .padding(top = 6.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip("全部 ${all.size}", state.appFilter == 0, Modifier.focusRequester(firstFocus)) { state.appFilter = 0 }
            Spacer(Modifier.width(8.dp))
            FilterChip("第三方 $third", state.appFilter == 1) { state.appFilter = 1 }
            Spacer(Modifier.width(8.dp))
            FilterChip("系统 $system", state.appFilter == 2) { state.appFilter = 2 }
            Spacer(Modifier.weight(1f))
            Label("方向键移动 · 确定键打开操作", size = 11.sp, color = Tv.faint, maxLines = 1)
            Spacer(Modifier.width(12.dp))
            TvButton("刷新", { state.loadApps(true) }, primary = false, glyph = Glyph.Refresh, height = 36.dp, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))

        when {
            state.appsLoading && all.isEmpty() -> {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spinner(color = Tv.amber, size = 30.dp)
                        Spacer(Modifier.height(12.dp))
                        Label("正在读取电视上的应用…", size = 13.sp, color = Tv.dim)
                    }
                }
            }
            shown.isEmpty() -> {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Label("这个分类下没有应用", size = 13.sp, color = Tv.faint)
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    items(shown, key = { it.pkg }) { app ->
                        AppTile(app) { actionApp = app }
                    }
                }
            }
        }
    }

    actionApp?.let { app ->
        AppActionDialog(app, state) { actionApp = null }
    }
}

@Composable
fun FilterChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvSurface(
        modifier = modifier.height(36.dp),
        onClick = onClick,
        shape = RoundedCornerShape(50),
        bgColor = if (selected) Tv.amber else Tv.card,
        borderColor = if (selected) Tv.amber else Tv.line,
        focusedBorder = if (selected) Color.White else Tv.amber,
        focusScale = 1.05f,
        contentAlignment = Alignment.Center,
    ) { focused ->
        Box(Modifier.padding(horizontal = 15.dp), contentAlignment = Alignment.Center) {
            Label(
                text,
                size = 12.sp,
                weight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else if (focused) Tv.text else Tv.dim,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AppTile(app: TvAppInfo, onClick: () -> Unit) {
    TvSurface(
        modifier = Modifier.fillMaxWidth().height(84.dp),
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        bgColor = Tv.card,
        borderColor = Tv.line,
        focusScale = 1.04f,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (app.icon != null) {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)),
                )
            } else {
                GlyphBadge(Glyph.Box, Tv.blue, 42.dp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Label(app.displayName, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                Label(if (app.system) "系统应用" else "第三方应用", size = 10.sp, color = if (focused) Tv.dim else Tv.faint, maxLines = 1)
            }
        }
    }
}
