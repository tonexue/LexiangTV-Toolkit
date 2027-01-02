package com.lexiang.tv.tool.core

import com.lexiang.tv.tool.BuildConfig
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What one connected TV is, and the socket that reaches it. */
class Session(val client: AdbClient, val host: String, val port: Int)

/**
 * The screen's memory: every value the UI draws, and every operation it can start. Operations are
 * suspend functions run from the UI's scope; each one writes into [task] so the home screen can
 * show the stage and progress of whatever the owner just tapped.
 */
class ToolState(private val app: Context) {

    private val main = Handler(Looper.getMainLooper())
    private val prefs = app.getSharedPreferences("lexiang", Context.MODE_PRIVATE)
    private val guardScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val marketScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var guardJob: Job? = null
    private var installedTarget: DesktopTarget? = null
    private var updateChecked = false
    /** Install paused while the owner grants "安装未知应用"; resumes automatically on return. */
    private var pendingPermissionAction: (() -> Unit)? = null

    var tab by mutableStateOf(0)
    var session by mutableStateOf<Session?>(null); private set

    var connecting by mutableStateOf(false); private set
    var connectNote by mutableStateOf(""); private set
    var connectError by mutableStateOf<String?>(null); private set
    /** True while the TV is showing its "允许 USB 调试" dialog and waiting for the remote. */
    var connectAwaitingAuth by mutableStateOf(false); private set
    /** Last successful endpoint ("ip" or "ip:port"), persisted so the next visit is one tap. */
    var lastEndpoint by mutableStateOf(prefs.getString("last.endpoint", "") ?: ""); private set

    var info by mutableStateOf<TvInfo?>(null); private set
    var memory by mutableStateOf<Memory?>(null); private set
    var storage by mutableStateOf<Storage?>(null); private set

    var found by mutableStateOf<List<String>>(emptyList()); private set
    var scanningNetwork by mutableStateOf(false); private set
    var saved by mutableStateOf(Devices.load(app)); private set

    var junk by mutableStateOf<List<Junk>>(emptyList()); private set
    var scanningJunk by mutableStateOf(false); private set
    var scannedOnce by mutableStateOf(false); private set
    var cleaning by mutableStateOf(false); private set
    var boosting by mutableStateOf(false); private set
    var cleanResult by mutableStateOf<CleanResult?>(null)

    var apps by mutableStateOf<List<TvApp>>(emptyList()); private set
    var appsLoading by mutableStateOf(false); private set
    var appFilter by mutableStateOf(0) // 0 all, 1 third-party, 2 system
    var appQuery by mutableStateOf("")

    var push by mutableStateOf(PushState()); private set

    var releases by mutableStateOf<Map<String, DesktopRelease>>(emptyMap()); private set
    var releaseLoading by mutableStateOf(false); private set
    var releaseError by mutableStateOf<String?>(null); private set

    // ---- self update ----
    var update by mutableStateOf<AppUpdate?>(null); private set
    var updateChecking by mutableStateOf(false); private set
    var updateDownloading by mutableStateOf(false); private set
    var updateReady by mutableStateOf(false); private set
    var updateError by mutableStateOf<String?>(null); private set

    // ---- curated online desktops ----
    var onlineReleases by mutableStateOf<Map<String, DesktopRelease>>(emptyMap()); private set
    var onlineLoading by mutableStateOf(false); private set
    var thumbnails by mutableStateOf<Map<String, ImageBitmap>>(emptyMap()); private set
    var appIcons by mutableStateOf<Map<String, ImageBitmap>>(emptyMap()); private set

    // ---- GitHub app search ----
    var appSearchQuery by mutableStateOf(""); private set
    var appSearchResults by mutableStateOf<List<GithubAppHit>>(emptyList()); private set
    var appSearching by mutableStateOf(false); private set
    var appSearchError by mutableStateOf<String?>(null); private set

    // ---- live GitHub app market (weekly / stars / search) ----
    var marketRank by mutableStateOf(MarketRank.WEEKLY)
    var marketQuery by mutableStateOf("")
    var marketRepos by mutableStateOf<List<MarketRepo>>(emptyList()); private set
    var marketLoading by mutableStateOf(false); private set
    var marketError by mutableStateOf<String?>(null); private set
    /** Key present = probed; value non-null = a TV-installable APK was found. */
    var marketApks by mutableStateOf<Map<String, MarketApk?>>(emptyMap()); private set
    var marketIcons by mutableStateOf<Map<String, ImageBitmap>>(emptyMap()); private set
    var marketOnlyInstallable by mutableStateOf(false)
    var marketCategory by mutableStateOf(MarketCategory.ALL)
    var marketInstalledOnly by mutableStateOf(false); private set
    /** repo -> last installed pkg/tag, persisted so cards can show 已安装 / 可更新. */
    var marketInstalled by mutableStateOf(loadMarketInstalled()); private set
    /** repo -> whether the recorded package is still present on the connected TV. */
    var marketInstalledNow by mutableStateOf<Map<String, Boolean>>(emptyMap()); private set
    var marketMirror by mutableStateOf<String?>(null); private set
    private var weeklyCache: List<MarketRepo>? = null
    private var starsCache: List<MarketRepo>? = null
    private var lastMarketQuery = ""

    /** "auto" or a [Mirrors] id, remembered between visits. */
    var mirrorChoice by mutableStateOf(prefs.getString("mirror", Mirrors.AUTO) ?: Mirrors.AUTO)
        private set
    private var lastGoodMirror: String? = prefs.getString("mirror.last", null)

    /** The line the last successful request used, for the sheet's caption. */
    var activeMirror by mutableStateOf<String?>(null); private set

    var guard by mutableStateOf(GuardState()); private set
    var homeCandidates by mutableStateOf<List<String>>(emptyList()); private set
    /** Launchers found on this TV, with their real labels when the probe is available. */
    var guardTargets by mutableStateOf<List<GuardTarget>>(emptyList()); private set
    var guardTarget by mutableStateOf<GuardTarget?>(null); private set
    /** Vendor power-on property values, shown in diagnostics and the device report. */
    var bootInfo by mutableStateOf(""); private set

    var wallpaperPreview by mutableStateOf<ImageBitmap?>(null); private set
    var wallpaperName by mutableStateOf<String?>(null); private set
    private var wallpaperUri: Uri? = null

    var apkName by mutableStateOf<String?>(null); private set
    var apkSize by mutableStateOf(0L); private set
    private var apkUri: Uri? = null

    var toast by mutableStateOf<String?>(null)
    var logs by mutableStateOf<List<String>>(emptyList()); private set

    /** One card on the home screen follows every long-running operation. */
    var task by mutableStateOf(TaskProgress()); private set

    val isConnected: Boolean get() = session != null

    /** The application context, for the screens that open an external browser or clipboard. */
    val context: Context get() = app

    // ---- shared feedback ----

    private fun log(line: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        main.post {
            logs = (logs + "$time  $line").takeLast(120)
            if (task.stage == TaskStage.Running) {
                task = task.copy(log = (task.log + line).takeLast(6))
            }
        }
    }

    private fun say(text: String) {
        main.post { toast = text }
    }

    private fun beginTask(title: String, detail: String = "") {
        main.post { task = TaskProgress(title, TaskStage.Running, detail, 0f, emptyList()) }
    }

    private fun taskStep(value: Float, detail: String) {
        main.post {
            if (task.stage == TaskStage.Running) {
                task = task.copy(progress = value.coerceIn(0f, 1f), detail = detail)
            }
        }
    }

    private fun endTask(ok: Boolean, detail: String) {
        main.post {
            task = task.copy(
                stage = if (ok) TaskStage.Done else TaskStage.Failed,
                progress = 1f,
                detail = detail,
            )
        }
    }

    /** Byte counters from downloading, pushing and installing all land in the same box. */
    private val lastProgressAt = java.util.concurrent.atomic.AtomicLong(0L)

    private fun progress(
        sent: Long,
        total: Long,
        phase: String = "发送",
        weight: Float = 1f,
        offset: Float = 0f,
    ) {
        val value = if (total <= 0) 0f else (sent.toFloat() / total).coerceIn(0f, 1f)
        val detail = "$phase ${fmtBytes(sent)} / ${fmtBytes(total)}"
        // A push reports every 4 KB and a race reports from several lines at once. Posting each
        // one to the main thread floods Compose with recompositions; cap it to ~12 fps while
        // still letting the final value through immediately.
        val now = System.currentTimeMillis()
        val finished = value >= 1f
        if (!finished && now - lastProgressAt.get() < 80L) return
        if (!lastProgressAt.compareAndSet(lastProgressAt.get(), now) && !finished) return
        main.post {
            if (push.stage == PushStage.Sending || push.stage == PushStage.Preparing) {
                push = push.copy(stage = PushStage.Sending, progress = value, detail = detail)
            }
            if (task.stage == TaskStage.Running) {
                task = task.copy(progress = (offset + value * weight).coerceIn(0f, 1f), detail = detail)
            }
        }
    }

    // ---- connection ----

    /** One ADB install at a time: two pushes at once fight over the same TV and corrupt progress. */
    private val installBusy = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Synchronous guard (unlike [task], which is posted to the main thread a frame later). */
    private fun beginInstall(): Boolean {
        if (!installBusy.compareAndSet(false, true)) {
            say("正在安装上一个应用，请稍候")
            return false
        }
        return true
    }

    /** Push a stage sentence into both the task card and the push panel, so neither goes stale. */
    private fun stageInstall(text: String) {
        main.post {
            if (push.stage != PushStage.Idle) push = push.copy(detail = text)
            if (task.stage == TaskStage.Running) task = task.copy(detail = text)
        }
    }

    /** Drops every "connected" value when the transport dies. Must run on the main thread. */
    private fun markLost(client: AdbClient) {
        if (session?.client !== client) return
        session = null
        info = null
        memory = null
        storage = null
        junk = emptyList()
        apps = emptyList()
        connectAwaitingAuth = false
        connectNote = "与电视的连接已断开，请重新连接"
        connectError = "连接已断开，请重新连接"
        say("与电视的连接已断开，请重新连接")
    }

    suspend fun connect(hostInput: String, portInput: Int = Devices.DEFAULT_PORT) {
        if (connecting) return
        // Accept a pasted "192.168.1.40:5557" as well as a plain IP, so a TV on a non-default
        // ADB port can be reached without hunting through the scan list.
        val (parsedHost, parsedPort) = Devices.split(hostInput)
        val host = parsedHost
        // An explicit port argument or an "IP:port" entry wins; a bare IP is auto-discovered below.
        val explicitPort = portInput != Devices.DEFAULT_PORT || parsedPort != Devices.DEFAULT_PORT
        var port = if (portInput != Devices.DEFAULT_PORT) portInput else parsedPort
        if (host.isBlank()) {
            connectError = "请先输入电视 IP"
            say(connectError.orEmpty())
            return
        }
        connecting = true
        connectError = null
        connectAwaitingAuth = false
        connectNote = "正在查找电视 $host…"
        beginTask("连接电视", connectNote)
        fun stage(text: String) {
            val waiting = text.contains("允许")
            main.post {
                connectNote = text
                connectAwaitingAuth = waiting
                if (task.stage == TaskStage.Running && task.title == "连接电视") {
                    task = task.copy(detail = text)
                }
            }
        }
        val startedAt = android.os.SystemClock.elapsedRealtime()
        var client: AdbClient? = null
        try {
            if (explicitPort) {
                stage("正在连接 $host:$port…")
            } else {
                // Bare IP: probe every common ADB port in parallel. TVs that moved network debugging
                // to 5556/5557 connect on the first try, and a powered-off TV fails in ~0.6 s
                // instead of waiting out a full TCP timeout.
                stage("正在探测 $host 的网络调试端口（5555–5559）…")
                val open = withContext(Dispatchers.IO) { Devices.findOpenPort(host) }
                if (open == null) {
                    throw AdbException("没有在 $host 找到网络调试端口（5555–5559）。请确认电视已开机并打开「网络调试」，或手动输入 IP:端口")
                }
                if (open != Devices.DEFAULT_PORT) log("自动发现端口 $host:$open")
                port = open
                stage("找到调试端口 $port，正在连接…")
            }
            val crypto = withContext(Dispatchers.IO) { AdbKeys.load(app) }
            val c = AdbClient(host, port, crypto)
            client = c
            // A timed-out operation closes the socket underneath us. Drop the stale "connected"
            // state immediately so the next tap says "connect first" instead of failing cryptically.
            c.onLost = { main.post { markLost(c) } }
            withContext(Dispatchers.IO) {
                log("连接 $host:$port")
                c.connect(90_000) { note -> stage(note) }
                stage("调试授权已通过，正在读取电视信息…")
                // Publish the link as soon as the fast properties arrive (~0.3 s). The home,
                // memory and storage reads below take seconds on old TVs and used to hold the
                // whole card at "连接中" until they all finished.
                val quick = runCatching { TvOps.fastInfo(c) }.getOrNull()
                    ?: TvInfo("", "", "", 0, "", "", false)
                withContext(Dispatchers.Main) {
                    session = Session(c, host, port)
                    info = quick
                    connectNote = "已连接 ${quick.displayName}"
                    connectAwaitingAuth = false
                    val endpoint = Devices.encode(host, port)
                    lastEndpoint = endpoint
                    prefs.edit().putString("last.endpoint", endpoint).apply()
                    Devices.remember(app, host, port, quick.displayName)
                    saved = Devices.load(app)
                }
                stage("已连接，正在读取桌面与存储…")
                coroutineScope {
                    // Three independent shell streams; each value is published as soon as it
                    // lands instead of waiting for the slowest one, and any failure only leaves
                    // a "—" on the card.
                    val home = async { runCatching { TvOps.desktopInfo(c, quick) }.getOrNull() }
                    val mem = async { runCatching { TvOps.memory(c) }.getOrNull() }
                    val store = async { runCatching { TvOps.storage(c) }.getOrNull() }
                    launch {
                        val full = home.await() ?: return@launch
                        withContext(Dispatchers.Main) {
                            if (session?.client === c) {
                                info = full
                                connectNote = "已连接 ${full.displayName}"
                                // If the fast prop read came back empty, fix the remembered name now.
                                if (quick.model.isBlank() && full.model.isNotBlank()) {
                                    Devices.remember(app, host, port, full.displayName)
                                    saved = Devices.load(app)
                                }
                            }
                        }
                    }
                    launch {
                        val m = mem.await() ?: return@launch
                        withContext(Dispatchers.Main) { if (session?.client === c) memory = m }
                    }
                    launch {
                        val s = store.await() ?: return@launch
                        withContext(Dispatchers.Main) { if (session?.client === c) storage = s }
                    }
                }
            }
            val message = "已连接 ${info?.displayName ?: host}"
            log("连接完成，用时 ${android.os.SystemClock.elapsedRealtime() - startedAt} ms")
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val c = client
            runCatching { c?.close() }
            if (c == null || session?.client === c) {
                session = null
                info = null
                memory = null
                storage = null
            }
            connectError = e.message ?: "连接失败"
            connectNote = ""
            connectAwaitingAuth = false
            endTask(false, connectError.orEmpty())
            say(connectError.orEmpty())
        } finally {
            connecting = false
            connectAwaitingAuth = false
        }
    }

    fun disconnect() {
        stopGuard()
        runCatching { session?.client?.close() }
        session = null
        info = null
        memory = null
        storage = null
        junk = emptyList()
        scannedOnce = false
        apps = emptyList()
        installedTarget = null
        connectNote = ""
        connectError = null
        connectAwaitingAuth = false
    }

    suspend fun scanNetwork() {
        if (scanningNetwork) return
        scanningNetwork = true
        found = emptyList()
        beginTask("扫描局域网", "正在并行探测常见调试端口，发现即显示")
        var single: String? = null
        try {
            // Probe remembered TVs first so the usual target appears within the first few hundred ms.
            val priority = saved.map { Devices.encode(it.host, it.port) }
            val foundNow = Devices.scan(priority) { ip -> main.post { if (ip !in found) found = found + ip } }
            main.post { found = foundNow }
            val message = if (foundNow.isEmpty()) "没有发现电视，请确认电视已打开「网络调试」" else "发现 ${foundNow.size} 台设备"
            endTask(true, message)
            say(message)
            // Exactly one TV on the LAN is almost certainly the one the owner wants: connect now
            // instead of making them tap the same address again.
            if (foundNow.size == 1 && session == null) single = foundNow.first()
        } catch (e: Exception) {
            val message = "扫描失败：${e.message}"
            endTask(false, message)
            say(message)
        } finally {
            scanningNetwork = false
        }
        single?.let { endpoint ->
            if (session == null) {
                say("发现 $endpoint，正在自动连接…")
                connect(endpoint)
            }
        }
    }

    /** Read every launcher that can answer Home, then write the result into the shared task box. */
    suspend fun detectHome() {
        val s = session ?: return
        beginTask("检测桌面", "正在读取当前主页与可用桌面")
        try {
            val (home, candidates) = withContext(Dispatchers.IO) {
                TvOps.currentHome(s.client) to TvOps.homeCandidates(s.client)
            }
            homeCandidates = candidates
            val message = if (candidates.isEmpty()) {
                "只读到当前主页：${home.ifBlank { "未知" }}"
            } else {
                "找到 ${candidates.size} 个桌面候选"
            }
            log(message)
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val message = e.message ?: "桌面检测失败"
            endTask(false, message)
            say(message)
        }
    }

    /** Restore the TV's original power-on launcher settings, keeping desktops installed. */
    suspend fun restoreBootSettings() {
        val s = session ?: run { say("请先连接电视"); return }
        beginTask("还原开机设置", "正在恢复电视原厂开机桌面")
        try {
            val pkg = installedTarget?.pkg ?: guardTarget?.pkg ?: "app.orchard.tv"
            val component = installedTarget?.component ?: guardTarget?.component ?: "app.orchard.tv/.MainActivity"
            val applied = withContext(Dispatchers.IO) {
                TvOps.restoreBootLaunch(s.client, pkg, component)
            }
            refreshBootInfo()
            val message = if (applied.isEmpty()) {
                "没有找到本工具写入的开机设置，电视可能本来就是原厂桌面"
            } else {
                applied.forEach { log("还原开机：$it") }
                "已还原开机设置，重启电视后回到原厂桌面"
            }
            log(message)
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val message = e.message ?: "还原失败"
            endTask(false, message)
            say(message)
        }
    }

    /** Re-read the vendor power-on properties so users can confirm direct-to-desktop setup. */
    suspend fun refreshBootInfo() {
        val s = session ?: return
        val text = withContext(Dispatchers.IO) {
            runCatching { TvOps.bootLaunchInfo(s.client) }.getOrDefault("读取失败")
        }
        bootInfo = text
    }

    /** Discover every launcher on this TV so any third-party desktop can be the guard target. */
    suspend fun detectGuardTargets() {
        val s = session ?: run { say("请先连接电视"); return }
        refreshBootInfo()
        beginTask("检测桌面", "正在读取电视上的桌面应用")
        try {
            val (components, labels) = withContext(Dispatchers.IO) {
                val found = TvOps.homeCandidates(s.client)
                val known = if (apps.isNotEmpty()) apps else runCatching { TvOps.apps(s.client) }.getOrDefault(emptyList())
                found to known.associate { it.pkg to it.displayName }
            }
            val targets = components.distinct().map { component ->
                val pkg = component.substringBefore('/')
                GuardTarget(pkg, component, labels[pkg].orEmpty())
            }
            guardTargets = targets
            homeCandidates = components
            if (guardTarget != null && targets.none { it.component == guardTarget?.component }) guardTarget = null
            if (guardTarget == null && targets.size == 1) guardTarget = targets.first()
            val message = if (targets.isEmpty()) {
                "没找到可响应主页键的桌面，请先安装第三方桌面"
            } else {
                "找到 ${targets.size} 个桌面，选一个作为守护目标"
            }
            log(message)
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val message = e.message ?: "桌面检测失败"
            endTask(false, message)
            say(message)
        }
    }

    fun chooseGuardTarget(component: String) {
        val wasEnabled = guard.enabled
        guardTarget = guardTargets.firstOrNull { it.component == component }
        val message = guardTarget?.let { "守护目标：${it.displayLabel}" } ?: "已取消守护目标"
        log(message)
        say(message)
        if (wasEnabled && guardTarget != null) {
            stopGuard()
            startGuard()
        }
    }

    /** Open the TV's accessibility settings; the owner enables a launcher's guard service there. */
    suspend fun openAccessibilitySettings() {
        val s = session ?: run { say("请先连接电视"); return }
        beginTask("打开电视无障碍设置")
        try {
            val message = withContext(Dispatchers.IO) { TvOps.openAccessibilitySettings(s.client) }
            log(message)
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val message = e.message ?: "打开无障碍设置失败"
            log(message)
            endTask(false, message)
            say(message)
        }
    }

    suspend fun setHomeComponent(component: String) {
        val s = session ?: return
        beginTask("切换桌面", component)
        try {
            val out = withContext(Dispatchers.IO) { TvOps.setHome(s.client, component) }
            val ok = !out.contains("Error", ignoreCase = true) && !out.contains("not found", ignoreCase = true)
            val message = if (ok) "已设置主页：$component" else "电视拒绝了：${out.trim().take(100)}"
            log(message)
            endTask(ok, message)
            say(message)
            if (ok) {
                info = info?.copy(home = component)
                refresh()
            }
        } catch (e: Exception) {
            val message = e.message ?: "切换桌面失败"
            endTask(false, message)
            say(message)
        }
    }

    /** A plain-text report the owner can copy into a bug report; no account or Wi-Fi data. */
    fun deviceReport(): String {
        val i = info
        val m = memory
        val st = storage
        return buildString {
            append("乐享电视管家 · 设备检测报告\n")
            append("时间：${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())}\n")
            append("机型：${i?.displayName ?: "未知"}\n")
            append("品牌：${i?.brand?.ifBlank { "未知" } ?: "未知"}\n")
            append("系统：Android ${i?.android ?: "未知"} (SDK ${i?.sdk ?: 0}) · ${i?.abi ?: "未知"}\n")
            append("当前主页：${i?.home?.ifBlank { "未知" } ?: "未知"}\n")
            if (homeCandidates.isNotEmpty()) {
                append("桌面候选（${homeCandidates.size}）：\n")
                homeCandidates.forEach { append("  · $it\n") }
            }
            append("可用内存：${m?.let { fmtBytes(it.availKb * 1024) } ?: "未知"}\n")
            append("剩余空间：${st?.let { fmtBytes(it.freeKb * 1024) } ?: "未知"}\n")
            append("桌面守护：${if (guard.enabled) "${guard.label} · 已恢复 ${guard.restores} 次" else "未开启"}\n")
            append("已安装桌面：${if (i?.desktopInstalled == true) "是" else "否"}\n")
            if (bootInfo.isNotBlank()) append("开机组件：\n${bootInfo.lines().joinToString("\n") { "  · $it" }}\n")
        }
    }

    suspend fun refresh() {
        val s = session ?: return
        runCatching {
            withContext(Dispatchers.IO) {
                val mem = async { runCatching { TvOps.memory(s.client) }.getOrNull() }
                val store = async { runCatching { TvOps.storage(s.client) }.getOrNull() }
                val m = mem.await()
                val st = store.await()
                withContext(Dispatchers.Main) {
                    if (m != null) memory = m
                    if (st != null) storage = st
                }
            }
        }
    }

    // ---- cleaning ----

    suspend fun scanJunk() {
        val s = session ?: return
        if (scanningJunk) return
        scanningJunk = true
        cleanResult = null
        beginTask("扫描垃圾", "正在统计缓存、残留和安装包")
        try {
            log("扫描垃圾")
            val (mem, store, list) = withContext(Dispatchers.IO) { TvOps.scanJunk(s.client) }
            junk = list
            memory = mem
            storage = store
            scannedOnce = true
            val total = list.filter { it.bytes > 0 }.sumOf { it.bytes }
            val message = if (total > 0) "发现 ${fmtBytes(total)} 可清理" else "电视很干净，没有找到垃圾"
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val message = e.message ?: "扫描失败"
            endTask(false, message)
            say(message)
        } finally {
            scanningJunk = false
        }
    }

    fun toggleJunk(kind: JunkKind) {
        junk = junk.map { if (it.kind == kind) it.copy(enabled = !it.enabled) else it }
    }

    suspend fun clean() {
        val s = session ?: return
        if (cleaning) return
        val selected = junk.filter { it.enabled && it.bytes > 0 }
        if (selected.isEmpty()) {
            say("先勾选要清理的项目")
            return
        }
        cleaning = true
        beginTask("清理垃圾", "正在删除 ${selected.size} 类项目")
        try {
            log("清理 ${selected.joinToString { it.kind.title }}")
            taskStep(0.4f, "正在清理 ${selected.joinToString { it.kind.title }}")
            val result = withContext(Dispatchers.IO) { TvOps.clean(s.client, selected) }
            cleanResult = result
            junk = emptyList()
            scannedOnce = true
            taskStep(0.8f, "正在复查可用空间")
            refresh()
            val message = "清理完成，释放 ${fmtBytes(result.freedStorage)}"
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val message = e.message ?: "清理失败"
            endTask(false, message)
            say(message)
        } finally {
            cleaning = false
        }
    }

    suspend fun boost() {
        val s = session ?: return
        if (boosting) return
        boosting = true
        beginTask("一键加速", "正在结束后台进程并清理缓存")
        try {
            log("一键加速")
            taskStep(0.35f, "正在结束后台进程")
            val result = withContext(Dispatchers.IO) { TvOps.boost(s.client) }
            cleanResult = result
            taskStep(0.8f, "正在复查可用内存")
            refresh()
            val message = "加速完成，可用内存 +${fmtBytes(result.freedMemory)}"
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val message = e.message ?: "加速失败"
            endTask(false, message)
            say(message)
        } finally {
            boosting = false
        }
    }

    // ---- smart install from GitHub ----

    /** Pick a download line: "auto", or a [Mirrors] id. Triggers a fresh check. */
    fun setMirror(id: String) {
        mirrorChoice = id
        prefs.edit().putString("mirror", id).apply()
        releases = emptyMap()
        releaseError = null
        activeMirror = null
        Github.resetDead()
    }

    private fun rememberMirror() {
        val id = Github.lastGood ?: return
        lastGoodMirror = id
        prefs.edit().putString("mirror.last", id).apply()
        activeMirror = Mirrors.byId(id)?.label
    }

    /**
     * Where the 「浏览器下载」 button should go. The public accelerators only forward files, they
     * cannot render the release page, so this is the real github.com address.
     */
    fun releasePageUrl(specId: String): String {
        val spec = runCatching { DesktopCatalog.spec(specId) }.getOrNull() ?: return "https://github.com"
        return "${spec.page}/releases/latest"
    }

    suspend fun fetchReleases(force: Boolean = false) {
        if (releaseLoading) return
        if (releases.isNotEmpty() && !force) return
        if (force) Github.resetDead()
        releaseLoading = true
        releaseError = null
        beginTask("检查桌面版本", "正在读取最新版本，会自动切换线路")
        try {
            val failures = java.util.Collections.synchronizedList(mutableListOf<String>())
            // All desktops are probed at once; a slow one no longer delays the others.
            val result = withContext(Dispatchers.IO) {
                DesktopCatalog.specs.map { spec ->
                    async {
                        runCatching { Github.latest(spec, mirrorChoice, lastGoodMirror) }
                            .onFailure { failures += "${spec.label}：${it.message}" }
                            .getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }
            rememberMirror()
            releases = result.associateBy { it.id }
            if (result.isEmpty()) {
                val reason = failures.firstOrNull()?.substringAfter("：")?.take(60) ?: "网络不可用"
                throw AdbException("读不到版本（$reason），换个线路或稍后再试")
            }
            val via = activeMirror?.let { " · 线路 $it" }.orEmpty()
            val message = "已获取 ${result.size} 个桌面的最新版本$via"
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            releaseError = e.message ?: "读取失败"
            endTask(false, releaseError.orEmpty())
            say(releaseError.orEmpty())
        } finally {
            releaseLoading = false
        }
    }

    // ---- self update ----

    private fun updateFile(tag: String): File =
        File(app.cacheDir, "lexiang-update-${tag.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")

    /** Checks this app's own GitHub release. Safe to call on every home-screen entry. */
    suspend fun checkUpdate(force: Boolean = false) {
        if (updateChecking) return
        if (!force && updateChecked) return
        updateChecking = true
        updateError = null
        beginTask("检查更新", "正在读取 GitHub 最新版本")
        try {
            val found = withContext(Dispatchers.IO) {
                Updater.check(BuildConfig.VERSION_NAME, mirrorChoice, lastGoodMirror)
            }
            rememberMirror()
            val skipped = prefs.getString("update.skipped", "")
            update = found?.takeIf { it.tag != skipped }
            updateReady = found?.let { updateFile(it.tag).let { f -> f.isFile && f.length() > 200_000 } } ?: false
            updateChecked = true
            val message = if (update == null) {
                "当前已是最新版本 ${BuildConfig.VERSION_NAME}"
            } else {
                "发现新版本 ${update?.version}，可以直接下载安装"
            }
            log(message)
            endTask(true, message)
            if (update != null) say(message)
        } catch (e: Exception) {
            updateError = e.message ?: "检查更新失败"
            log(updateError.orEmpty())
            endTask(false, updateError.orEmpty())
        } finally {
            updateChecking = false
        }
    }

    suspend fun downloadUpdate() {
        val u = update ?: run { say("还没有可下载的新版本"); return }
        if (updateDownloading) return
        updateDownloading = true
        updateError = null
        beginTask("下载更新", "正在下载 ${u.version}")
        val dest = updateFile(u.tag)
        try {
            if (!validApk(dest)) {
                if (dest.exists()) dest.delete()
                withContext(Dispatchers.IO) {
                    Github.download(u.asset, dest, mirrorChoice, lastGoodMirror) { sent, total ->
                        progress(sent, total, "下载更新")
                    }
                }
                rememberMirror()
            }
            // Never flag a truncated download as ready, otherwise "安装" opens a broken APK.
            if (!validApk(dest)) {
                runCatching { dest.delete() }
                throw IllegalStateException("更新包下载不完整，请重新下载")
            }
            updateReady = true
            val message = "更新包已下载，点「安装」完成升级"
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            updateError = e.message ?: "下载更新失败"
            log(updateError.orEmpty())
            endTask(false, updateError.orEmpty())
            say(updateError.orEmpty())
        } finally {
            updateDownloading = false
        }
    }

    /**
     * Opens the system installer for the downloaded update. Since API 26 this requires
     * REQUEST_INSTALL_PACKAGES (declared in the manifest) — without "安装未知应用" the installer
     * silently refuses the request and the button looks dead. [PhoneInstaller] tries several
     * URI/action/component combinations on the main thread (no `resolveActivity` gate) and mirrors
     * the APK to a public Download path, so the owner always gets a clear prompt or a fallback path.
     */
    fun installUpdate() {
        val u = update ?: run { say("还没有可安装的新版本"); return }
        val file = updateFile(u.tag)
        if (!validApk(file)) {
            runCatching { file.delete() }
            updateReady = false
            say("更新包不完整，请重新下载")
            return
        }
        if (!PhoneInstaller.canInstall(app)) {
            pendingPermissionAction = { installUpdate() }
            say(PhoneInstaller.openInstallPermission(app))
            log("等待安装权限：${u.version}")
            return
        }
        val err = PhoneInstaller.install(app, file)
        if (err.isEmpty()) {
            say("已打开安装器，请按提示完成升级")
            log("打开安装器：${u.version}")
        } else {
            if (err.contains("不是完整的 APK")) {
                runCatching { file.delete() }
                updateReady = false
            }
            log("打开安装器失败：${u.version} $err")
            say(err)
        }
    }

    /** Called from MainActivity.onResume: finish an install that was paused for permission. */
    fun onResume() {
        pendingPermissionAction?.let { resume ->
            if (PhoneInstaller.canInstall(app)) {
                pendingPermissionAction = null
                resume()
            }
        }
        pingIfStale()
    }

    private var lastPingAt = 0L

    /**
     * After the owner comes back to the app, confirm the link is still alive so the card never
     * claims "已连接" while the TV has gone to sleep or switched Wi-Fi. Skipped while a task owns
     * the connection and rate-limited so quick app switches do not add shell traffic.
     */
    private fun pingIfStale() {
        val s = session ?: return
        if (connecting || task.running) return
        val now = System.currentTimeMillis()
        if (now - lastPingAt < 15_000) return
        lastPingAt = now
        guardScope.launch {
            val alive = withContext(Dispatchers.IO) {
                // 4 s is plenty for a healthy LAN shell; the old 8 s left a dead TV looking
                // "已连接" for far too long after the app returned to the foreground.
                runCatching { s.client.shell("echo lx-alive", 4_000).contains("lx-alive") }.getOrDefault(false)
            }
            if (!alive) main.post { markLost(s.client) }
        }
    }

    fun skipUpdate() {
        update?.let { prefs.edit().putString("update.skipped", it.tag).apply() }
        update = null
        updateReady = false
        say("已跳过这个版本")
    }

    // ---- curated online desktops ----

    suspend fun fetchOnlineDesktops(force: Boolean = false) {
        if (onlineLoading) return
        if (onlineReleases.isNotEmpty() && !force) return
        onlineLoading = true
        beginTask("在线桌面", "正在读取 4 个 GitHub 桌面项目")
        try {
            val loaded = withContext(Dispatchers.IO) {
                OnlineDesktops.all.map { d ->
                    async {
                        runCatching { Github.latestAny(d.repo, d.label, mirrorChoice, lastGoodMirror) }.getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }
            rememberMirror()
            onlineReleases = loaded.associateBy { it.repo }
            // Icons and screenshots come from raw.githubusercontent.com and are often slower than
            // the API. Load them independently so a failed image never hides the whole card.
            withContext(Dispatchers.IO) {
                loadAppIcons()
                loadThumbs()
            }
            val failed = OnlineDesktops.all.size - loaded.size
            val message = if (failed == 0) {
                "已获取 ${loaded.size} 个在线桌面的版本"
            } else {
                "已获取 ${loaded.size} 个在线桌面版本，$failed 个读取失败（可点 GitHub 查看）"
            }
            log(message)
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val message = e.message ?: "读取在线桌面失败"
            endTask(false, message)
            say(message)
        } finally {
            onlineLoading = false
        }
    }

    /** Load each desktop's real launcher icon, trying repo icon paths then the owner avatar. */
    suspend fun loadAppIcons() = withContext(Dispatchers.IO) {
        val pairs = OnlineDesktops.all.map { d ->
            async {
                for (iconUrl in d.iconUrls()) {
                    if (iconUrl.isBlank()) continue
                    val bytes = fetchImage(iconUrl) ?: continue
                    val bitmap = decodeThumb(bytes, square = true) ?: continue
                    return@async d.id to bitmap
                }
                null
            }
        }.awaitAll().filterNotNull()
        if (pairs.isNotEmpty()) withContext(Dispatchers.Main) { appIcons = appIcons + pairs.toMap() }
    }

    /**
     * Race every mirror for one image; a 403 or slow line must not hold up the others.
     * Icons come from raw.githubusercontent.com, whose reachability is unrelated to the API hosts
     * that populate Github's dnsDead set. Do not filter by usable() here: a line that failed an API
     * lookup may still serve images, and filtering left every card without an icon after the
     * version check marked lines dead.
     */
    private suspend fun fetchImage(url: String): ByteArray? = withContext(Dispatchers.IO) {
        Mirrors.order(mirrorChoice, lastGoodMirror).map { mirror ->
            async { runCatching { Github.bytes(mirror.wrap(url), 12_000) }.getOrNull() }
        }.awaitAll().firstOrNull { bytes -> bytes != null && bytes.isNotEmpty() }
    }

    suspend fun loadThumbs() = withContext(Dispatchers.IO) {
        val pairs = OnlineDesktops.all.map { d ->
            async {
                val bytes = fetchImage(d.thumbUrl) ?: return@async null
                val bitmap = decodeThumb(bytes) ?: return@async null
                d.id to bitmap
            }
        }.awaitAll().filterNotNull()
        if (pairs.isNotEmpty()) withContext(Dispatchers.Main) { thumbnails = thumbnails + pairs.toMap() }
    }

    private fun decodeThumb(bytes: ByteArray, square: Boolean = false): ImageBitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val maxW = if (square) 192 else 480
        val maxH = if (square) 192 else 320
        var sample = 1
        while (bounds.outWidth / (sample * 2) > maxW || bounds.outHeight / (sample * 2) > maxH) sample *= 2
        BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )?.asImageBitmap()
    }.getOrNull()

    suspend fun installOnlineDesktop(id: String) {
        val d = OnlineDesktops.spec(id)
        if (task.running) {
            say("请等当前任务完成")
            return
        }
        var lookupShown = false
        val cached = onlineReleases[d.repo]
        if (cached == null) {
            beginTask("安装 ${d.label}", "正在确认最新版本")
            lookupShown = true
        }
        val release = cached ?: runCatching {
            withContext(Dispatchers.IO) { Github.latestAny(d.repo, d.label, mirrorChoice, lastGoodMirror) }
        }.getOrNull()
        if (release == null) {
            val message = "读不到 ${d.label} 的版本，换个线路再试"
            if (lookupShown) endTask(false, message)
            say(message)
            return
        }
        var asset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
        var label = d.label
        var tag = release.tag.ifBlank { "latest" }
        if (asset == null) {
            if (!lookupShown) {
                beginTask("安装 ${d.label}", "正在历史版本里查找 APK")
                lookupShown = true
            }
            val found = withContext(Dispatchers.IO) {
                Github.findApkInHistory(d.repo, mirrorChoice, lastGoodMirror)
            }
            if (found == null) {
                val message = "${d.label} 最近 ${Github.HISTORY_LIMIT} 个版本都没有 APK，请到 GitHub 页面下载"
                if (lookupShown) endTask(false, message)
                say(message)
                return
            }
            asset = found.second
            label = "${d.label} ${found.first}"
            tag = found.first
        }
        installAsset(asset, label, "online-$id-$tag")
    }

    // ---- GitHub app search ----

    fun changeAppSearchQuery(value: String) {
        appSearchQuery = value
    }

    suspend fun searchGithubApps(query: String = appSearchQuery) {
        if (appSearching) return
        val q = query.trim().ifBlank { "tv launcher" }
        appSearching = true
        appSearchError = null
        beginTask("搜索 GitHub 应用", "正在搜索 $q")
        try {
            val text = withContext(Dispatchers.IO) { Github.searchRepositories(q, mirrorChoice, lastGoodMirror) }
            rememberMirror()
            val repos = GithubSearch.repos(text)
            // Each repository's release + history lookup is independent; run them together so
            // the whole result page arrives in the time of the slowest single repo, not the sum.
            val hits = withContext(Dispatchers.IO) {
                repos.take(6).map { repo ->
                    async {
                        val release = runCatching {
                            Github.latestAny(repo.repo, repo.name, mirrorChoice, lastGoodMirror)
                        }.getOrNull()
                        var asset = release?.assets?.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                        var tag = release?.tag.orEmpty()
                        var fromHistory = false
                        // The newest tag often ships only source archives. Look through recent releases
                        // so a project with any APK still gets a working one-tap install button.
                        if (asset == null) {
                            val found = runCatching {
                                Github.findApkInHistory(repo.repo, mirrorChoice, lastGoodMirror)
                            }.getOrNull()
                            if (found != null) {
                                tag = found.first
                                asset = found.second
                                fromHistory = true
                            }
                        }
                        GithubAppHit(
                            repo = repo.repo,
                            name = repo.name,
                            desc = repo.desc,
                            url = repo.url,
                            stars = repo.stars,
                            tag = tag,
                            asset = asset,
                            fromHistory = fromHistory,
                        )
                    }
                }.awaitAll()
            }
            appSearchResults = hits
            val message = if (hits.isEmpty()) "没有找到相关电视应用" else "找到 ${hits.size} 个仓库，${hits.count { it.asset != null }} 个带 APK"
            log(message)
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            appSearchError = e.message ?: "搜索失败"
            endTask(false, appSearchError.orEmpty())
            say(appSearchError.orEmpty())
        } finally {
            appSearching = false
        }
    }

    suspend fun installGithubApp(hit: GithubAppHit) {
        var asset = hit.asset
        var label = hit.name
        if (asset == null) {
            beginTask("查找安装包", "在 ${hit.repo} 的历史版本里找 APK")
            val found = withContext(Dispatchers.IO) {
                Github.findApkInHistory(hit.repo, mirrorChoice, lastGoodMirror)
            }
            if (found == null) {
                val message = "这个仓库最近的 ${Github.HISTORY_LIMIT} 个版本都没有 APK，可打开 GitHub 页面手动下载"
                endTask(false, message)
                say(message)
                return
            }
            asset = found.second
            label = "${hit.name} ${found.first}"
        }
        installAsset(asset, label, "search-${hit.repo.replace('/', '-')}-${hit.tag.ifBlank { "latest" }}")
    }

    /** Download any release APK and push it to the TV without touching its Home setting. */
    private suspend fun installAsset(asset: ReleaseAsset, label: String, tag: String): File? {
        val s = session ?: run { say("请先连接电视"); return null }
        if (!beginInstall()) return null
        try {
            beginTask("安装 $label", "准备 ${asset.name}")
            push = PushState(stage = PushStage.Preparing, title = label, detail = "准备安装包")
            // Key the cache by both tag and asset name so two versions/releases of the same repo
            // never reuse each other's APK. This was a source of "install fails" on repeated searches.
            val safeTag = "$tag-${asset.name}".replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)
            val dest = File(app.cacheDir, "$safeTag.apk")
            // Leftovers from a killed download are removed up front so cacheDir never fills up.
            app.cacheDir.listFiles().orEmpty()
                .filter { it.isFile && it.name.startsWith("$safeTag.apk.part") }
                .forEach { runCatching { it.delete() } }
            try {
                if (!validApk(dest)) {
                    // Never reuse a leftover file: an older build with the same name, or a truncated
                    // download from a killed process, would fail `pm install` forever with "解析错误".
                    if (dest.exists()) dest.delete()
                    taskStep(0.02f, "正在下载 ${asset.name}")
                    stageInstall("正在下载 ${asset.name}")
                    withContext(Dispatchers.IO) {
                        Github.download(asset, dest, mirrorChoice, lastGoodMirror) { sent, total ->
                            progress(sent, total, "下载", weight = 0.5f)
                        }
                    }
                    rememberMirror()
                    if (!validApk(dest)) {
                        runCatching { dest.delete() }
                        throw AdbException("下载的安装包不完整，无法解析，请重试或换条线路")
                    }
                    log("下载完成 ${fmtBytes(dest.length())}")
                } else {
                    log("复用已下载的安装包 ${asset.name}")
                    progress(dest.length(), dest.length(), "下载", weight = 0.5f)
                }
                taskStep(0.52f, "正在推送到电视")
                push = push.copy(stage = PushStage.Sending, detail = "正在推送到电视")
                stageInstall("正在推送到电视")
                val report = withContext(Dispatchers.IO) {
                    Installer.install(
                        client = s.client,
                        local = dest,
                        tag = safeTag,
                        onProgress = { sent, total -> progress(sent, total, "推送", weight = 0.45f, offset = 0.5f) },
                        onStage = { text -> stageInstall(text) },
                    )
                }
                log(report.raw.take(400))
                if (!report.ok) {
                    val message = report.note ?: installFailure(report.raw)
                    push = push.copy(stage = PushStage.Failed, detail = message, raw = report.raw)
                    endTask(false, message)
                    say(message)
                    return null
                }
                push = push.copy(stage = PushStage.Done, detail = "已安装 $label", progress = 1f, raw = report.raw)
                endTask(true, "已安装 $label")
                say("已安装 $label")
                return dest
            } catch (e: Exception) {
                val message = e.message ?: "安装失败"
                log(message)
                push = push.copy(stage = PushStage.Failed, detail = message)
                endTask(false, message)
                say(message)
                return null
            }
        } finally {
            installBusy.set(false)
        }
    }

    // ---- live GitHub app market (weekly / stars / search) ----

    suspend fun selectMarketRank(rank: MarketRank) {
        marketInstalledOnly = false
        if (marketRank == rank) return
        marketRank = rank
        loadMarket()
    }

    fun selectMarketCategory(category: MarketCategory) {
        marketCategory = category
    }

    suspend fun selectMarketInstalled() {
        marketInstalledOnly = true
        refreshMarketInstalled()
        if (weeklyCache == null && starsCache == null && marketRepos.isEmpty() && !marketLoading) {
            loadMarket()
        } else {
            probeMarketApks(installedMarketRepos())
            loadMarketIcons(installedMarketRepos())
        }
    }

    private fun loadMarketInstalled(): Map<String, MarketInstalled> {
        val out = mutableMapOf<String, MarketInstalled>()
        for ((key, value) in prefs.all) {
            if (!key.startsWith("market.installed.") || value !is String) continue
            MarketInstalled.decode(value)?.let { out[it.repo] = it }
        }
        return out
    }

    /** Re-checks the recorded packages against the packages currently on the TV. */
    suspend fun refreshMarketInstalled() {
        val records = marketInstalled
        if (records.isEmpty()) {
            marketInstalledNow = emptyMap()
            return
        }
        val pkgs = withContext(Dispatchers.IO) {
            val s = session
            if (s != null) {
                runCatching { TvOps.apps(s.client).map { it.pkg }.toSet() }.getOrNull()
            } else null
        } ?: apps.map { it.pkg }.toSet()
        marketInstalledNow = records.mapValues { (_, v) -> v.pkg in pkgs }
    }

    /** Remembers what was just pushed & installed so the card flips to 已安装 (or 可更新). */
    private fun recordMarketInstalled(repo: String, pkg: String, tag: String) {
        val record = MarketInstalled(repo, pkg, tag)
        val key = "market.installed." + repo.replace(Regex("[^A-Za-z0-9._-]"), "_")
        prefs.edit().putString(key, MarketInstalled.encode(record)).apply()
        main.post { marketInstalled = marketInstalled + (repo to record) }
    }

    fun isMarketInstalled(repo: String): Boolean = marketInstalledNow[repo] == true

    /** Installed on the TV and a newer release tag is available than the one we installed. */
    fun marketHasUpdate(repo: String): Boolean {
        if (!isMarketInstalled(repo)) return false
        val installed = marketInstalled[repo]?.tag ?: return false
        val latest = marketApks[repo]?.tag ?: return false
        return newerTag(latest, installed)
    }

    /** All installed market apps, pulled from whichever ranking caches are already loaded. */
    fun installedMarketRepos(): List<MarketRepo> {
        val pool = buildList {
            addAll(marketRepos)
            weeklyCache?.let { addAll(it) }
            starsCache?.let { addAll(it) }
        }.distinctBy { it.repo }
        return pool.filter { isMarketInstalled(it.repo) }
    }

    fun marketUpdatableCount(): Int = marketInstalled.keys.count { marketHasUpdate(it) }

    fun findMarketRepo(repo: String): MarketRepo? =
        marketRepos.firstOrNull { it.repo == repo } ?: installedMarketRepos().firstOrNull { it.repo == repo }

    fun changeMarketQuery(value: String) {
        marketQuery = value
    }

    suspend fun submitMarketQuery(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        marketRank = MarketRank.SEARCH
        marketQuery = q
        loadMarket(force = true)
    }

    suspend fun loadMarket(force: Boolean = false) {
        if (marketLoading) return
        val rank = marketRank
        val query = marketQuery.trim()
        if (rank == MarketRank.SEARCH && query.isEmpty()) {
            marketRepos = emptyList()
            marketError = null
            return
        }
        if (!force && rank == MarketRank.WEEKLY && weeklyCache != null) {
            marketRepos = weeklyCache!!
            marketError = null
            marketMirror = activeMirror
            probeMarketApks(weeklyCache!!)
            loadMarketIcons(weeklyCache!!)
            return
        }
        if (!force && rank == MarketRank.STARS && starsCache != null) {
            marketRepos = starsCache!!
            marketError = null
            marketMirror = activeMirror
            probeMarketApks(starsCache!!)
            loadMarketIcons(starsCache!!)
            return
        }
        if (!force && rank == MarketRank.SEARCH && query == lastMarketQuery && marketRepos.isNotEmpty()) return
        marketLoading = true
        marketError = null
        beginTask(
            when (rank) {
                MarketRank.WEEKLY -> "本周热度榜"
                MarketRank.STARS -> "按星排名"
                MarketRank.SEARCH -> "搜索应用"
            },
            "正在读取 GitHub 项目（多通道）",
        )
        try {
            val list = withContext(Dispatchers.IO) {
                when (rank) {
                    MarketRank.WEEKLY -> Market.weekly(mirrorChoice, lastGoodMirror)
                    MarketRank.STARS -> Market.byStars(mirrorChoice, lastGoodMirror)
                    MarketRank.SEARCH -> Market.search(query, mirrorChoice, lastGoodMirror)
                }
            }
            rememberMirror()
            when (rank) {
                MarketRank.WEEKLY -> weeklyCache = list
                MarketRank.STARS -> starsCache = list
                MarketRank.SEARCH -> lastMarketQuery = query
            }
            marketRepos = list
            marketLoading = false
            marketMirror = activeMirror
            val msg = if (rank == MarketRank.SEARCH) "找到 ${list.size} 个相关项目" else "已加载 ${list.size} 个热门项目"
            log(msg)
            endTask(true, msg)
            probeMarketApks(list)
            loadMarketIcons(list)
        } catch (e: Exception) {
            marketLoading = false
            marketError = e.message ?: "读取失败，请重试"
            endTask(false, marketError.orEmpty())
            say(marketError.orEmpty())
        }
    }

    /** The connected TV's ABI list, falling back to common TV architectures before connecting. */
    private fun tvAbis(): Array<String> {
        val primary = info?.abi?.trim().orEmpty()
        val fallback = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        return if (primary.isNotEmpty()) {
            (listOf(primary) + fallback.filterNot { it.equals(primary, ignoreCase = true) }).toTypedArray()
        } else fallback.toTypedArray()
    }

    /** Loads owner avatars once, racing mirrors via the shared [fetchImage] helper. */
    private fun loadMarketIcons(list: List<MarketRepo>) {
        if (list.isEmpty()) return
        marketScope.launch {
            val gate = java.util.concurrent.Semaphore(6)
            list.map { item ->
                async {
                    if (item.repo in marketIcons) return@async
                    gate.acquire()
                    try {
                        val bytes = fetchImage(item.iconUrl)
                        val icon = bytes?.let { decodeThumb(it, square = true) }
                        if (icon != null) main.post { marketIcons = marketIcons + (item.repo to icon) }
                    } finally {
                        gate.release()
                    }
                }
            }.awaitAll()
        }
    }

    /** Probes each repo for a TV-installable APK with limited concurrency, filling cards gradually. */
    private fun probeMarketApks(list: List<MarketRepo>) {
        if (list.isEmpty()) return
        val abis = tvAbis()
        val picked = mirrorChoice
        val lastGood = lastGoodMirror
        marketScope.launch {
            val gate = java.util.concurrent.Semaphore(4)
            list.map { item ->
                async {
                    gate.acquire()
                    try {
                        if (item.repo in marketApks) return@async
                        val apk = Market.bestApk(item.repo, item.label, picked, lastGood, abis)
                        main.post { marketApks = marketApks + (item.repo to apk) }
                    } finally {
                        gate.release()
                    }
                }
            }.awaitAll()
        }
    }

    fun visibleMarketRepos(): List<MarketRepo> {
        if (marketInstalledOnly) return installedMarketRepos()
        val base = marketRepos
        val byCategory = if (marketCategory == MarketCategory.ALL) base else base.filter { it.category == marketCategory }
        return if (marketOnlyInstallable) byCategory.filter { marketApks[it.repo] != null } else byCategory
    }

    /** Download the chosen TV APK and push it to the connected TV through the existing pipeline. */
    suspend fun installMarket(item: MarketRepo) {
        if (session == null) {
            say("请先连接电视，再安装商城应用")
            return
        }
        if (task.running) {
            say("请等当前任务完成")
            return
        }
        val apk = marketApks[item.repo] ?: run {
            // Show a running task while the release is being looked up, so the sheet's button
            // reacts immediately instead of looking dead for a second or two.
            beginTask("安装 ${item.label}", "正在查找可安装的 TV 版本")
            taskStep(0.02f, "正在查找可安装的 TV 版本")
            val looked = withContext(Dispatchers.IO) {
                Market.bestApk(item.repo, item.label, mirrorChoice, lastGoodMirror, tvAbis())
            }
            main.post { marketApks = marketApks + (item.repo to looked) }
            looked
        }
        if (apk == null) {
            val message = "这个仓库最近 ${Github.HISTORY_LIMIT} 个版本都没有 APK，可打开 GitHub 页面查看源码"
            endTask(false, message)
            say(message)
            return
        }
        val safe = item.repo.replace(Regex("[^A-Za-z0-9._-]"), "_")
        // Include the release tag in the cache key so updates download the new build instead of reusing the old one.
        val tagSafe = apk.tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = installAsset(apk.asset, "${item.label} ${apk.tag}", "market-$safe-$tagSafe")
        if (file != null) {
            val pkg = runCatching {
                app.packageManager.getPackageArchiveInfo(file.absolutePath, 0)?.packageName
            }.getOrNull()
            if (pkg != null) {
                recordMarketInstalled(item.repo, pkg, apk.tag)
                // We just watched pm say Success, so the card can flip to 已安装 right away instead
                // of waiting for a full `pm list packages` round-trip on the TV.
                main.post { marketInstalledNow = marketInstalledNow + (item.repo to true) }
            } else {
                refreshMarketInstalled()
            }
        }
    }

    suspend fun installDesktop(specId: String, flavor: String) {
        val s = session ?: run { say("请先连接电视"); return }
        if (!beginInstall()) return
        try {
            installDesktopLocked(s, specId, flavor)
        } finally {
            installBusy.set(false)
        }
    }

    private suspend fun installDesktopLocked(s: Session, specId: String, flavor: String) {
        val spec = runCatching { DesktopCatalog.spec(specId) }.getOrNull() ?: return
        val target = DesktopCatalog.target(specId, flavor)
        val release = releases[specId] ?: runCatching {
            withContext(Dispatchers.IO) { Github.latest(spec, mirrorChoice, lastGoodMirror) }
        }.getOrNull() ?: run { say("读不到版本信息，换个线路再试"); return }
        val asset = release.asset(flavor) ?: run { say("没有 ${target.flavorLabel} 安装包"); return }

        beginTask("安装 ${target.label} ${target.flavorLabel}", "准备 ${asset.name}")
        push = PushState(stage = PushStage.Preparing, title = target.label, detail = "准备安装包")
        // The release tag is part of the cache name: a stale APK from an older version used to be
        // reused for every later install because the name was just `github-<spec>-<flavor>.apk`.
        val tagSafe = release.tag.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "latest" }
        val dest = File(app.cacheDir, "github-$specId-$flavor-$tagSafe.apk")
        try {
            val prefix = "github-$specId-$flavor"
            app.cacheDir.listFiles().orEmpty()
                .filter { it.isFile && it.name.startsWith(prefix) && it.name != dest.name }
                .filter { it.name.endsWith(".apk") || it.name.contains(".apk.part") }
                .forEach { runCatching { it.delete() } }
            log("下载 ${asset.name} ${String.format(Locale.US, "%.1f", asset.sizeMb)} MB")
            if (!validApk(dest)) {
                if (dest.exists()) dest.delete()
                taskStep(0.02f, "正在下载 ${asset.name}")
                stageInstall("正在下载 ${asset.name}")
                val mirror = withContext(Dispatchers.IO) {
                    Github.download(asset, dest, mirrorChoice, lastGoodMirror) { sent, total ->
                        progress(sent, total, "下载", weight = 0.5f)
                    }
                }
                rememberMirror()
                log("下载线路 ${mirror.label}")
                if (!validApk(dest)) {
                    runCatching { dest.delete() }
                    throw AdbException("下载的安装包不完整，无法解析，请重试或换条线路")
                }
            } else {
                progress(dest.length(), dest.length(), "下载", weight = 0.5f)
            }
            log("下载完成 ${fmtBytes(dest.length())}")

            taskStep(0.52f, "正在推送到电视")
            push = push.copy(stage = PushStage.Sending, detail = "正在推送到电视")
            stageInstall("正在推送到电视")
            val report = withContext(Dispatchers.IO) {
                Installer.install(
                    client = s.client,
                    local = dest,
                    tag = "$specId-$flavor-$tagSafe",
                    onProgress = { sent, total -> progress(sent, total, "推送", weight = 0.33f, offset = 0.5f) },
                    onStage = { text -> stageInstall(text) },
                )
            }
            log(report.raw.take(400))
            taskStep(0.85f, "正在确认安装结果")
            val present = report.ok ||
                withContext(Dispatchers.IO) { runCatching { Installer.installed(s.client, target.pkg) }.getOrDefault(false) }
            if (!present) {
                val message = report.note ?: installFailure(report.raw)
                push = push.copy(stage = PushStage.Failed, detail = message, raw = report.raw)
                endTask(false, message)
                say(message)
                return
            }

            taskStep(0.90f, "正在设置主页与守护")
            stageInstall("正在授予桌面权限")
            withContext(Dispatchers.IO) { TvOps.grantWriteSecure(s.client, target.pkg) }
            if (target.guardService != null) {
                stageInstall("正在启用桌面守护服务")
                withContext(Dispatchers.IO) { TvOps.enableGuard(s.client, target.pkg, target.guardService) }
                log("已启用守护服务 ${target.guardService}")
            }
            stageInstall("正在设置默认主页")
            val homeOutput = withContext(Dispatchers.IO) { TvOps.setHome(s.client, target.component) }
            log(homeOutput.trim().take(160))
            // Vendor-private power-on properties: some firmwares ignore set-home-activity at boot
            // and open the stock launcher first, then the guard pulls it back seconds later.
            val sdk = info?.sdk?.takeIf { it > 0 } ?: latestSdk(s.client)
            stageInstall("正在配置开机直达")
            val bootApplied = withContext(Dispatchers.IO) {
                TvOps.configureBootLaunch(s.client, target.pkg, target.component, sdk)
            }
            bootApplied.forEach { log("开机直达：$it") }
            stageInstall("正在打开桌面并确认主页")
            withContext(Dispatchers.IO) { runCatching { TvOps.startDesktop(s.client, target.component) } }
            // One targeted read instead of a full device-info round-trip (which re-lists packages).
            val homeNow = withContext(Dispatchers.IO) { runCatching { TvOps.currentHome(s.client) }.getOrDefault("") }
            val base = info ?: TvInfo("", "", "", sdk, "", "", false)
            info = base.copy(
                home = homeNow.ifBlank { base.home },
                hasDesktop = true,
                desktopPackages = (base.desktopPackages + target.pkg).distinct(),
            )

            installedTarget = target
            val ok = homeNow.startsWith(target.pkg)
            val bootHint = if (bootApplied.isEmpty()) "" else "，已配置开机直达"
            val message = when {
                ok -> "已安装并接管主页键$bootHint"
                report.note != null -> report.note + bootHint
                else -> "已安装。请在电视上按主页键，选择「${target.label}」并勾选「始终」"
            }
            push = push.copy(stage = PushStage.Done, detail = message, progress = 1f, raw = report.raw)
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val message = e.message ?: "安装失败"
            log(message)
            push = push.copy(stage = PushStage.Failed, detail = message)
            endTask(false, message)
            say(message)
        }
    }

    fun launchDesktop() {
        val s = session ?: return
        val target = installedTarget ?: inferTarget() ?: run { say("还没有安装可启动的桌面"); return }
        scopeLaunch {
            val out = withContext(Dispatchers.IO) { TvOps.startDesktop(s.client, target.component) }
            if (out.contains("Error", ignoreCase = true)) say("电视上没有找到 ${target.label}") else say("已打开 ${target.label}")
        }
    }

    private fun scopeLaunch(block: suspend () -> Unit) {
        guardScope.launch { block() }
    }

    /** Current SDK of the connected TV, read live so brand-specific setup sees the right value. */
    private fun latestSdk(client: com.lexiang.tv.tool.core.AdbClient): Int =
        runCatching { client.shell("getprop ro.build.version.sdk", 12_000).trim().toIntOrNull() ?: 0 }
            .getOrDefault(info?.sdk ?: 0)

    /** Which desktop guard should watch: the last one installed, or one already on the TV. */
    private fun inferTarget(): DesktopTarget? {
        installedTarget?.let { return it }
        val packages = info?.desktopPackages.orEmpty()
        return when {
            packages.any { it.startsWith("app.halotv.launcher") } -> DesktopCatalog.target("halo", "standard")
            packages.any { it.startsWith("app.orchard.tv") } -> DesktopCatalog.target("aerial", "standard")
            else -> null
        }
    }

    /** Restore Home if the television flips back to the stock launcher while the tool is open. */
    fun startGuard() {
        if (guardJob?.isActive == true) return
        val target = guardTarget ?: inferTarget()?.let {
            GuardTarget(it.pkg, it.component, it.label)
        } ?: run {
            say("请先到「桌面候选」选择守护目标，或安装 Aerial TV / Halo TV")
            return
        }
        guardTarget = target
        guard = GuardState(true, target.displayLabel, target.pkg, "守护已开启", 0)
        log("守护 ${target.displayLabel}")
        guardJob = guardScope.launch {
            while (isActive) {
                delay(20_000)
                val s = session ?: continue
                // Pre-6.0 has no reliable "preferred Home" query: the resumed activity is just
                // whatever is on screen, so treating it as Home would yank the viewer out of
                // whatever they are watching. Re-assert the setting instead, without stealing focus.
                val sdk = info?.sdk ?: 99
                if (sdk in 1..22) {
                    runCatching { TvOps.setHome(s.client, target.component) }
                    main.post {
                        guard = guard.copy(lastCheck = "旧系统 · 已重申默认桌面 · ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())}")
                    }
                    continue
                }
                val home = runCatching { TvOps.currentHome(s.client) }.getOrNull() ?: continue
                if (home.startsWith(target.pkg)) {
                    main.post { guard = guard.copy(lastCheck = "主页正常 · ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())}") }
                } else {
                    runCatching { TvOps.setHome(s.client, target.component) }
                    runCatching { TvOps.startDesktop(s.client, target.component) }
                    main.post {
                        guard = guard.copy(restores = guard.restores + 1, lastCheck = "刚刚恢复了主页")
                    }
                    log("守护：主页被改为 $home，已恢复")
                    say("守护：已把主页恢复到 ${target.displayLabel}")
                }
            }
        }
    }

    fun stopGuard() {
        guardJob?.cancel()
        guardJob = null
        main.post {
            if (guard.enabled) guard = guard.copy(enabled = false, lastCheck = "守护已关闭")
        }
    }

    /**
     * Turns what `pm` printed into one sentence the owner can act on. The code, not the whole
     * message, decides: every firmware prints a different sentence around the same failure.
     */
    private fun installFailure(output: String): String {
        val text = output.trim()
        val code = Regex("INSTALL_[A-Z_]+").find(text)?.value
        return when {
            code == null && text.isBlank() -> "安装失败：电视没有回应。请亮屏后重试，或用 TV 的文件管理器安装"
            code == null -> "安装失败：${text.replace("\n", " ").take(120)}"
            code.endsWith("UPDATE_INCOMPATIBLE") || code.endsWith("VERSION_DOWNGRADE") ->
                "电视上已有同包名、不同签名的版本。先卸载旧版再装（应用页可卸载）"
            code.endsWith("INSUFFICIENT_STORAGE") -> "电视空间不足，先用「垃圾清理」清一次再装"
            code.endsWith("USER_RESTRICTED") || code.endsWith("UNKNOWN_SOURCES") ->
                "电视禁止了后台安装，请在电视设置里允许「未知来源」"
            code.endsWith("VERIFICATION_FAILURE") ->
                "电视厂商的安装校验拦下了后台安装（不是安装包损坏）。请在电视上点系统安装界面的「安装 / 同意」，或用「多屏互动 / 文件管理」打开安装包"
            code.contains("NO_MATCHING_ABIS") -> "这个安装包与电视芯片不匹配（电视是 ${info?.abi ?: "未知"}）"
            code.endsWith("OLDER_SDK") -> "安装包要求的系统版本比电视高，换低版本试试"
            code.endsWith("ALREADY_EXISTS") -> "电视上已经有这个应用，先卸载再装"
            code.contains("PARSE") || code.endsWith("INVALID_APK") ->
                "安装包不完整或格式不对，多半是传输中断，重新下载再装"
            code.endsWith("TEST_ONLY") -> "这是开发者测试包，电视不接受"
            else -> "$code：${text.replace("\n", " ").take(100)}"
        }
    }

    // ---- push ----

    fun pickWallpaper(uri: Uri?) {
        wallpaperUri = uri
        wallpaperName = uri?.lastPathSegment?.substringAfterLast('/')
        wallpaperPreview = uri?.let { decodePreview(it) }
    }

    private fun decodePreview(uri: Uri): ImageBitmap? = runCatching {
        // A phone photo is often 12 MP; decoded whole that is 48 MB, which the heap cannot take.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        app.contentResolver.openFileDescriptor(uri, "r")?.use { pfd: ParcelFileDescriptor ->
            BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, bounds)
        }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) > 1280) sample *= 2
        app.contentResolver.openFileDescriptor(uri, "r")?.use { pfd: ParcelFileDescriptor ->
            BitmapFactory.decodeFileDescriptor(
                pfd.fileDescriptor,
                null,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )?.asImageBitmap()
        }
    }.getOrNull()

    suspend fun pushWallpaper() {
        val s = session ?: return
        val uri = wallpaperUri ?: run { say("先选择一张图片"); return }
        if (push.stage == PushStage.Sending) return
        beginTask("推送壁纸", "正在读取图片")
        push = PushState(stage = PushStage.Preparing, title = "推送壁纸", detail = "正在读取图片")
        try {
            val file = copyToCache(uri, "wallpaper.jpg") ?: throw AdbException("读不到这张图片")
            val remote = "/sdcard/Pictures/LexiangTV/lexiang_${System.currentTimeMillis()}.jpg"
            push = push.copy(stage = PushStage.Sending, detail = "正在发送 ${fmtBytes(file.length())}")
            withContext(Dispatchers.IO) {
                // SEND fails when the folder is not there yet; the desktop reads it back later.
                s.client.shell("mkdir -p /sdcard/Pictures/LexiangTV", 15_000)
                s.client.push(file, remote, onProgress = { sent, total -> progress(sent, total) })
                // A truncated 0-byte file used to be reported as success. Verify via adbd's own
                // sync STAT — never shell `stat`/`wc`, which minimal firmwares lack (that made a
                // good transfer look truncated). -1 means no size tool answered; push() already
                // confirmed the write completed, so trust it.
                val landed = runCatching { s.client.remoteSize(remote) }.getOrDefault(-1)
                if (landed >= 0 && landed != file.length()) {
                    throw AdbException("图片只传到电视 ${fmtBytes(landed)}，不完整，请重试")
                }
            }
            val target = inferTarget()
            var applied = false
            if (target != null && target.pkg.startsWith("app.orchard.tv")) {
                val output = withContext(Dispatchers.IO) {
                    s.client.shell(
                        "am broadcast -a app.orchard.tv.CONFIG -n ${target.pkg}/.guard.ConfigReceiver --es photo ${TvOps.quote(remote)}",
                        25_000,
                    )
                }
                log(output.trim().take(200))
                applied = output.contains("photo_received", ignoreCase = true)
            }
            val message = if (applied) "已经设为电视壁纸" else "图片已存到电视的 Pictures/LexiangTV，可在桌面壁纸里选它"
            push = push.copy(stage = PushStage.Done, detail = message, progress = 1f)
            endTask(true, message)
            say(if (applied) "壁纸已换好" else "图片已传到电视")
        } catch (e: Exception) {
            val message = e.message ?: "推送失败"
            push = push.copy(stage = PushStage.Failed, detail = message)
            endTask(false, message)
            say(message)
        }
    }

    fun pickApk(uri: Uri?) {
        apkUri = uri
        apkName = uri?.lastPathSegment?.substringAfterLast('/')
        apkSize = uri?.let { runCatching { app.contentResolver.openFileDescriptor(it, "r")?.use { p -> p.statSize } }.getOrNull() } ?: 0L
        if (apkSize <= 0 && uri != null) {
            apkSize = runCatching {
                app.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val i = c.getColumnIndex("_size")
                    if (i >= 0 && c.moveToFirst()) c.getLong(i) else 0L
                } ?: 0L
            }.getOrDefault(0L)
        }
    }

    suspend fun installApk() {
        val s = session ?: return
        val uri = apkUri ?: run { say("先选择一个 APK"); return }
        if (push.stage == PushStage.Sending) return
        if (!beginInstall()) return
        try {
            installApkLocked(s, uri)
        } finally {
            installBusy.set(false)
        }
    }

    private suspend fun installApkLocked(s: Session, uri: Uri) {
        beginTask("安装应用", "正在读取安装包")
        push = PushState(stage = PushStage.Preparing, title = "安装应用", detail = "正在读取安装包")
        try {
            val file = copyToCache(uri, "install.apk") ?: throw AdbException("读不到这个安装包，请换一个文件管理器再选一次")
            val name = apkName.orEmpty().lowercase()
            if (name.endsWith(".apks") || name.endsWith(".xapk") || name.endsWith(".apkm")) {
                throw AdbException("这是分卷安装包（${name.substringAfterLast('.')}），电视只能装单个 APK")
            }
            if (!looksLikeApk(file)) {
                throw AdbException("这个文件不是完整的 APK（${fmtBytes(file.length())}），可能还没下载完")
            }
            if (!validApk(file)) {
                throw AdbException("这个 APK 无法解析，可能还没下载完，或不是电视能安装的应用")
            }
            push = push.copy(stage = PushStage.Sending, detail = "正在发送 ${fmtBytes(file.length())}")
            stageInstall("正在发送 ${fmtBytes(file.length())}")
            val report = withContext(Dispatchers.IO) {
                Installer.install(
                    client = s.client,
                    local = file,
                    tag = "user",
                    onProgress = { sent, total -> progress(sent, total) },
                    onStage = { text -> stageInstall(text) },
                )
            }
            log(report.raw.take(400))
            if (!report.ok) {
                val message = report.note ?: installFailure(report.raw)
                push = push.copy(stage = PushStage.Failed, detail = message, raw = report.raw)
                endTask(false, message)
                say(message)
                return
            }
            push = push.copy(stage = PushStage.Done, detail = "安装完成", progress = 1f, raw = report.raw)
            endTask(true, "安装完成")
            say("安装完成")
        } catch (e: Exception) {
            val message = e.message ?: "安装失败"
            log(message)
            push = push.copy(stage = PushStage.Failed, detail = message)
            endTask(false, message)
            say(message)
        }
    }

    /** A picked file must at least be a ZIP: `pm` rejects anything else with a parse error. */
    private fun looksLikeApk(file: File): Boolean = runCatching {
        if (file.length() < 100_000) return false
        val head = ByteArray(4)
        file.inputStream().use { it.read(head) }
        head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
    }.getOrDefault(false)

    /**
     * A cached download is reused only when the phone can actually parse it as an APK. A truncated
     * file left by an interrupted download or an older build would otherwise be pushed again on
     * every retry and fail on the TV with a parse error.
     */
    private fun validApk(file: File): Boolean = runCatching {
        if (!file.isFile || file.length() < 200_000) return false
        val head = ByteArray(2)
        file.inputStream().use { it.read(head) }
        if (head[0] != 'P'.code.toByte() || head[1] != 'K'.code.toByte()) return false
        if (app.packageManager.getPackageArchiveInfo(file.absolutePath, 0)?.packageName?.isNotBlank() == true) {
            return true
        }
        // A phone's parser can be older than the build tools that produced the APK. A complete
        // zip with a manifest and dex is still a package the TV may accept.
        java.util.zip.ZipFile(file).use { zip ->
            zip.getEntry("AndroidManifest.xml") != null && zip.getEntry("classes.dex") != null
        }
    }.getOrDefault(false)

    private suspend fun copyToCache(uri: Uri, name: String): File? = withContext(Dispatchers.IO) {
        runCatching {
            val out = File(app.cacheDir, name)
            app.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
            out.takeIf { it.length() > 0 }
        }.getOrNull()
    }

    // ---- apps ----

    /** Unpacks the TV-side metadata probe from assets into the cache dir. */
    private fun probeDex(): File? = runCatching {
        val out = File(app.cacheDir, "lxprobe.dex")
        app.assets.open("lxprobe.dex").use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        out.takeIf { it.length() > 0 }
    }.getOrNull()

    suspend fun loadApps() {
        val s = session ?: return
        if (appsLoading) return
        appsLoading = true
        beginTask("读取应用列表", "正在枚举电视上的应用")
        try {
            val base = withContext(Dispatchers.IO) { TvOps.apps(s.client) }
            // Best effort: if the probe cannot run on this firmware, keep the plain package list.
            val meta = withContext(Dispatchers.IO) {
                val dex = probeDex()
                if (dex == null) emptyMap<String, AppMeta>()
                else runCatching { TvOps.appMeta(s.client, dex) }.getOrDefault(emptyMap())
            }
            apps = base.map { a ->
                val m = meta[a.pkg] ?: return@map a
                a.copy(label = m.label, iconPng = m.iconPng)
            }
            val note = if (meta.isEmpty()) {
                "找到 ${apps.size} 个应用"
            } else {
                "找到 ${apps.size} 个应用 · 已读取名称与图标"
            }
            endTask(true, note)
        } catch (e: Exception) {
            val message = e.message ?: "读取应用列表失败"
            endTask(false, message)
            say(message)
        } finally {
            appsLoading = false
        }
    }

    suspend fun setAppEnabled(target: TvApp, enabled: Boolean) {
        val s = session ?: return
        beginTask(if (enabled) "启用应用" else "停用应用", target.pkg)
        try {
            val out = withContext(Dispatchers.IO) {
                if (enabled) TvOps.enable(s.client, target.pkg) else TvOps.disable(s.client, target.pkg)
            }
            val ok = out.contains("new state", ignoreCase = true) || out.contains("enabled", ignoreCase = true)
            if (!ok) {
                val message = "电视拒绝了：${out.trim().take(100)}"
                endTask(false, message)
                say(message)
                return
            }
            apps = apps.map { if (it.pkg == target.pkg) it.copy(enabled = enabled) else it }
            val message = if (enabled) "已启用 ${target.pkg}" else "已停用 ${target.pkg}"
            endTask(true, message)
            say(message)
        } catch (e: Exception) {
            val message = e.message ?: "操作失败"
            endTask(false, message)
            say(message)
        }
    }

    suspend fun restoreApp(target: TvApp) {
        val s = session ?: return
        beginTask("恢复预装", target.pkg)
        try {
            val out = withContext(Dispatchers.IO) { TvOps.restore(s.client, target.pkg) }
            val ok = out.contains("new state", ignoreCase = true) || out.contains("enabled", ignoreCase = true) ||
                out.contains("Success", ignoreCase = true)
            val message = if (ok) "已恢复 ${target.pkg}" else "恢复失败：${out.trim().take(100)}"
            log(message)
            endTask(ok, message)
            say(message)
            if (ok) loadApps()
        } catch (e: Exception) {
            val message = e.message ?: "恢复失败"
            endTask(false, message)
            say(message)
        }
    }

    suspend fun uninstall(target: TvApp) {
        val s = session ?: return
        beginTask("卸载应用", target.pkg)
        try {
            val out = withContext(Dispatchers.IO) { TvOps.uninstall(s.client, target.pkg) }
            if (out.contains("Success", ignoreCase = true)) {
                apps = apps.filterNot { it.pkg == target.pkg }
                endTask(true, "已卸载 ${target.pkg}")
                say("已卸载 ${target.pkg}")
            } else {
                val message = "卸载失败：${out.trim().take(100)}"
                endTask(false, message)
                say(message)
            }
        } catch (e: Exception) {
            val message = e.message ?: "卸载失败"
            endTask(false, message)
            say(message)
        }
    }

    // ---- remote ----

    suspend fun key(code: Int) {
        val s = session ?: return
        runCatching { withContext(Dispatchers.IO) { TvOps.key(s.client, code) } }
    }

    suspend fun sendText(value: String, search: Boolean = false) {
        val s = session ?: return
        if (value.isBlank()) return
        runCatching { withContext(Dispatchers.IO) { TvOps.text(s.client, value, search) } }
            .onSuccess { if (!it.startsWith("已")) say(it) else log(it) }
            .onFailure { say(it.message ?: "电视不支持输入") }
    }

    fun resetPush() {
        push = PushState()
    }
}

const val REMOTE_APK = "/data/local/tmp/lexiangtv-push.apk"

fun fmtBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${kb.toInt()} KB"
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
