package com.lexiang.tv.tool.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.PushStage
import com.lexiang.tv.tool.core.ToolState
import com.lexiang.tv.tool.core.fmtBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun PushScreen(
    state: ToolState,
    scope: CoroutineScope,
    onPickImage: () -> Unit,
    onPickApk: () -> Unit,
) {
    val push = state.push
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 10.dp, bottom = 26.dp),
    ) {
        Label("推送到电视", size = 24.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Label("手机里的图片和安装包，直接送到电视上", size = 11.sp, color = Ink.dim)

        Spacer(Modifier.height(18.dp))
        SectionTitle("壁纸", "手机相册")
        Spacer(Modifier.height(10.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(158.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Ink.cardHigh, Ink.bgSoft),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val preview = state.wallpaperPreview
                    if (preview != null) {
                        Image(
                            bitmap = preview,
                            contentDescription = "壁纸预览",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(158.dp),
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            GlyphIcon(Glyph.Picture, Ink.faint, 26.dp)
                            Spacer(Modifier.height(8.dp))
                            Label("选择一张照片，推过去就是电视壁纸", size = 10.sp, color = Ink.faint)
                        }
                    }
                }
                Spacer(Modifier.height(11.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(state.wallpaperName ?: "未选择图片", size = 11.sp, color = if (state.wallpaperName == null) Ink.faint else Ink.dim, maxLines = 1, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(11.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    GhostButton("选择图片", Modifier.weight(1f), onClick = onPickImage)
                    PrimaryButton(
                        text = if (push.stage == PushStage.Sending && push.title == "推送壁纸") "发送中…" else "设为壁纸",
                        modifier = Modifier.weight(1f),
                        enabled = state.isConnected && state.wallpaperPreview != null,
                        busy = push.stage == PushStage.Sending && push.title == "推送壁纸",
                        onClick = { scope.launch { state.pushWallpaper() } },
                    )
                }
                if (push.title == "推送壁纸" && push.stage != PushStage.Idle) {
                    Spacer(Modifier.height(10.dp))
                    ProgressLine(push.progress, push.detail, push.stage)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Label("图片存到电视的 Pictures/LexiangTV；装了 Aerial / Halo 桌面可直接设为壁纸。", size = 10.sp, color = Ink.faint, lineHeight = 15.sp)

        Spacer(Modifier.height(22.dp))
        SectionTitle("安装包", "APK")
        Spacer(Modifier.height(10.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Ink.bgSoft, RoundedCornerShape(14.dp))
                        .border(1.dp, Ink.line, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphBadge(Glyph.Box, Ink.blue, 38.dp)
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Label(state.apkName ?: "还没有选择安装包", size = 12.sp, weight = FontWeight.Medium, maxLines = 1, color = if (state.apkName == null) Ink.faint else Ink.text)
                        Spacer(Modifier.height(3.dp))
                        Label(if (state.apkSize > 0) fmtBytes(state.apkSize) else "支持从手机文件里选 APK", size = 10.sp, color = Ink.faint)
                    }
                }
                Spacer(Modifier.height(11.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    GhostButton("选择 APK", Modifier.weight(1f), onClick = onPickApk)
                    PrimaryButton(
                        text = if (push.stage == PushStage.Sending && push.title == "安装应用") "发送中…" else "安装到电视",
                        modifier = Modifier.weight(1f),
                        enabled = state.isConnected && state.apkName != null,
                        busy = push.stage == PushStage.Sending && push.title == "安装应用",
                        onClick = { scope.launch { state.installApk() } },
                    )
                }
                if (push.title == "安装应用" && push.stage != PushStage.Idle) {
                    Spacer(Modifier.height(10.dp))
                    ProgressLine(push.progress, push.detail, push.stage)
                    if (push.stage == PushStage.Failed) {
                        Spacer(Modifier.height(10.dp))
                        TvAnswer(push.raw, state)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Top) {
            GlyphIcon(Glyph.Warning, Ink.amberSoft, 14.dp)
            Spacer(Modifier.width(7.dp))
            Label(
                "电视可能弹出「允许安装未知来源应用」，用遥控器允许一次即可。安装过程请不要锁屏或切走。",
                size = 10.sp,
                color = Ink.faint,
                lineHeight = 15.sp,
            )
        }

        if (state.logs.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            SectionTitle("运行记录")
            Spacer(Modifier.height(8.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    state.logs.takeLast(6).forEach { line ->
                        Label(line, size = 9.sp, color = Ink.faint, lineHeight = 15.sp, maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvAnswer(raw: String, state: ToolState) {
    if (raw.isBlank()) return
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Ink.bgSoft, RoundedCornerShape(12.dp))
            .border(1.dp, Ink.line, RoundedCornerShape(12.dp))
            .padding(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("电视返回的原文", size = 10.sp, color = Ink.dim, weight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Row(
                Modifier
                    .clickable {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("安装日志", raw))
                        copied = true
                        state.toast = "安装日志已复制"
                    }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(if (copied) Glyph.Check else Glyph.Copy, Ink.amber, 11.dp)
                Spacer(Modifier.width(4.dp))
                Label(if (copied) "已复制" else "复制", size = 9.sp, color = Ink.amber)
            }
        }
        Spacer(Modifier.height(6.dp))
        Label(raw, size = 9.sp, color = Ink.faint, lineHeight = 14.sp)
    }
}

@Composable
private fun ProgressLine(progress: Float, detail: String, stage: PushStage) {
    val color = when (stage) {
        PushStage.Failed -> Ink.red
        PushStage.Done -> Ink.mint
        else -> Ink.amber
    }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .background(Ink.line, RoundedCornerShape(50)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(if (stage == PushStage.Installing || stage == PushStage.Done) 1f else progress.coerceIn(0.02f, 1f))
                    .height(5.dp)
                    .background(color, RoundedCornerShape(50)),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (stage == PushStage.Sending || stage == PushStage.Installing || stage == PushStage.Preparing) {
                Spinner(color, 11.dp)
                Spacer(Modifier.width(6.dp))
            }
            Label(detail, size = 10.sp, color = if (stage == PushStage.Failed) Ink.red else Ink.dim, lineHeight = 14.sp)
        }
    }
}
