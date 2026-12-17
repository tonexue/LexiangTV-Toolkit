package com.lexiang.tv.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import com.lexiang.tv.tv.core.PushKind
import com.lexiang.tv.tv.core.PushRecord
import com.lexiang.tv.tv.core.RecordState
import com.lexiang.tv.tv.core.TvState
import com.lexiang.tv.tv.core.fmtBytes
import kotlinx.coroutines.delay

@Composable
fun PushScreen(state: TvState) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(state.pushError) {
        if (state.pushError != null) {
            delay(120)
            runCatching { retryFocus.requestFocus() }
        }
    }

    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp)
            .padding(top = 6.dp, bottom = 16.dp),
    ) {
        // ---- left: QR code and address ----
        TvCard(Modifier.width(332.dp).fillMaxHeight()) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    GlyphBadge(Glyph.Upload, Tv.violet, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Label("手机扫码推送", size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                        Label("同一 Wi-Fi 下用手机浏览器打开", size = 10.sp, color = Tv.faint, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(12.dp))

                val pushError = state.pushError
                when {
                    pushError != null -> {
                        Box(
                            Modifier.fillMaxWidth().height(196.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                GlyphIcon(Glyph.Warning, Tv.amber, 34.dp)
                                Spacer(Modifier.height(10.dp))
                                Label(pushError, size = 12.sp, color = Tv.dim, align = TextAlign.Center, lineHeight = 18.sp, maxLines = 4)
                                Spacer(Modifier.height(12.dp))
                                TvButton(
                                    text = "重新检测网络并启动",
                                    onClick = { state.retryPushServer() },
                                    modifier = Modifier.focusRequester(retryFocus),
                                    primary = true,
                                    glyph = Glyph.Refresh,
                                    height = 40.dp,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                    state.pushQr != null -> {
                        Box(
                            Modifier
                                .size(196.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .padding(8.dp),
                        ) {
                            Image(
                                bitmap = state.pushQr!!,
                                contentDescription = "推送地址二维码",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    else -> {
                        Box(
                            Modifier
                                .size(196.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Tv.bgSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Spinner(color = Tv.amber, size = 26.dp)
                                Spacer(Modifier.height(10.dp))
                                Label("正在启动推送服务…", size = 12.sp, color = Tv.dim)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                val url = state.pushUrl
                if (url != null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Tv.bgSoft)
                            .border(1.dp, Tv.amber.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Label(url, size = 16.sp, weight = FontWeight.Bold, color = Tv.amberSoft, maxLines = 1)
                    }
                    Spacer(Modifier.height(6.dp))
                    Label("用手机相机 / 微信扫一扫，或直接在浏览器输入上面的地址", size = 10.sp, color = Tv.faint, align = TextAlign.Center, maxLines = 2, lineHeight = 14.sp)
                }

                Spacer(Modifier.weight(1f))
                if (url != null) {
                    Pill("推送服务运行中 · 端口 ${state.pushPort}", Tv.mint)
                    Spacer(Modifier.height(5.dp))
                    Label("在上传页面选择安装包或壁纸图片即可", size = 10.sp, color = Tv.faint, maxLines = 1)
                } else if (state.pushError == null) {
                    Label("仅在本页面打开时提供上传服务", size = 10.sp, color = Tv.faint, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.width(18.dp))

        // ---- right: live transfer, recent pushes, wallpaper preview ----
        Column(Modifier.weight(1f).fillMaxHeight()) {
            SectionTitle("传输与处理状态", "手机上传后这里实时显示")
            Spacer(Modifier.height(10.dp))
            LiveCard(state)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Label("最近推送", size = 12.sp, color = Tv.dim, weight = FontWeight.Medium)
                    Spacer(Modifier.height(7.dp))
                    if (state.records.isEmpty()) {
                        TvCard(Modifier.fillMaxWidth().weight(1f)) {
                            Column(
                                Modifier.fillMaxSize().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                GlyphIcon(Glyph.Upload, Tv.faint, 30.dp)
                                Spacer(Modifier.height(10.dp))
                                Label("还没有推送记录", size = 13.sp, weight = FontWeight.SemiBold, color = Tv.dim)
                                Spacer(Modifier.height(5.dp))
                                Label("用手机扫码后，选择安装包或壁纸图片上传", size = 11.sp, color = Tv.faint, maxLines = 2, align = TextAlign.Center)
                            }
                        }
                    } else {
                        LazyColumn(
                            Modifier.fillMaxWidth().weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.records, key = { it.id }) { record -> RecordRow(record) }
                        }
                    }
                }
                val preview = state.wallpaperPreview
                if (preview != null) {
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.width(184.dp).fillMaxHeight()) {
                        Label("最近设置的壁纸", size = 12.sp, color = Tv.dim, weight = FontWeight.Medium)
                        Spacer(Modifier.height(7.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Tv.card)
                                .border(1.dp, Tv.line, RoundedCornerShape(14.dp)),
                        ) {
                            Image(
                                bitmap = preview,
                                contentDescription = "壁纸预览",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Label("已保存到相册壁纸目录并尝试设为系统壁纸；Aerial 桌面会直接选用。", size = 10.sp, color = Tv.faint, lineHeight = 14.sp, maxLines = 4)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Label("提示：上传安装包后电视会弹出系统安装确认，用遥控器选择「安装」即可完成。", size = 10.sp, color = Tv.faint, maxLines = 1)
        }
    }
}

@Composable
private fun LiveCard(state: TvState) {
    val live = state.upload
    val latest = state.records.firstOrNull()
    TvCard(Modifier.fillMaxWidth().height(84.dp)) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            when {
                live != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spinner(color = Tv.amber, size = 16.dp)
                        Spacer(Modifier.width(8.dp))
                        Label("正在接收${live.kind.label}：${live.name}", size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Label("${(live.percent * 100).toInt()}%", size = 15.sp, weight = FontWeight.Bold, color = Tv.amber, maxLines = 1)
                    }
                    Spacer(Modifier.height(8.dp))
                    UsageBar(live.percent.coerceAtLeast(0.02f), Tv.amber, height = 8.dp)
                }
                latest != null -> {
                    val tint = when (latest.state) {
                        RecordState.DONE -> Tv.mint
                        RecordState.FAILED -> Tv.red
                        RecordState.WAITING -> Tv.amber
                        RecordState.RECEIVING -> Tv.blue
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(if (latest.state == RecordState.DONE) Glyph.Check else if (latest.state == RecordState.FAILED) Glyph.Warning else Glyph.Refresh, tint, 18.dp)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Label("${latest.kind.label} · ${latest.name}", size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            Label(latest.detail.ifBlank { latest.state.label }, size = 11.sp, color = Tv.dim, maxLines = 1)
                        }
                        Spacer(Modifier.width(8.dp))
                        Pill(latest.state.label, tint)
                    }
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.Upload, Tv.faint, 18.dp)
                        Spacer(Modifier.width(9.dp))
                        Label("等待手机上传：扫描左侧二维码，或用浏览器访问上方地址", size = 12.sp, color = Tv.dim, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordRow(record: PushRecord) {
    val tint = when (record.kind) {
        PushKind.APK -> Tv.blue
        PushKind.WALLPAPER -> Tv.mint
    }
    TvSurface(
        modifier = Modifier.fillMaxWidth().height(60.dp),
        onClick = null,
        shape = RoundedCornerShape(14.dp),
        bgColor = Tv.card,
        borderColor = Tv.line,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphBadge(if (record.kind == PushKind.APK) Glyph.Box else Glyph.Picture, tint, 34.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Label(record.name, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                Label(
                    if (record.size > 0) "${fmtBytes(record.size)} · ${record.detail.ifBlank { record.state.label }}" else record.detail,
                    size = 10.sp,
                    color = if (record.state == RecordState.FAILED) Tv.red else Tv.faint,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            val stateTint = when (record.state) {
                RecordState.DONE -> Tv.mint
                RecordState.FAILED -> Tv.red
                RecordState.WAITING -> Tv.amber
                RecordState.RECEIVING -> Tv.blue
            }
            Pill(record.state.label, stateTint)
        }
    }
}
