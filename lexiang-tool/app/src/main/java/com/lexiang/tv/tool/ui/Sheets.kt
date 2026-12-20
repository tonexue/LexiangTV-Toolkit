package com.lexiang.tv.tool.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.AdbGuides
import com.lexiang.tv.tool.core.CleanResult
import com.lexiang.tv.tool.core.ToolState
import com.lexiang.tv.tool.core.fmtBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99111620))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .background(Ink.card)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .navigationBarsPadding()
                .padding(top = 10.dp),
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .background(Ink.line, RoundedCornerShape(50)),
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun SheetHeader(title: String, subtitle: String? = null, onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Label(title, size = 18.sp, weight = FontWeight.Bold)
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Label(subtitle, size = 10.sp, color = Ink.faint)
            }
        }
        Box(
            Modifier
                .size(34.dp)
                .background(Ink.cardHigh, CircleShape)
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(Glyph.Close, Ink.dim, 15.dp) }
    }
}

@Composable
fun DialogScrim(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99111620))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Ink.card)
                .border(1.dp, Ink.line, RoundedCornerShape(26.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp),
            content = content,
        )
    }
}

@Composable
fun ConfirmSheet(
    title: String,
    message: String,
    confirm: String,
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogScrim(onDismiss) {
        Box(
            Modifier
                .size(46.dp)
                .background((if (danger) Ink.red else Ink.amber).copy(alpha = 0.12f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(if (danger) Glyph.Warning else Glyph.Check, if (danger) Ink.red else Ink.amber, 21.dp) }
        Spacer(Modifier.height(14.dp))
        Label(title, size = 17.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Label(message, size = 12.sp, color = Ink.dim, lineHeight = 19.sp)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("取消", Modifier.weight(1f), onClick = onDismiss)
            PrimaryButton(confirm, Modifier.weight(1f), tone = if (danger) Ink.red else Ink.amber) {
                onConfirm()
                onDismiss()
            }
        }
    }
}

@Composable
fun CleanResultSheet(result: CleanResult, onDismiss: () -> Unit) {
    DialogScrim(onDismiss) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(62.dp)
                    .background(
                        Brush.linearGradient(listOf(Ink.mint.copy(alpha = 0.22f), Ink.mint.copy(alpha = 0.08f))),
                        CircleShape,
                    )
                    .border(1.dp, Ink.mint.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.Check, Ink.mint, 28.dp) }
            Spacer(Modifier.height(14.dp))
            Label(if (result.boost) "加速完成" else "清理完成", size = 17.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Label(
                fmtBytes(if (result.boost) result.freedMemory else result.freedStorage),
                size = 36.sp,
                weight = FontWeight.Bold,
                color = Ink.text,
            )
            Label(if (result.boost) "可用内存已增加" else "存储空间已释放", size = 10.sp, color = Ink.faint)
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Ink.bgSoft, RoundedCornerShape(14.dp))
                    .padding(vertical = 12.dp),
            ) {
                ResultStat(if (result.boost) "加速前内存" else "可用存储", fmtBytes(if (result.boost) result.beforeAvail else result.afterFree), Modifier.weight(1f))
                ResultStat("可用内存", fmtBytes(result.afterAvail), Modifier.weight(1f))
                ResultStat(
                    if (result.boost) "内存变化" else "处理项目",
                    if (result.boost) "+${fmtBytes(result.freedMemory)}" else "${result.removed} 项",
                    Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton("完成", Modifier.fillMaxWidth(), onClick = onDismiss)
        }
    }
}

@Composable
private fun ResultStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Label(value, size = 14.sp, weight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Label(label, size = 9.sp, color = Ink.faint)
    }
}

@Composable
fun GuideSheet(onDismiss: () -> Unit) {
    var brandQuery by remember { mutableStateOf("") }
    Sheet(onDismiss) {
        SheetHeader("连接电视", "第一次用，按这四步", onDismiss)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
        ) {
            Step(1, "打开开发者选项", "电视：设置 → 关于 → 版本号，用遥控器连点 7 次，直到提示「已进入开发者模式」。")
            Step(2, "打开网络调试", "设置 → 开发者选项 → 找到「网络调试 / ADB 调试 / USB 调试」，打开它。部分电视叫「ADB over network」。")
            Step(3, "同一个 Wi-Fi", "手机和电视连在同一个路由器下。路由器开了「AP 隔离」时，手机找不到电视。")
            Step(4, "连接并允许", "回到首页输入电视 IP 或用扫描，点连接。电视会弹「允许调试吗」，用遥控器点「允许」并勾选「一律允许」。")

            Spacer(Modifier.height(18.dp))
            SectionTitle("按品牌查路径", "${AdbGuides.all.size} 个品牌 / 投影 / 盒子")
            Spacer(Modifier.height(9.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(Ink.bgSoft, RoundedCornerShape(13.dp))
                    .border(1.dp, Ink.line, RoundedCornerShape(13.dp))
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (brandQuery.isEmpty()) Label("搜索品牌，例如 小米 / 极米 / 当贝", size = 11.sp, color = Ink.faint)
                BasicTextField(
                    value = brandQuery,
                    onValueChange = { brandQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Ink.text, fontSize = 12.sp),
                    cursorBrush = SolidColor(Ink.amber),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(6.dp))
            val matches = AdbGuides.search(brandQuery)
            if (matches.isEmpty()) {
                Label("没有匹配的品牌，试试「通用」或直接用上面四步。", size = 11.sp, color = Ink.faint)
            } else {
                matches.forEach { guide -> GuideRow(guide.brand, guide.alias, guide.path, guide.note) }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle("连不上怎么办")
            Spacer(Modifier.height(8.dp))
            Faq("提示 5555 端口未开放", "电视的网络调试还没打开，或打开后电视休眠了。唤醒电视再试。")
            Faq("开了调试却扫不到电视", "创维/雷鸟/TCL 部分机型网络 ADB 端口不是 5555，而是 5556/5557/5558。用「扫描局域网」或直接在 IP 栏填 192.168.1.40:5557 这样的地址。")
            Faq("一直停在连接中", "看电视屏幕有没有授权弹窗；有些电视要把「USB 调试」和「网络调试」都打开。")
            Faq("提示签名不一致", "电视上装过官方签名的旧版桌面。先在电视上卸载旧版，再安装。")
            Faq("桌面上主页键不生效", "在电视上按主页键，选 Aerial / Halo 桌面并勾选「始终」。部分国产固件需要装守护版。")
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun Step(index: Int, title: String, body: String) {
    Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(26.dp)
                .background(Ink.amber.copy(alpha = 0.14f), CircleShape)
                .border(1.dp, Ink.amber.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Label("$index", size = 12.sp, weight = FontWeight.Bold, color = Ink.amberSoft) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Label(title, size = 13.sp, weight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Label(body, size = 11.sp, color = Ink.dim, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun GuideRow(brand: String, alias: String, path: String, note: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(Ink.bgSoft, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(brand, size = 12.sp, weight = FontWeight.SemiBold)
            Spacer(Modifier.width(7.dp))
            if (alias.isNotBlank()) Label(alias, size = 9.sp, color = Ink.faint, maxLines = 1, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(5.dp))
        Label(path, size = 10.sp, color = Ink.dim, lineHeight = 15.sp)
        if (note.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Label(note, size = 9.sp, color = Ink.faint, lineHeight = 13.sp)
        }
    }
}

@Composable
private fun Faq(q: String, a: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Label(q, size = 11.sp, color = Ink.amberSoft, weight = FontWeight.Medium)
        Spacer(Modifier.height(3.dp))
        Label(a, size = 10.sp, color = Ink.dim, lineHeight = 15.sp)
    }
}

@Composable
fun RemoteSheet(state: ToolState, scope: CoroutineScope, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var syncSearch by remember { mutableStateOf(true) }
    Sheet(onDismiss) {
        SheetHeader("遥控器", "手机就是电视遥控", onDismiss)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundKey(Glyph.Power, "电源", Ink.red) { scope.launch { state.key(26) } }
                RoundKey(Glyph.Home, "主页", Ink.amberSoft) { scope.launch { state.key(3) } }
                RoundKey(Glyph.Back, "返回", Ink.blue) { scope.launch { state.key(4) } }
            }
            Spacer(Modifier.height(20.dp))

            Box(
                Modifier
                    .size(210.dp)
                    .background(Ink.bgSoft, CircleShape)
                    .border(1.dp, Ink.line, CircleShape),
            ) {
                DpadKey(Alignment.TopCenter) { scope.launch { state.key(19) } }
                DpadKey(Alignment.BottomCenter) { scope.launch { state.key(20) } }
                DpadKey(Alignment.CenterStart) { scope.launch { state.key(21) } }
                DpadKey(Alignment.CenterEnd) { scope.launch { state.key(22) } }
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(78.dp)
                        .background(
                            Brush.linearGradient(listOf(Ink.amberSoft, Ink.amber)),
                            CircleShape,
                        )
                        .clickable { scope.launch { state.key(23) } },
                    contentAlignment = Alignment.Center,
                ) { Label("OK", size = 16.sp, weight = FontWeight.Bold, color = Color.White) }
            }

            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundKey(Glyph.Minus, "音量-", Ink.dim) { scope.launch { state.key(25) } }
                RoundKey(Glyph.Mute, "静音", Ink.dim) { scope.launch { state.key(164) } }
                RoundKey(Glyph.Plus, "音量+", Ink.dim) { scope.launch { state.key(24) } }
                RoundKey(Glyph.Play, "播放", Ink.mint) { scope.launch { state.key(85) } }
            }

            Spacer(Modifier.height(22.dp))
            SectionTitle("在电视上输入", "中文也可以，搜索框同步")
            Spacer(Modifier.height(9.dp))
            Row(
                Modifier.clickable { syncSearch = !syncSearch },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(18.dp)
                        .background(if (syncSearch) Ink.amber else Ink.bgSoft, RoundedCornerShape(5.dp))
                        .border(1.dp, if (syncSearch) Ink.amber else Ink.line, RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (syncSearch) GlyphIcon(Glyph.Check, Color.White, 12.dp)
                }
                Spacer(Modifier.width(8.dp))
                Label("直接同步到电视搜索框", size = 11.sp, color = Ink.dim)
            }
            Spacer(Modifier.height(9.dp))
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
                    if (text.isEmpty()) Label("输入文字…", size = 12.sp, color = Ink.faint)
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Ink.text, fontSize = 13.sp),
                        cursorBrush = SolidColor(Ink.amber),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(9.dp))
                PrimaryButton(if (syncSearch) "搜索" else "发送", Modifier.width(88.dp)) {
                    scope.launch { state.sendText(text, syncSearch); text = "" }
                }
            }
            Spacer(Modifier.height(10.dp))
            Label(
                "中文可通过电视搜索或剪贴板送达；关闭同步则直接输入到当前焦点。遥控器只对已连接的电视生效，按键有约半秒延迟。",
                size = 10.sp,
                color = Ink.faint,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun RoundKey(glyph: Glyph, label: String, tint: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(56.dp)
                .background(Ink.cardHigh, CircleShape)
                .border(1.dp, Ink.line, CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(glyph, tint, 22.dp) }
        Spacer(Modifier.height(5.dp))
        Label(label, size = 9.sp, color = Ink.faint)
    }
}

@Composable
private fun BoxScope.DpadKey(alignment: Alignment, onClick: () -> Unit) {
    Box(
        Modifier
            .align(alignment)
            .padding(6.dp)
            .size(62.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val glyph = when (alignment) {
            Alignment.TopCenter -> Glyph.Up
            Alignment.BottomCenter -> Glyph.Down
            Alignment.CenterStart -> Glyph.ChevronLeft
            else -> Glyph.ChevronRight
        }
        GlyphIcon(glyph, Ink.dim, 22.dp)
    }
}

@Composable
fun ToastHost(text: String?, onDone: () -> Unit) {
    LaunchedEffect(text) {
        if (text != null) {
            delay(2800)
            onDone()
        }
    }
    AnimatedVisibility(
        visible = text != null,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 46.dp, vertical = 8.dp), contentAlignment = Alignment.TopCenter) {
            Row(
                Modifier
                    .background(Ink.cardHigh, RoundedCornerShape(50))
                    .border(1.dp, Ink.line, RoundedCornerShape(50))
                    .padding(horizontal = 15.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(Glyph.Spark, Ink.amberSoft, 14.dp)
                Spacer(Modifier.width(8.dp))
                Label(text.orEmpty(), size = 11.sp, color = Ink.text, maxLines = 2, lineHeight = 15.sp)
            }
        }
    }
}

/** Appearance settings: follow the OS or pin scheme A (bright) / B (dark). */
@Composable
fun ThemeSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current by ThemeSettings.mode
    Sheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SheetHeader("外观设置", "选择主题模式，切换后即时生效并自动记忆", onDismiss)
            Spacer(Modifier.height(6.dp))

            ThemeOption(
                selected = current == ThemeMode.SYSTEM,
                glyph = Glyph.Refresh,
                tint = Ink.amber,
                title = "跟随系统",
                desc = "随系统深浅模式自动切换（默认）",
            ) { ThemeSettings.set(context, ThemeMode.SYSTEM) }
            Spacer(Modifier.height(10.dp))
            ThemeOption(
                selected = current == ThemeMode.LIGHT,
                glyph = Glyph.Spark,
                tint = Ink.amberSoft,
                title = "方案 A · 焕新版",
                desc = "明亮卡片 · 暖橙主色",
            ) { ThemeSettings.set(context, ThemeMode.LIGHT) }
            Spacer(Modifier.height(10.dp))
            ThemeOption(
                selected = current == ThemeMode.DARK,
                glyph = Glyph.Theme,
                tint = Ink.violet,
                title = "方案 B · 沉浸版",
                desc = "深色玻璃 · 沉浸质感",
            ) { ThemeSettings.set(context, ThemeMode.DARK) }

            Spacer(Modifier.height(18.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Ink.bgSoft, RoundedCornerShape(14.dp))
                    .padding(14.dp),
            ) {
                Label(
                    "A / B 共用同一套功能与布局，仅配色不同。切换时连接、任务、日志等状态完整保留。",
                    size = 11.sp,
                    color = Ink.dim,
                    lineHeight = 17.sp,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ThemeOption(
    selected: Boolean,
    glyph: Glyph,
    tint: Color,
    title: String,
    desc: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) tint.copy(alpha = 0.08f) else Ink.cardHigh, RoundedCornerShape(16.dp))
            .border(1.dp, if (selected) tint else Ink.line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .background(tint.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { GlyphIcon(glyph, tint, 20.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Label(title, size = 14.sp, weight = FontWeight.SemiBold, color = if (selected) tint else Ink.text)
            Spacer(Modifier.height(3.dp))
            Label(desc, size = 11.sp, color = Ink.faint)
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(20.dp)
                .background(if (selected) tint else Color.Transparent, CircleShape)
                .border(1.5.dp, if (selected) tint else Ink.faint, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(8.dp).background(Ink.card, CircleShape))
        }
    }
}
