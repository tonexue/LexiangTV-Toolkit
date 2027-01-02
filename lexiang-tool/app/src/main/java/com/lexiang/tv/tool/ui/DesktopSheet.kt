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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lexiang.tv.tool.core.DesktopCatalog
import com.lexiang.tv.tool.core.Mirrors
import com.lexiang.tv.tool.core.TaskStage
import com.lexiang.tv.tool.core.ToolState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

/** Picks a release from GitHub and starts the download → push → install chain. */
@Composable
fun DesktopSheet(
    state: ToolState,
    scope: CoroutineScope,
    focus: String,
    onDismiss: () -> Unit,
) {
    Sheet(onDismiss) {
        SheetHeader(
            "智能安装桌面",
            "读取 GitHub 最新版本，下载后直接装到电视",
            onDismiss,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            LaunchedEffect(Unit) {
                if (state.releases.isEmpty() && !state.releaseLoading) state.fetchReleases()
            }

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
                Label("可用版本", size = 13.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (state.releaseLoading) {
                    Spinner(Ink.amber, 13.dp)
                } else {
                    Label(
                        "重新检查",
                        size = 10.sp,
                        color = Ink.amber,
                        modifier = Modifier.clickable { scope.launch { state.fetchReleases(true) } },
                    )
                }
            }
            Spacer(Modifier.height(9.dp))

            MirrorRow(state, scope)
            Spacer(Modifier.height(14.dp))
            InstallTaskStrip(state)

            val specs = if (focus == "all") DesktopCatalog.specs else DesktopCatalog.specs.filter { it.id == focus }
            specs.forEach { spec ->
                val release = state.releases[spec.id]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphBadge(Glyph.Git, if (spec.id == "aerial") Ink.blue else Ink.violet, 34.dp)
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Label(spec.label, size = 14.sp, weight = FontWeight.SemiBold)
                        Label(
                            release?.tag ?: "正在检查版本…",
                            size = 9.sp,
                            color = Ink.faint,
                        )
                    }
                }
                Spacer(Modifier.height(9.dp))

                if (release == null) {
                    Card(Modifier.fillMaxWidth()) {
                        Label(
                            if (state.releaseLoading) "正在读取 GitHub 发布页…" else state.releaseError ?: "暂时没有版本信息",
                            size = 10.sp,
                            color = Ink.dim,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                } else {
                    val order = listOf("guard", "standard", "lite")
                    release.assets.sortedBy { order.indexOf(it.flavor) }.forEach { asset ->
                        val target = DesktopCatalog.target(spec.id, asset.flavor)
                        // The release-page route has no sizes; do not print "0.0 MB".
                        val sizeText = if (asset.sizeMb > 0.05) {
                            String.format(Locale.US, "%.1f MB", asset.sizeMb)
                        } else {
                            "APK"
                        }
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                GlyphBadge(Glyph.Download, if (asset.flavor == "guard") Ink.mint else Ink.amberSoft, 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Label("${target.flavorLabel} · $sizeText", size = 12.sp, weight = FontWeight.SemiBold)
                                        if (asset.flavor == "guard") {
                                            Spacer(Modifier.width(6.dp))
                                            Pill("推荐", Ink.mint)
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Label(target.pkg, size = 9.sp, color = Ink.faint, maxLines = 1)
                                }
                                Spacer(Modifier.width(8.dp))
                                PrimaryButton(
                                    text = "安装",
                                    modifier = Modifier.width(64.dp),
                                    enabled = state.isConnected && !state.task.running,
                                    onClick = { scope.launch { state.installDesktop(spec.id, asset.flavor) } },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { openReleasePage(state, spec.id) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlyphIcon(Glyph.Link, Ink.faint, 12.dp)
                        Spacer(Modifier.width(6.dp))
                        Label("装不上？用浏览器打开下载页，再用「推送安装」装", size = 9.sp, color = Ink.faint)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(13.dp)) {
                    Label("安装说明", size = 11.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(7.dp))
                    Label(
                        "· 守护版会启用电视端的 HomeGuardService，主页被抢回时自动恢复。\n" +
                            "· 精简版是独立包名，不会覆盖标准版；同一版本请先卸载旧版再装。\n" +
                            "· 原厂桌面默认保留，随时能在电视设置里切回去。\n" +
                            "· 所有线路都失败时，用上面的浏览器入口下载 APK，再到「推送」页安装。",
                        size = 10.sp,
                        color = Ink.dim,
                        lineHeight = 17.sp,
                    )
                }
            }
        }
    }
}

/**
 * Live status for a desktop install that is running in the background while its sheet stays open:
 * which app is installing, the current step and the progress bar. Hidden when idle or when the
 * last task was something else, so the sheet still reads as a catalog when nothing is happening.
 */
@Composable
internal fun InstallTaskStrip(state: ToolState) {
    val task = state.task
    if (task.stage == TaskStage.Idle || !task.title.startsWith("安装")) return
    val tint = when (task.stage) {
        TaskStage.Running -> Ink.amber
        TaskStage.Done -> Ink.mint
        else -> Ink.red
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (task.stage == TaskStage.Running) {
                    Spinner(tint, 13.dp)
                } else {
                    GlyphIcon(if (task.stage == TaskStage.Done) Glyph.Check else Glyph.Warning, tint, 14.dp)
                }
                Spacer(Modifier.width(8.dp))
                Label(
                    task.title,
                    size = 12.sp,
                    weight = FontWeight.SemiBold,
                    color = tint,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
            if (task.detail.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Label(task.detail, size = 10.sp, color = Ink.dim, lineHeight = 14.sp)
            }
            if (task.stage == TaskStage.Running) {
                Spacer(Modifier.height(7.dp))
                UsageBar(task.progress, Ink.amber, height = 4.dp)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
}

/** Which mirror to try first; the rest stay as automatic backups. */
@Composable
private fun MirrorRow(state: ToolState, scope: CoroutineScope) {
    val choices = listOf(Mirrors.AUTO to "自动") +
        Mirrors.all.map { it.id to it.label }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("下载线路", size = 10.sp, color = Ink.faint)
            Spacer(Modifier.width(8.dp))
            state.activeMirror?.let {
                Label("当前可用：$it", size = 9.sp, color = Ink.mint)
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
            choices.take(4).forEach { (id, label) ->
                MirrorChip(state, scope, id, label, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
            choices.drop(4).forEach { (id, label) ->
                MirrorChip(state, scope, id, label, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MirrorChip(
    state: ToolState,
    scope: CoroutineScope,
    id: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val selected = state.mirrorChoice == id
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Ink.amber.copy(alpha = 0.16f) else Ink.bgSoft)
            .border(1.dp, if (selected) Ink.amber.copy(alpha = 0.4f) else Ink.line, RoundedCornerShape(50))
            .clickable {
                if (state.mirrorChoice == id) return@clickable
                state.setMirror(id)
                scope.launch { state.fetchReleases(true) }
            }
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(label, size = 9.sp, color = if (selected) Ink.amber else Ink.dim, maxLines = 1)
    }
}

/** The release page through whichever mirror is alive, so the owner can download by hand. */
private fun openReleasePage(state: ToolState, specId: String) {
    val context = state.context
    val url = state.releasePageUrl(specId)
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure { state.toast = "没有可用的浏览器" }
}
