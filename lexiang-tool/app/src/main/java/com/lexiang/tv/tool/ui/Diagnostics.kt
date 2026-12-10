package com.lexiang.tv.tool.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.ToolState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Every launcher that can answer Home, with a safe one-tap switch. */
@Composable
fun HomeCandidatesSheet(state: ToolState, scope: CoroutineScope, onDismiss: () -> Unit) {
    val confirmRestore = remember { mutableStateOf(false) }
    if (confirmRestore.value) {
        ConfirmSheet(
            title = "还原开机设置？",
            message = "把安装桌面时写入的品牌开机属性恢复为原厂值，不影响已安装的桌面。重启电视后开机会回到原厂桌面。",
            confirm = "还原",
            danger = true,
            onConfirm = { scope.launch { state.restoreBootSettings() } },
            onDismiss = { confirmRestore.value = false },
        )
    }
    Sheet(onDismiss) {
        SheetHeader("桌面候选", "读取电视上能响应主页键的应用", onDismiss)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
        ) {
            Label("当前主页", size = 10.sp, color = Ink.faint)
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Ink.bgSoft, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Label(state.info?.home?.ifBlank { "未知" } ?: "未知", size = 11.sp, color = Ink.dim)
            }
            Spacer(Modifier.height(14.dp))
            Label("开机直达配置", size = 10.sp, color = Ink.faint)
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Ink.bgSoft, RoundedCornerShape(12.dp))
                    .border(1.dp, Ink.line, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                SelectionContainer {
                    Label(
                        state.bootInfo.ifBlank { "点下方「重新检测」读取品牌开机属性" },
                        size = 10.sp,
                        color = if (state.bootInfo.isBlank()) Ink.faint else Ink.dim,
                        lineHeight = 16.sp,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Label(
                "以上为电视固件读取的私有开机属性；为空表示未配置，开机可能先显示原厂桌面。通过本工具安装桌面时会自动写入。",
                size = 9.sp,
                color = Ink.faint,
                lineHeight = 13.sp,
            )
            Spacer(Modifier.height(6.dp))
            GhostButton("还原开机设置为原厂", Modifier.fillMaxWidth()) { confirmRestore.value = true }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("候选列表", "${state.homeCandidates.size} 个", Modifier.weight(1f))
                GhostButton("重新检测", Modifier.width(110.dp)) { scope.launch { state.detectGuardTargets() } }
            }
            Spacer(Modifier.height(6.dp))
            Label(
                "守护目标：${state.guardTarget?.displayLabel ?: "未选择（点列表里的「守护此项」）"}",
                size = 10.sp,
                color = if (state.guardTarget == null) Ink.amberSoft else Ink.mint,
            )
            Spacer(Modifier.height(8.dp))
            if (state.homeCandidates.isEmpty()) {
                Label("还没有读取到候选。先点「重新检测」，或确认电视已连接。", size = 11.sp, color = Ink.faint, lineHeight = 17.sp)
            } else {
                state.homeCandidates.forEach { component ->
                    val active = component == state.info?.home
                    val chosen = component == state.guardTarget?.component
                    val label = state.guardTargets.firstOrNull { it.component == component }?.displayLabel.orEmpty()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(if (chosen) Ink.mint.copy(alpha = 0.12f) else if (active) Ink.mint.copy(alpha = 0.08f) else Ink.bgSoft, RoundedCornerShape(12.dp))
                            .border(1.dp, if (chosen) Ink.mint.copy(alpha = 0.35f) else if (active) Ink.mint.copy(alpha = 0.25f) else Ink.line, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Label(label.ifBlank { component.substringBefore('/') }, size = 12.sp, weight = FontWeight.SemiBold, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            Label(component.substringAfter('/', ""), size = 9.sp, color = Ink.faint, maxLines = 1)
                        }
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .background(if (chosen) Ink.mint.copy(alpha = 0.2f) else Ink.bg, RoundedCornerShape(50))
                                .border(1.dp, if (chosen) Ink.mint.copy(alpha = 0.5f) else Ink.line, RoundedCornerShape(50))
                                .clickable { state.chooseGuardTarget(component) }
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                        ) { Label(if (chosen) "守护中" else "守护此项", size = 10.sp, color = if (chosen) Ink.mint else Ink.dim, weight = FontWeight.Medium) }
                        if (!active) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                Modifier
                                    .background(Ink.amber.copy(alpha = 0.12f), RoundedCornerShape(50))
                                    .clickable {
                                        scope.launch { state.setHomeComponent(component) }
                                        onDismiss()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            ) { Label("设为桌面", size = 10.sp, color = Ink.amberSoft, weight = FontWeight.Medium) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Label(
                "守护目标可以是任意已安装的桌面。国产固件常拒绝 set-home-activity，这种电视上请在无障碍设置里开启该桌面的守护服务，再让本工具定时恢复主页。",
                size = 10.sp,
                color = Ink.faint,
                lineHeight = 15.sp,
            )
        }
    }
}

/** A copyable device report; contains no account, Wi-Fi or photo data. */
@Composable
fun ReportSheet(state: ToolState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Sheet(onDismiss) {
        SheetHeader("设备检测报告", "可复制给反馈或留档", onDismiss)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            val report = state.deviceReport()
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Ink.bgSoft, RoundedCornerShape(14.dp))
                    .border(1.dp, Ink.line, RoundedCornerShape(14.dp))
                    .padding(14.dp),
            ) {
                SelectionContainer { Label(report, size = 11.sp, color = Ink.dim, lineHeight = 19.sp) }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton("复制报告", Modifier.fillMaxWidth()) {
                copyText(context, report)
                state.toast = "检测报告已复制"
            }
        }
    }
}

/** The same log lines the task box shows, kept longer and copyable. */
@Composable
fun LogsSheet(state: ToolState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Sheet(onDismiss) {
        SheetHeader("运行日志", "最近 ${state.logs.size} 条", onDismiss)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            if (state.logs.isEmpty()) {
                Label("还没有操作记录。连接、清理、安装等步骤都会写进来。", size = 11.sp, color = Ink.faint, lineHeight = 17.sp)
            } else {
                state.logs.asReversed().forEach { line ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .background(Ink.bgSoft, RoundedCornerShape(9.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) { Label(line, size = 10.sp, color = Ink.dim, lineHeight = 15.sp) }
                }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton("复制日志", Modifier.fillMaxWidth()) {
                copyText(context, state.logs.joinToString("\n"))
                state.toast = "运行日志已复制"
            }
        }
    }
}

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("乐享电视管家", text))
}
