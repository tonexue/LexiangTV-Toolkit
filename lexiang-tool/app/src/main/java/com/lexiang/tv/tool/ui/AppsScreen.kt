package com.lexiang.tv.tool.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.ToolState
import com.lexiang.tv.tool.core.TvApp
import com.lexiang.tv.tool.core.TvOps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** Decodes the 64x64 PNG the TV probe sent us; null means "draw the letter fallback". */
@Composable
private fun rememberAppIcon(png: ByteArray?): ImageBitmap? = remember(png) {
    png?.let { bytes ->
        runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
}

@Composable
fun AppsScreen(state: ToolState, scope: CoroutineScope, onTab: (Int) -> Unit) {
    var selected by remember { mutableStateOf<TvApp?>(null) }
    var confirmUninstall by remember { mutableStateOf<TvApp?>(null) }
    var search by remember { mutableStateOf("") }

    val filtered = state.apps.filter { app ->
        val byFilter = when (state.appFilter) {
            1 -> !app.system
            2 -> app.system
            else -> true
        }
        val byQuery = search.isBlank() ||
            app.displayName.contains(search.trim(), ignoreCase = true) ||
            app.pkg.contains(search.trim(), ignoreCase = true)
        byFilter && byQuery
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 18.dp).padding(top = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label("电视应用", size = 24.sp, weight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Label(
                        if (state.apps.isEmpty()) "读取电视上的应用列表" else "共 ${state.apps.size} 个 · 第三方 ${state.apps.count { !it.system }}",
                        size = 11.sp,
                        color = Ink.dim,
                    )
                }
                Box(
                    Modifier
                        .size(36.dp)
                        .background(Ink.cardHigh, RoundedCornerShape(12.dp))
                        .border(1.dp, Ink.line, RoundedCornerShape(12.dp))
                        .clickable { scope.launch { state.loadApps() } },
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.appsLoading) Spinner(size = 14.dp) else GlyphIcon(Glyph.Refresh, Ink.dim, 16.dp)
                }
            }

            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(Ink.bgSoft, RoundedCornerShape(13.dp))
                    .border(1.dp, Ink.line, RoundedCornerShape(13.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(Glyph.Search, Ink.faint, 15.dp)
                    Spacer(Modifier.width(9.dp))
                    Box(Modifier.weight(1f)) {
                        if (search.isEmpty()) Label("搜索应用名或包名", size = 12.sp, color = Ink.faint)
                        BasicTextField(
                            value = search,
                            onValueChange = { search = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Ink.text, fontSize = 13.sp),
                            cursorBrush = SolidColor(Ink.amber),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip("全部", state.appFilter == 0) { state.appFilter = 0 }
                FilterChip("第三方", state.appFilter == 1) { state.appFilter = 1 }
                FilterChip("系统", state.appFilter == 2) { state.appFilter = 2 }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (!state.isConnected) {
            Box(Modifier.fillMaxSize().padding(18.dp)) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphIcon(Glyph.Grid, Ink.faint, 26.dp)
                        Spacer(Modifier.height(10.dp))
                        Label("先连接电视", size = 13.sp, weight = FontWeight.Medium)
                        Spacer(Modifier.height(4.dp))
                        Label("连上后才能查看和管理电视上的应用", size = 10.sp, color = Ink.faint)
                        Spacer(Modifier.height(12.dp))
                        GhostButton("去连接", Modifier.width(120.dp)) { onTab(0) }
                    }
                }
            }
        } else if (state.appsLoading && state.apps.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spinner(size = 22.dp)
                    Spacer(Modifier.height(10.dp))
                    Label("正在读取应用名称与图标…", size = 11.sp, color = Ink.faint)
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
            ) {
                items(filtered, key = { it.pkg }) { app ->
                    AppRow(app, state.info?.home.orEmpty(), state.guard.pkg) { selected = app }
                }
            }
        }
    }

    selected?.let { app ->
        AppActionSheet(
            app = app,
            home = state.info?.home.orEmpty(),
            guardPkg = state.guard.pkg,
            onDismiss = { selected = null },
            onToggle = { enable ->
                scope.launch { state.setAppEnabled(app, enable) }
                selected = null
            },
            onUninstall = {
                selected = null
                confirmUninstall = app
            },
            onRestore = {
                selected = null
                scope.launch { state.restoreApp(app) }
            },
        )
    }

    confirmUninstall?.let { app ->
        ConfirmSheet(
            title = "卸载「${app.displayName}」？",
            message = "会删掉这个应用和它的数据。如果是电视自带的组件，卸载后可能影响对应功能。",
            confirm = "卸载",
            danger = true,
            onConfirm = { scope.launch { state.uninstall(app) } },
            onDismiss = { confirmUninstall = null },
        )
    }
}

@Composable
private fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(
                if (selected) Ink.amber.copy(alpha = 0.16f) else Ink.card,
                RoundedCornerShape(50),
            )
            .border(
                1.dp,
                if (selected) Ink.amber.copy(alpha = 0.5f) else Ink.line,
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
    ) {
        Label(text, size = 11.sp, color = if (selected) Ink.amberSoft else Ink.dim, weight = FontWeight.Medium)
    }
}

@Composable
private fun AppRow(app: TvApp, home: String, guardPkg: String = "", onClick: () -> Unit) {
    val guarded = TvOps.isProtected(app.pkg, home, guardPkg)
    val tint = remember(app.pkg) {
        listOf(Ink.blue, Ink.mint, Ink.violet, Ink.amberSoft, Ink.red)[app.pkg.hashCode().absoluteValue % 5]
    }
    val icon = rememberAppIcon(app.iconPng)
    Row(
        Modifier
            .fillMaxWidth()
            .background(Ink.card, RoundedCornerShape(16.dp))
            .border(1.dp, Ink.line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    Brush.linearGradient(
                        if (icon != null) listOf(Ink.cardHigh, Ink.cardHigh)
                        else listOf(tint.copy(alpha = 0.28f), tint.copy(alpha = 0.12f)),
                    ),
                    RoundedCornerShape(11.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                Image(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Label(
                    app.displayName.take(1).uppercase(),
                    size = 15.sp,
                    weight = FontWeight.Bold,
                    color = tint,
                )
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Label(
                app.displayName,
                size = 13.sp,
                weight = FontWeight.Medium,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            Label(app.pkg, size = 9.sp, color = Ink.faint, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (!app.enabled) Pill("已停用", Ink.red)
            if (guarded) {
                GlyphIcon(Glyph.Lock, Ink.faint, 14.dp)
            } else {
                GlyphIcon(Glyph.ChevronRight, Ink.faint, 14.dp)
            }
        }
    }
}

@Composable
private fun AppActionSheet(
    app: TvApp,
    home: String,
    guardPkg: String = "",
    onDismiss: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onUninstall: () -> Unit,
    onRestore: () -> Unit,
) {
    val guarded = TvOps.isProtected(app.pkg, home, guardPkg)
    val icon = rememberAppIcon(app.iconPng)
    Sheet(onDismiss) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 22.dp)) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Ink.cardHigh, RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (icon != null) {
                        Image(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        GlyphIcon(
                            if (app.system) Glyph.Grid else Glyph.Box,
                            if (app.system) Ink.amberSoft else Ink.blue,
                            22.dp,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Label(app.displayName, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.height(3.dp))
                    Label(app.pkg, size = 9.sp, color = Ink.faint, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill(if (app.system) "系统应用" else "第三方", if (app.system) Ink.amberSoft else Ink.blue)
                        if (!app.enabled) Pill("已停用", Ink.red)
                        if (guarded) Pill("受保护", Ink.dim)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Label(
                when {
                    guarded -> "这是电视运行必需的应用，或者就是当前桌面。停用它会让电视黑屏或遥控失灵，工具不会改动它。"
                    app.system -> "停用后它不会再开机自启、也不会占后台，随时可以再启用。系统应用不能直接卸载。"
                    else -> "第三方应用可以停用，也可以直接卸载。卸载会连同它的数据一起删除。"
                },
                size = 11.sp,
                color = Ink.dim,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(18.dp))
            if (!guarded) {
                PrimaryButton(
                    text = if (app.enabled) "停用" else "启用",
                    modifier = Modifier.fillMaxWidth(),
                    tone = if (app.enabled) Ink.amber else Ink.mint,
                ) { onToggle(!app.enabled) }
                if (app.system) {
                    Spacer(Modifier.height(9.dp))
                    GhostButton("恢复预装", Modifier.fillMaxWidth(), onClick = onRestore)
                } else {
                    Spacer(Modifier.height(9.dp))
                    GhostButton("卸载", Modifier.fillMaxWidth(), onClick = onUninstall)
                }
            }
            Spacer(Modifier.height(9.dp))
            GhostButton("关闭", Modifier.fillMaxWidth(), onClick = onDismiss)
        }
    }
}
