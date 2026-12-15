package com.lexiang.tv.tool.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.ToolState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Search GitHub repositories for TV launchers/tools and push any APK release straight to the TV. */
@Composable
fun GithubAppSearchSheet(
    state: ToolState,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
) {
    Sheet(onDismiss) {
        SheetHeader("GitHub 应用搜索", "搜电视桌面与工具，带 APK 的可直接装到电视", onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            if (!state.isConnected) {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Warning, Ink.amberSoft, 16.dp)
                        Spacer(Modifier.width(9.dp))
                        Label("先连接电视，安装按钮才会生效", size = 11.sp, color = Ink.dim)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(46.dp)
                        .background(Ink.bgSoft, RoundedCornerShape(14.dp))
                        .border(1.dp, Ink.line, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.appSearchQuery.isEmpty()) {
                        Label("例如：电视桌面 / tv launcher / 清理", size = 12.sp, color = Ink.faint)
                    }
                    BasicTextField(
                        value = state.appSearchQuery,
                        onValueChange = { state.changeAppSearchQuery(it) },
                        singleLine = true,
                        textStyle = TextStyle(color = Ink.text, fontSize = 13.sp),
                        cursorBrush = SolidColor(Ink.amber),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(9.dp))
                PrimaryButton(
                    text = if (state.appSearching) "搜索中…" else "搜索",
                    modifier = Modifier.width(88.dp),
                    enabled = !state.appSearching,
                    busy = state.appSearching,
                    onClick = { scope.launch { state.searchGithubApps() } },
                )
            }
            Spacer(Modifier.height(10.dp))
            Label("支持中文关键词，会自动加上 android tv 一起搜索；每条结果会继续检查 Latest Release。", size = 9.sp, color = Ink.faint, lineHeight = 13.sp)

            state.appSearchError?.let { error ->
                Spacer(Modifier.height(10.dp))
                Label(error, size = 10.sp, color = Ink.red, lineHeight = 14.sp)
            }

            Spacer(Modifier.height(14.dp))
            state.appSearchResults.forEach { hit ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlyphBadge(Glyph.Git, Ink.blue, 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Label(hit.name, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                                Spacer(Modifier.height(3.dp))
                                Label("★ ${hit.stars} · ${hit.repo}", size = 9.sp, color = Ink.faint, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                        Label(hit.desc, size = 10.sp, color = Ink.dim, lineHeight = 14.sp, maxLines = 2)
                        if (hit.tag.isNotBlank()) {
                            Spacer(Modifier.height(5.dp))
                            Label(
                                "版本 ${hit.tag}${if (hit.fromHistory) " · 历史版本" else ""}",
                                size = 9.sp,
                                color = if (hit.fromHistory) Ink.amberSoft else Ink.mint,
                            )
                        } else if (hit.asset == null) {
                            Spacer(Modifier.height(5.dp))
                            Label("未找到 APK，点安装会搜索历史版本", size = 9.sp, color = Ink.faint)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton(
                                text = "GitHub",
                                modifier = Modifier.weight(1f),
                                onClick = { openUrl(state, hit.url) },
                            )
                            PrimaryButton(
                                text = "安装到电视",
                                modifier = Modifier.weight(1.2f),
                                enabled = state.isConnected && !state.task.running,
                                onClick = { scope.launch { state.installGithubApp(hit) } },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

private fun openUrl(state: ToolState, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { state.context.startActivity(intent) }
        .onFailure { state.toast = "没有可用的浏览器" }
}
