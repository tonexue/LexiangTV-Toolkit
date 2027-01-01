package com.lexiang.tv.tv.core

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.lexiang.tv.tv.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale

data class UploadLive(val kind: PushKind, val name: String, val received: Long, val total: Long) {
    val percent: Float get() = if (total <= 0) 0f else (received.toFloat() / total).coerceIn(0f, 1f)
}

data class OnlineInstallState(
    val working: Boolean = false,
    val detail: String = "",
    val progress: Float = 0f,
    val done: Boolean = false,
    val failed: Boolean = false,
)

/** Everything the TV screens draw and every action they can start. Lives for the whole app. */
class TvState(private val app: Application) {

    private val main = Handler(Looper.getMainLooper())
    private val prefs = app.getSharedPreferences("lexiang_tv", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val io = Dispatchers.IO

    var tab by mutableStateOf(0)
    var toast by mutableStateOf<String?>(null)
    var logs by mutableStateOf<List<String>>(emptyList()); private set
    var task by mutableStateOf(TaskProgress()); private set

    // ---- device ----
    var device by mutableStateOf<DeviceInfo?>(null); private set
    var memory by mutableStateOf<Memory?>(null); private set
    var storage by mutableStateOf<Storage?>(null); private set

    // ---- apps ----
    var apps by mutableStateOf<List<TvAppInfo>>(emptyList()); private set
    var appsLoading by mutableStateOf(false); private set
    var appsLoaded by mutableStateOf(false); private set
    var appFilter by mutableStateOf(0)

    // ---- launchers ----
    var launchers by mutableStateOf<List<LauncherInfo>>(emptyList()); private set
    var launchersLoading by mutableStateOf(false); private set

    // ---- cleaning ----
    var junk by mutableStateOf<List<JunkItem>>(emptyList()); private set
    var scanningJunk by mutableStateOf(false); private set
    var scannedOnce by mutableStateOf(false); private set
    var cleaning by mutableStateOf(false); private set
    var boosting by mutableStateOf(false); private set
    var cleanResult by mutableStateOf<CleanSummary?>(null)
    var fileAccess by mutableStateOf(false); private set

    // ---- online desktops ----
    var onlineReleases by mutableStateOf<Map<String, DesktopRelease>>(emptyMap()); private set
    var onlineIcons by mutableStateOf<Map<String, ImageBitmap>>(emptyMap()); private set
    var onlineLoading by mutableStateOf(false); private set
    var onlineError by mutableStateOf<String?>(null); private set
    var onlineStates by mutableStateOf<Map<String, OnlineInstallState>>(emptyMap()); private set

    // ---- GitHub TV app store ----
    var storeReleases by mutableStateOf<Map<String, DesktopRelease>>(emptyMap()); private set
    var storeIcons by mutableStateOf<Map<String, ImageBitmap>>(emptyMap()); private set
    var storeStates by mutableStateOf<Map<String, OnlineInstallState>>(emptyMap()); private set
    var storeCategory by mutableStateOf(StoreCategory.ALL)
    var storeSort by mutableStateOf(0) // 0 = popular (stars), 1 = name
    var storeLoading by mutableStateOf(false); private set
    var storeError by mutableStateOf<String?>(null); private set
    var storeMirror by mutableStateOf<String?>(null); private set

    // ---- live GitHub app market (weekly / stars / search) ----
    var marketRank by mutableStateOf(MarketRank.WEEKLY)
    var marketQuery by mutableStateOf("")
    var marketSearchSeq by mutableStateOf(0); private set
    var marketRepos by mutableStateOf<List<MarketRepo>>(emptyList()); private set
    var marketLoading by mutableStateOf(false); private set
    var marketError by mutableStateOf<String?>(null); private set
    var marketApks by mutableStateOf<Map<String, MarketApk?>>(emptyMap()); private set
    var marketIcons by mutableStateOf<Map<String, ImageBitmap>>(emptyMap()); private set
    var marketStates by mutableStateOf<Map<String, OnlineInstallState>>(emptyMap()); private set
    var marketOnlyInstallable by mutableStateOf(false)
    var marketCategory by mutableStateOf(MarketCategory.ALL)
    var marketInstalledOnly by mutableStateOf(false); private set
    /** repo -> last installed pkg/tag, persisted so cards can show 已安装 / 可更新. */
    var marketInstalled by mutableStateOf(loadMarketInstalled()); private set
    /** repo -> whether the recorded package is still present on the TV (checked via PackageManager). */
    var marketInstalledNow by mutableStateOf<Map<String, Boolean>>(emptyMap()); private set
    var marketInputUrl by mutableStateOf<String?>(null); private set
    var marketInputQr by mutableStateOf<ImageBitmap?>(null); private set
    var marketMirror by mutableStateOf<String?>(null); private set
    private var marketServer: UploadServer? = null
    private var weeklyCache: List<MarketRepo>? = null
    private var starsCache: List<MarketRepo>? = null
    private var lastMarketQuery = ""

    var mirrorChoice by mutableStateOf(prefs.getString("mirror", Mirrors.AUTO) ?: Mirrors.AUTO)
        private set
    private var lastGoodMirror: String? = prefs.getString("mirror.last", null)

    // ---- phone push ----
    private var server: UploadServer? = null
    @Volatile private var statusCache: String = "{}"
    var pushIp by mutableStateOf<String?>(null); private set
    var pushPort by mutableStateOf(0); private set
    var pushUrl by mutableStateOf<String?>(null); private set
    var pushQr by mutableStateOf<ImageBitmap?>(null); private set
    var pushError by mutableStateOf<String?>(null); private set
    var upload by mutableStateOf<UploadLive?>(null); private set
    var records by mutableStateOf<List<PushRecord>>(emptyList()); private set
    var wallpaperPreview by mutableStateOf<ImageBitmap?>(null); private set

    private data class Pending(
        val recordId: Long,
        val file: File,
        val name: String,
        val pkg: String?,
        val label: String,
        val version: String,
        val wasInstalled: Boolean,
        var startedAt: Long,
        var installerOpened: Boolean = false,
        var needsPermission: Boolean = false,
    )
    private var pending: Pending? = null
    /** Market install waiting for "安装未知应用" permission; resumed automatically on return. */
    private var pendingPermissionAction: (() -> Unit)? = null

    // ---- self update ----
    var update by mutableStateOf<AppUpdate?>(null); private set
    var updateChecking by mutableStateOf(false); private set
    var updateDownloading by mutableStateOf(false); private set
    var updateReady by mutableStateOf(false); private set
    var updateError by mutableStateOf<String?>(null); private set
    var updateNote by mutableStateOf<String?>(null); private set
    private var updateChecked = false

    val isServerRunning: Boolean get() = server?.isRunning == true

    // ---- shared feedback ----

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private fun log(line: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        main.post { logs = (logs + "$time  $line").takeLast(120) }
    }

    private fun say(text: String) {
        main.post { toast = text }
    }

    /** Shows a short message at the bottom of the TV screen. */
    fun notify(text: String) = say(text)

    private fun beginTask(title: String, detail: String = "") {
        onMain { task = TaskProgress(title, TaskStage.Running, detail, 0f) }
    }

    private fun taskStep(value: Float, detail: String) {
        onMain { if (task.stage == TaskStage.Running) task = task.copy(progress = value.coerceIn(0f, 1f), detail = detail) }
    }

    private fun endTask(ok: Boolean, detail: String) {
        onMain { task = task.copy(stage = if (ok) TaskStage.Done else TaskStage.Failed, progress = 1f, detail = detail) }
    }

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pkg = intent.data?.schemeSpecificPart ?: return
            val p = pending ?: return
            if (p.pkg != null && pkg != p.pkg) return
            val action = intent.action
            if (action == Intent.ACTION_PACKAGE_ADDED || action == Intent.ACTION_PACKAGE_REPLACED) {
                completeInstall(p, true, "已安装 ${p.label}${if (p.version.isNotBlank()) " ${p.version}" else ""}")
            }
        }
    }

    init {
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            app.registerReceiver(pkgReceiver, filter)
        }
        refreshStats()
        fileAccess = SysOps.hasFileAccess(app)
        loadLastWallpaperPreview()
        refreshMarketInstalled()
    }

    private fun loadLastWallpaperPreview() {
        val path = prefs.getString("wallpaper.last", null) ?: return
        scope.launch {
            val bmp = withContext(io) { File(path).takeIf { it.isFile }?.let { TvWallpapers.decodePreview(it, 640) } }
            if (bmp != null && wallpaperPreview == null) wallpaperPreview = bmp
        }
    }

    // ---- device & stats ----

    fun refreshStats() {
        scope.launch {
            val d = withContext(io) { SysOps.deviceInfo(app) }
            val m = withContext(io) { SysOps.memory() }
            val s = withContext(io) { SysOps.storage() }
            device = d
            memory = m
            storage = s
            refreshStatus()
        }
    }

    /** Called from MainActivity.onResume: refresh numbers and finish whatever installer round-trip was open. */
    fun onResume() {
        refreshStats()
        fileAccess = SysOps.hasFileAccess(app)
        // A market install paused for "安装未知应用" permission: continue as soon as it is granted.
        pendingPermissionAction?.let { resume ->
            if (ApkInstaller.canInstall(app)) {
                pendingPermissionAction = null
                resume()
            }
        }
        // The user may have just confirmed an install in the system installer: re-check 已安装 state.
        refreshMarketInstalled()
        // The LAN address may have changed while we were in settings; keep the QR code honest.
        if (isServerRunning) {
            val ip = NetUtil.localIp()
            if (ip != null && ip != pushIp) {
                pushIp = ip
                pushUrl = "http://$ip:$pushPort"
                scope.launch { pushQr = withContext(io) { Qr.bitmap(pushUrl.orEmpty(), 720) } }
                refreshStatus()
            }
        }
        val p = pending ?: return
        if (p.needsPermission) {
            if (ApkInstaller.canInstall(app)) startInstall(p)
            return
        }
        if (!p.installerOpened) return
        val pkg = p.pkg
        val info = pkg?.let { runCatching { app.packageManager.getPackageInfo(it, 0) }.getOrNull() }
        val done = when {
            pkg == null -> true
            info == null -> false
            !p.wasInstalled -> true
            else -> info.lastUpdateTime >= p.startedAt - 5000L
        }
        if (done) {
            completeInstall(p, true, "已安装 ${p.label}${if (p.version.isNotBlank()) " ${p.version}" else ""}")
        } else {
            completeInstall(p, false, "未完成安装（已取消或系统拒绝）")
        }
    }

    // ---- apps ----

    fun loadApps(force: Boolean = false) {
        if (appsLoading) return
        if (appsLoaded && !force) return
        appsLoading = true
        scope.launch {
            val list = withContext(io) { SysOps.apps(app) }
            apps = list
            appsLoaded = true
            appsLoading = false
        }
    }

    fun openApp(item: TvAppInfo) {
        val err = SysOps.launchApp(app, item)
        if (err.isNotEmpty()) say(err)
    }

    fun uninstallApp(item: TvAppInfo) {
        val err = SysOps.uninstall(app, item)
        if (err.isNotEmpty()) say(err)
        else say("请在系统弹窗里确认卸载「${item.displayName}」")
    }

    fun openAppDetails(item: TvAppInfo) {
        SysOps.openAppDetails(app, item.pkg)
    }

    fun openDetails(pkg: String) {
        SysOps.openAppDetails(app, pkg)
    }

    // ---- launchers ----

    fun loadLaunchers(force: Boolean = false) {
        if (launchersLoading) return
        if (!force && launchers.isNotEmpty()) return
        launchersLoading = true
        scope.launch {
            val list = withContext(io) { SysOps.launchers(app) }
            launchers = list
            launchersLoading = false
        }
    }

    fun setDefaultLauncher(item: LauncherInfo) {
        val msg = SysOps.requestDefaultHome(app, item)
        say(msg)
        log("设为默认桌面：${item.displayName} · $msg")
    }

    fun openLauncher(item: LauncherInfo) {
        val err = SysOps.startLauncher(app, item)
        if (err.isNotEmpty()) say(err) else say("已打开 ${item.displayName}")
    }

    fun openSystemHomeSettings() {
        say(SysOps.openHomeSettings(app))
    }

    // ---- cleaning ----

    fun toggleJunk(kind: JunkKind) {
        junk = junk.map { if (it.kind == kind) it.copy(enabled = !it.enabled) else it }
    }

    fun refreshFileAccess() {
        fileAccess = SysOps.hasFileAccess(app)
    }

    fun scanJunk() {
        if (scanningJunk) return
        scanningJunk = true
        cleanResult = null
        beginTask("扫描垃圾", "正在统计缓存、安装包和残留")
        scope.launch {
            try {
                fileAccess = withContext(io) { SysOps.hasFileAccess(app) }
                val list = withContext(io) { SysOps.scanJunk(app) }
                junk = list
                scannedOnce = true
                scanningJunk = false
                val total = list.filter { it.bytes > 0 }.sumOf { it.bytes }
                val message = if (total > 0) "发现 ${fmtBytes(total)} 可清理" else "电视很干净，没有找到垃圾"
                endTask(true, message)
            } catch (e: Exception) {
                scanningJunk = false
                endTask(false, e.message ?: "扫描失败")
            }
        }
        refreshStats()
    }

    fun cleanSelected() {
        if (cleaning) return
        val selected = junk.filter { it.enabled && it.bytes > 0 && it.paths.isNotEmpty() }
        if (selected.isEmpty()) {
            say("先选中要清理的项目")
            return
        }
        cleaning = true
        beginTask("清理垃圾", "正在清理 ${selected.joinToString("、") { it.kind.title }}")
        scope.launch {
            try {
                taskStep(0.4f, "正在删除选中的文件")
                val result = withContext(io) { SysOps.clean(app, selected) }
                taskStep(0.85f, "正在复查剩余空间")
                junk = emptyList()
                scannedOnce = false
                cleanResult = result
                refreshStats()
                cleaning = false
                val message = "清理完成，释放 ${fmtBytes(result.freedStorage)}"
                endTask(true, message)
                say(message)
                log("清理完成：${result.removed} 项，释放 ${fmtBytes(result.freedStorage)}")
            } catch (e: Exception) {
                cleaning = false
                endTask(false, e.message ?: "清理失败")
                say(e.message ?: "清理失败")
            }
        }
    }

    fun boost() {
        if (boosting) return
        boosting = true
        beginTask("一键加速", "正在结束后台进程并清理缓存")
        scope.launch {
            try {
                taskStep(0.35f, "正在清理缓存并结束后台进程")
                val result = withContext(io) { SysOps.boost(app) }
                taskStep(0.85f, "正在复查可用内存")
                refreshStats()
                cleanResult = result
                boosting = false
                val message = "加速完成，可用内存 +${fmtBytes(result.freedMemory)}"
                endTask(true, message)
                say(message)
                log("一键加速：${result.removed} 个应用，内存 +${fmtBytes(result.freedMemory)}")
            } catch (e: Exception) {
                boosting = false
                endTask(false, e.message ?: "加速失败")
                say(e.message ?: "加速失败")
            }
        }
    }

    // ---- phone push server ----

    fun startPushServer() {
        if (server?.isRunning == true) return
        val ip = NetUtil.localIp()
        if (ip == null) {
            pushIp = null
            pushUrl = null
            pushQr = null
            pushError = "电视还没有连上网络，请先连接 Wi-Fi 或有线网络后重试"
            refreshStatus()
            return
        }
        pushIp = ip
        val srv = UploadServer(
            incomingDir = File(app.filesDir, "incoming").apply { mkdirs() },
            pageHtml = { WebPage.uploadPage() },
            statusJson = { statusCache },
            onUploadBegin = { kind, name, total ->
                onMain {
                    upload = UploadLive(if (kind == "apk") PushKind.APK else PushKind.WALLPAPER, name, 0, total)
                    refreshStatus()
                }
            },
            onUploadProgress = { received, total ->
                onMain {
                    upload = upload?.copy(received = received, total = total)
                    refreshStatus()
                }
            },
            onUploadReceived = { kind, name, file -> handleReceived(kind, name, file) },
            onUploadError = { kind, name, message ->
                onMain {
                    upload = null
                    val k = if (kind == "apk") PushKind.APK else PushKind.WALLPAPER
                    records = (listOf(PushRecord(System.currentTimeMillis(), k, name, 0, RecordState.FAILED, message)) + records).take(8)
                    refreshStatus()
                    say(message)
                }
            },
        )
        try {
            val port = srv.start()
            server = srv
            pushPort = port
            pushError = null
            pushUrl = "http://$ip:$port"
            val url = pushUrl.orEmpty()
            refreshStatus()
            scope.launch { pushQr = withContext(io) { Qr.bitmap(url, 720) } }
            log("推送服务已启动：$url")
        } catch (e: Exception) {
            runCatching { srv.stop() }
            pushError = "启动推送服务失败：${e.message.orEmpty()}"
            refreshStatus()
        }
    }

    fun stopPushServer() {
        runCatching { server?.stop() }
        server = null
        upload = null
        pushUrl = null
        pushQr = null
        pushPort = 0
        pushError = null
        refreshStatus()
    }

    fun retryPushServer() {
        stopPushServer()
        startPushServer()
    }

    /** Called on the server thread when a file has landed; returns the message shown to the phone. */
    private fun handleReceived(kind: String, name: String, file: File): String {
        val id = System.currentTimeMillis()
        if (kind == "apk") {
            val meta = ApkInstaller.meta(app, file)
            onMain {
                upload = null
                records = (listOf(PushRecord(id, PushKind.APK, name, file.length(), RecordState.RECEIVING, "正在准备安装 ${meta.label}")) + records).take(8)
                refreshStatus()
                beginInstall(id, file, name, meta)
            }
            return "安装包已收到（${fmtBytes(file.length())}），电视正在准备安装…"
        }
        onMain {
            upload = null
            records = (listOf(PushRecord(id, PushKind.WALLPAPER, name, file.length(), RecordState.RECEIVING, "正在设置壁纸…")) + records).take(8)
            refreshStatus()
            applyWallpaper(id, file)
        }
        return "图片已收到（${fmtBytes(file.length())}），电视正在设置壁纸…"
    }

    private fun setRecord(id: Long, state: RecordState, detail: String) {
        onMain {
            records = records.map { if (it.id == id) it.copy(state = state, detail = detail) else it }
            refreshStatus()
        }
    }

    private fun beginInstall(id: Long, file: File, name: String, meta: ApkInstaller.ApkMeta) {
        val p = Pending(
            recordId = id,
            file = file,
            name = name,
            pkg = meta.pkg,
            label = meta.label,
            version = meta.version,
            wasInstalled = meta.pkg?.let { ApkInstaller.isInstalled(app, it) } ?: false,
            startedAt = System.currentTimeMillis(),
        )
        pending = p
        if (!ApkInstaller.canInstall(app)) {
            p.needsPermission = true
            setRecord(id, RecordState.WAITING, "等待授权：请在电视上允许本应用安装应用")
            say(ApkInstaller.openInstallPermission(app))
            return
        }
        startInstall(p)
    }

    private fun startInstall(p: Pending) {
        p.installerOpened = true
        p.needsPermission = false
        p.startedAt = System.currentTimeMillis()
        setRecord(p.recordId, RecordState.WAITING, "等待电视确认安装「${p.label}」")
        val err = ApkInstaller.install(app, p.file)
        if (err.isNotEmpty()) {
            pending = null
            setRecord(p.recordId, RecordState.FAILED, err)
            say(err)
        } else {
            say("请用遥控器确认安装「${p.label}」")
            log("打开安装器：${p.label} ${p.version}")
        }
    }

    private fun completeInstall(p: Pending, ok: Boolean, detail: String) {
        onMain {
            if (pending === p || pending == p) pending = null
            records = records.map { if (it.id == p.recordId) it.copy(state = if (ok) RecordState.DONE else RecordState.FAILED, detail = detail) else it }
            refreshStatus()
        }
        if (ok) {
            say("安装完成：${p.label}")
            log("安装完成：${p.label} ${p.version}")
            scope.launch {
                val list = withContext(io) { SysOps.apps(app) }
                apps = list
                appsLoaded = true
                launchers = withContext(io) { SysOps.launchers(app) }
            }
        } else {
            say(detail)
        }
    }

    private fun applyWallpaper(id: Long, file: File) {
        scope.launch {
            val res = withContext(io) { TvWallpapers.apply(app, file) }
            wallpaperPreview = res.preview
            if (res.savedPath != null) {
                prefs.edit().putString("wallpaper.last", res.savedPath).apply()
            }
            records = records.map {
                if (it.id == id) it.copy(state = if (res.ok) RecordState.DONE else RecordState.FAILED, detail = res.message) else it
            }
            refreshStatus()
            say(res.message)
            log("壁纸：${res.message}")
        }
    }

    /** Keeps the JSON the phone page polls in sync. Called on the main thread. */
    private fun refreshStatus() {
        val apk = records.firstOrNull { it.kind == PushKind.APK }
        val wall = records.firstOrNull { it.kind == PushKind.WALLPAPER }
        val recent = records.firstOrNull()?.let { "${it.name} · ${it.state.label}" } ?: "暂无"
        val live = upload
        val json = buildString {
            append("{")
            append("\"tv\":").append(UploadServer.json(device?.displayName ?: "Android TV")).append(",")
            append("\"url\":").append(UploadServer.json(pushUrl ?: "")).append(",")
            append("\"upload\":{")
            append("\"active\":").append(live != null).append(",")
            append("\"kind\":").append(UploadServer.json(live?.kind?.name?.lowercase() ?: "")).append(",")
            append("\"name\":").append(UploadServer.json(live?.name ?: "")).append(",")
            append("\"received\":").append(live?.received ?: 0).append(",")
            append("\"total\":").append(live?.total ?: 0)
            append("},")
            append("\"apk\":{\"state\":").append(UploadServer.json(apk?.state?.name?.lowercase() ?: "idle"))
            append(",\"message\":").append(UploadServer.json(apk?.let { "${it.name} · ${it.state.label}" + if (it.detail.isNotBlank()) " · ${it.detail}" else "" } ?: "暂无")).append("},")
            append("\"wallpaper\":{\"state\":").append(UploadServer.json(wall?.state?.name?.lowercase() ?: "idle"))
            append(",\"message\":").append(UploadServer.json(wall?.let { "${it.name} · ${it.state.label}" + if (it.detail.isNotBlank()) " · ${it.detail}" else "" } ?: "暂无")).append("},")
            append("\"recent\":").append(UploadServer.json(recent))
            append("}")
        }
        statusCache = json
    }

    // ---- online desktops ----

    private fun rememberMirror() {
        val id = Github.lastGood ?: return
        lastGoodMirror = id
        prefs.edit().putString("mirror.last", id).apply()
    }

    private suspend fun fetchImage(url: String): ByteArray? = withContext(io) {
        Mirrors.order(mirrorChoice, lastGoodMirror).map { mirror ->
            async { runCatching { Github.bytes(mirror.wrap(url), 12_000) }.getOrNull() }
        }.awaitAll().firstOrNull { it != null && it.isNotEmpty() }
    }

    private fun decodeIcon(bytes: ByteArray): ImageBitmap? = runCatching {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val size = 128
        val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, size, size, true)
        scaled.asImageBitmap()
    }.getOrNull()

    fun fetchOnline(force: Boolean = false) {
        if (onlineLoading) return
        if (onlineReleases.isNotEmpty() && !force) return
        if (force) Github.resetDead()
        onlineLoading = true
        onlineError = null
        beginTask("在线桌面", "正在读取各桌面项目的最新版本")
        scope.launch {
            try {
                val failures = Collections.synchronizedList(mutableListOf<String>())
                val loaded = withContext(io) {
                    OnlineCatalog.all.map { item ->
                        async {
                            runCatching { Github.latestAny(item.repo, item.label, mirrorChoice, lastGoodMirror) }
                                .onFailure { failures += "${item.label}：${it.message}" }
                                .getOrNull()
                        }
                    }.awaitAll().filterNotNull()
                }
                rememberMirror()
                onlineReleases = loaded.associateBy { it.repo }
                if (loaded.isEmpty()) {
                    val reason = failures.firstOrNull()?.substringAfter("：")?.take(60) ?: "网络不可用"
                    throw TvException("读不到桌面版本（$reason），稍后再试")
                }
                val pairs = withContext(io) {
                    OnlineCatalog.all.map { item ->
                        async {
                            val bytes = fetchImage(item.iconUrl) ?: return@async null
                            val icon = decodeIcon(bytes) ?: return@async null
                            item.id to icon
                        }
                    }.awaitAll().filterNotNull()
                }
                if (pairs.isNotEmpty()) onlineIcons = onlineIcons + pairs.toMap()
                onlineLoading = false
                val message = if (loaded.size == OnlineCatalog.all.size) {
                    "已获取 ${loaded.size} 个桌面版本"
                } else {
                    "已获取 ${loaded.size}/${OnlineCatalog.all.size} 个桌面版本，部分读取失败"
                }
                endTask(true, message)
            } catch (e: Exception) {
                onlineLoading = false
                onlineError = e.message ?: "读取失败"
                endTask(false, onlineError.orEmpty())
            }
        }
    }

    private fun updateOnline(id: String, block: (OnlineInstallState) -> OnlineInstallState) {
        onlineStates = onlineStates + (id to block(onlineStates[id] ?: OnlineInstallState()))
    }

    fun installOnline(item: OnlineItem) {
        if (onlineStates[item.id]?.working == true) return
        updateOnline(item.id) { OnlineInstallState(working = true, detail = "正在查找最新版本…") }
        scope.launch {
            try {
                val release = onlineReleases[item.repo] ?: withContext(io) {
                    Github.latestAny(item.repo, item.label, mirrorChoice, lastGoodMirror)
                }.also {
                    onlineReleases = onlineReleases + (item.repo to it)
                    rememberMirror()
                }
                var asset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                if (asset == null) {
                    val found = withContext(io) { Github.findApkInHistory(item.repo, mirrorChoice, lastGoodMirror) }
                    if (found == null) {
                        updateOnline(item.id) { it.copy(working = false, failed = true, detail = "最近 ${Github.HISTORY_LIMIT} 个版本都没有 APK") }
                        return@launch
                    }
                    asset = found.second
                }
                val dest = File(app.cacheDir, "online-${item.id}.apk")
                if (!dest.isFile || dest.length() < 200_000) {
                    if (dest.exists()) dest.delete()
                    updateOnline(item.id) { OnlineInstallState(working = true, detail = "正在下载 ${asset.name}", progress = 0f) }
                    log("下载 ${item.label} ${asset.name}")
                    withContext(io) {
                        Github.download(asset, dest, mirrorChoice, lastGoodMirror) { sent, total ->
                            val p = if (total > 0) (sent.toFloat() / total).coerceIn(0f, 1f) else 0f
                            main.post { updateOnline(item.id) { it.copy(working = true, detail = "正在下载 ${fmtBytes(sent)} / ${fmtBytes(total)}", progress = p) } }
                        }
                    }
                    rememberMirror()
                }
                if (!dest.isFile || dest.length() < 200_000) {
                    updateOnline(item.id) { it.copy(working = false, failed = true, detail = "下载不完整，请重试") }
                    return@launch
                }
                openMarketInstaller(item.label, dest, { s -> updateOnline(item.id) { s } })
            } catch (e: Exception) {
                updateOnline(item.id) { it.copy(working = false, failed = true, detail = e.message ?: "安装失败") }
            }
        }
    }

    // ---- GitHub TV app store ----

    /** The catalog filtered by category and ordered by popularity or name. */
    fun visibleStoreApps(): List<StoreApp> {
        val base = if (storeCategory == StoreCategory.ALL) {
            StoreCatalog.all
        } else {
            StoreCatalog.all.filter { it.category == storeCategory }
        }
        return if (storeSort == 1) base.sortedBy { it.label.lowercase() }
        else base.sortedByDescending { it.stars }
    }

    fun currentMirrorLabel(): String {
        val id = lastGoodMirror ?: Github.lastGood
        return Mirrors.byId(id)?.label ?: "自动多通道"
    }

    fun fetchStore(force: Boolean = false) {
        if (storeLoading) return
        if (storeReleases.isNotEmpty() && !force) return
        if (force) Github.resetDead()
        storeLoading = true
        storeError = null
        beginTask("应用商店", "正在获取 GitHub 应用版本（多通道）")
        scope.launch {
            val failures = Collections.synchronizedList(mutableListOf<String>())
            val all = StoreCatalog.all
            val done = java.util.concurrent.CountDownLatch(all.size)
            // Every app is probed concurrently; each posts its own version and icon as soon as it
            // lands so the grid fills in gradually instead of waiting for the slowest repository.
            for (item in all) {
                launch(io) {
                    try {
                        val release = runCatching {
                            Github.latestAny(item.repo, item.label, mirrorChoice, lastGoodMirror)
                        }.onFailure { failures += "${item.label}：${it.message}" }.getOrNull()
                        val icon = runCatching {
                            val bytes = fetchImage(item.iconUrl)
                            bytes?.let { decodeIcon(it) }
                        }.getOrNull()
                        main.post {
                            if (release != null) {
                                storeReleases = storeReleases + (item.repo to release)
                                rememberMirror()
                                storeMirror = currentMirrorLabel()
                            }
                            if (icon != null) storeIcons = storeIcons + (item.id to icon)
                        }
                    } finally {
                        done.countDown()
                    }
                }
            }
            withContext(io) { done.await() }
            storeLoading = false
            storeMirror = currentMirrorLabel()
            val ok = storeReleases.size
            if (ok == 0) {
                val reason = failures.firstOrNull()?.substringAfter("：")?.take(60) ?: "网络不可用"
                storeError = "读不到应用版本（$reason），稍后再试"
                endTask(false, storeError.orEmpty())
            } else {
                val msg = if (ok == all.size) "已加载 $ok 款应用（线路：${storeMirror}）"
                          else "已加载 $ok/${all.size} 款应用，部分读取失败（线路：${storeMirror}）"
                endTask(true, msg)
            }
        }
    }

    private fun updateStore(id: String, block: (OnlineInstallState) -> OnlineInstallState) {
        storeStates = storeStates + (id to block(storeStates[id] ?: OnlineInstallState()))
    }

    fun installStore(item: StoreApp) {
        if (storeStates[item.id]?.working == true) return
        updateStore(item.id) { OnlineInstallState(working = true, detail = "正在查找最新版本…") }
        scope.launch {
            try {
                val release = storeReleases[item.repo] ?: withContext(io) {
                    Github.latestAny(item.repo, item.label, mirrorChoice, lastGoodMirror)
                }.also {
                    storeReleases = storeReleases + (item.repo to it)
                    rememberMirror()
                    storeMirror = currentMirrorLabel()
                }
                var asset = Github.pickApk(release.assets, Build.SUPPORTED_ABIS)
                if (asset == null) {
                    val found = withContext(io) { Github.findApkInHistory(item.repo, mirrorChoice, lastGoodMirror) }
                    if (found == null) {
                        updateStore(item.id) { it.copy(working = false, failed = true, detail = "最近 ${Github.HISTORY_LIMIT} 个版本都没有 APK") }
                        return@launch
                    }
                    asset = found.second
                }
                val dest = File(app.cacheDir, "store-${item.id}.apk")
                if (!dest.isFile || dest.length() < 200_000) {
                    if (dest.exists()) dest.delete()
                    updateStore(item.id) { OnlineInstallState(working = true, detail = "正在下载 ${asset.name}", progress = 0f) }
                    log("下载 ${item.label} ${asset.name}")
                    val winner = withContext(io) {
                        Github.download(asset, dest, mirrorChoice, lastGoodMirror) { sent, total ->
                            val p = if (total > 0) (sent.toFloat() / total).coerceIn(0f, 1f) else 0f
                            main.post {
                                updateStore(item.id) {
                                    it.copy(working = true, detail = "正在下载 ${fmtBytes(sent)} / ${fmtBytes(total)}", progress = p)
                                }
                            }
                        }
                    }
                    rememberMirror()
                    storeMirror = winner.label
                }
                if (!dest.isFile || dest.length() < 200_000) {
                    updateStore(item.id) { it.copy(working = false, failed = true, detail = "下载不完整，请重试") }
                    return@launch
                }
                openMarketInstaller(item.label, dest, { s -> updateStore(item.id) { s } }, storeMirror)
            } catch (e: Exception) {
                updateStore(item.id) { it.copy(working = false, failed = true, detail = e.message ?: "安装失败") }
            }
        }
    }

    // ---- live GitHub app market (weekly / stars / search) ----

    fun selectMarketRank(rank: MarketRank) {
        marketInstalledOnly = false
        if (marketRank == rank) return
        marketRank = rank
        loadMarket()
    }

    fun selectMarketCategory(category: MarketCategory) {
        marketCategory = category
    }

    /** Switches to the 已安装 shelf and re-checks which recorded packages are still on the TV. */
    fun selectMarketInstalled() {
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

    /** Re-checks the recorded packages against the TV's PackageManager. */
    fun refreshMarketInstalled() {
        val records = marketInstalled
        if (records.isEmpty()) {
            marketInstalledNow = emptyMap()
            return
        }
        scope.launch(io) {
            val pm = app.packageManager
            val now = records.mapValues { (_, v) -> runCatching { pm.getPackageInfo(v.pkg, 0) }.isSuccess }
            main.post { marketInstalledNow = now }
        }
    }

    /** Remembers what was just installed so the card flips to 已安装 (or 可更新) immediately. */
    private fun recordMarketInstalled(repo: String, tag: String, file: File) {
        val pkg = ApkInstaller.meta(app, file).pkg ?: return
        val record = MarketInstalled(repo, pkg, tag)
        val key = "market.installed." + repo.replace(Regex("[^A-Za-z0-9._-]"), "_")
        prefs.edit().putString(key, MarketInstalled.encode(record)).apply()
        main.post { marketInstalled = marketInstalled + (repo to record) }
        refreshMarketInstalled()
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

    /** Called by the phone QR search page; switches to the search tab and loads results. */
    fun submitMarketQuery(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        onMain {
            marketRank = MarketRank.SEARCH
            marketQuery = q
            marketSearchSeq += 1
            loadMarket(force = true)
        }
    }

    fun loadMarket(force: Boolean = false) {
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
            probeMarketApks(weeklyCache!!)
            loadMarketIcons(weeklyCache!!)
            return
        }
        if (!force && rank == MarketRank.STARS && starsCache != null) {
            marketRepos = starsCache!!
            marketError = null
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
        scope.launch {
            try {
                val list = withContext(io) {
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
                val msg = if (rank == MarketRank.SEARCH) "找到 ${list.size} 个相关项目" else "已加载 ${list.size} 个热门项目（线路：${currentMirrorLabel()}）"
                endTask(true, msg)
                probeMarketApks(list)
                loadMarketIcons(list)
            } catch (e: Exception) {
                marketLoading = false
                marketError = e.message ?: "读取失败，请重试"
                endTask(false, marketError.orEmpty())
            }
        }
    }

    /** Loads owner avatars once, racing mirrors via the shared [fetchImage] helper. */
    private fun loadMarketIcons(list: List<MarketRepo>) {
        if (list.isEmpty()) return
        scope.launch(io) {
            val gate = java.util.concurrent.Semaphore(6)
            list.map { item ->
                async {
                    if (item.repo in marketIcons) return@async
                    gate.acquire()
                    try {
                        val bytes = fetchImage(item.iconUrl)
                        val icon = bytes?.let { decodeIcon(it) }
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
        val abis = Build.SUPPORTED_ABIS
        val picked = mirrorChoice
        val lastGood = lastGoodMirror
        scope.launch(io) {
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

    private fun updateMarketState(repo: String, block: (OnlineInstallState) -> OnlineInstallState) {
        marketStates = marketStates + (repo to block(marketStates[repo] ?: OnlineInstallState()))
    }

    /**
     * Shared final step of all three market install flows: check the "安装未知应用" permission,
     * remember the install so it auto-resumes when the user comes back from settings, and hand the
     * downloaded APK to the TV's own installer with clear feedback. The installer itself is opened
     * on the main thread by [ApkInstaller.install], so callers can safely run this from IO.
     */
    private suspend fun openMarketInstaller(
        label: String,
        dest: File,
        setState: (OnlineInstallState) -> Unit,
        mirror: String? = null,
    ): Boolean {
        if (!ApkInstaller.canInstall(app)) {
            setState(OnlineInstallState(working = false, failed = true, detail = "请先允许本应用安装应用，返回后会自动继续安装"))
            pendingPermissionAction = { scope.launch { openMarketInstaller(label, dest, setState, mirror) } }
            say(ApkInstaller.openInstallPermission(app))
            log("等待安装权限：$label")
            return false
        }
        setState(OnlineInstallState(working = true, detail = "正在打开系统安装器…", progress = 1f))
        val err = withContext(io) { ApkInstaller.install(app, dest) }
        if (err.isNotEmpty()) {
            if (err.contains("不是完整的 APK")) runCatching { dest.delete() }
            setState(OnlineInstallState(working = false, failed = true, detail = err))
            say(err)
            log("打开安装器失败：$label $err")
            return false
        }
        setState(OnlineInstallState(working = false, done = true, progress = 1f, detail = "已打开安装器，请在电视上用遥控器确认安装"))
        say("请在电视上确认安装「$label」")
        log("打开安装器：$label${if (mirror != null) "（线路：$mirror）" else ""}")
        return true
    }

    fun installMarket(item: MarketRepo) {
        if (marketStates[item.repo]?.working == true) return
        updateMarketState(item.repo) { OnlineInstallState(working = true, detail = "正在检查可安装版本…") }
        scope.launch {
            try {
                val apk = marketApks[item.repo] ?: withContext(io) {
                    Market.bestApk(item.repo, item.label, mirrorChoice, lastGoodMirror, Build.SUPPORTED_ABIS)
                }.also { marketApks = marketApks + (item.repo to it) }
                if (apk == null) {
                    updateMarketState(item.repo) { it.copy(working = false, failed = true, detail = "最近 ${Github.HISTORY_LIMIT} 个版本都没有 APK（仅源码项目）") }
                    return@launch
                }
                val safe = item.repo.replace(Regex("[^A-Za-z0-9._-]"), "_")
                // Key the cached file by release tag so an update never reuses the old version's APK.
                val tagSafe = apk.tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val dest = File(app.cacheDir, "market-$safe-$tagSafe.apk")
                if (!dest.isFile || dest.length() < 200_000) {
                    if (dest.exists()) dest.delete()
                    updateMarketState(item.repo) { OnlineInstallState(working = true, detail = "正在下载 ${apk.asset.name}", progress = 0f) }
                    log("下载 ${item.label} ${apk.asset.name}")
                    val winner = withContext(io) {
                        Github.download(apk.asset, dest, mirrorChoice, lastGoodMirror) { sent, total ->
                            val p = if (total > 0) (sent.toFloat() / total).coerceIn(0f, 1f) else 0f
                            main.post {
                                updateMarketState(item.repo) {
                                    it.copy(working = true, detail = "正在下载 ${fmtBytes(sent)} / ${fmtBytes(total)}", progress = p)
                                }
                            }
                        }
                    }
                    rememberMirror()
                    marketMirror = winner.label
                }
                if (!dest.isFile || dest.length() < 200_000) {
                    runCatching { dest.delete() }
                    updateMarketState(item.repo) { it.copy(working = false, failed = true, detail = "下载不完整，请重试") }
                    return@launch
                }
                val opened = openMarketInstaller(item.label, dest, { s -> updateMarketState(item.repo) { s } }, marketMirror)
                if (opened) recordMarketInstalled(item.repo, apk.tag, dest)
            } catch (e: Exception) {
                updateMarketState(item.repo) { it.copy(working = false, failed = true, detail = e.message ?: "安装失败") }
            }
        }
    }

    /** Starts a small HTTP server so a phone can type Chinese keywords into the TV market. */
    fun startMarketInput() {
        if (marketServer?.isRunning == true) return
        val ip = NetUtil.localIp()
        if (ip == null) {
            say("电视还没连上网络，请先连 Wi-Fi 或有线网络")
            return
        }
        val srv = UploadServer(
            incomingDir = File(app.filesDir, "incoming").apply { mkdirs() },
            pageHtml = { WebPage.uploadPage() },
            statusJson = { "{}" },
            onUploadBegin = { _, _, _ -> },
            onUploadProgress = { _, _ -> },
            onUploadReceived = { _, _, _ -> "" },
            onUploadError = { _, _, _ -> },
            searchPageHtml = { WebPage.searchPage() },
            onSearch = { q -> submitMarketQuery(q) },
        )
        try {
            val port = srv.start(preferred = listOf(8091, 8092, 8093))
            marketServer = srv
            marketInputUrl = "http://$ip:$port/search"
            scope.launch { marketInputQr = withContext(io) { Qr.bitmap(marketInputUrl.orEmpty(), 720) } }
            log("搜索输入服务已启动：$marketInputUrl")
        } catch (e: Exception) {
            runCatching { srv.stop() }
            say("启动搜索输入服务失败：${e.message.orEmpty()}")
        }
    }

    fun stopMarketInput() {
        runCatching { marketServer?.stop() }
        marketServer = null
        marketInputUrl = null
        marketInputQr = null
    }

    // ---- self update (TV asset only) ----

    private fun updateFile(tag: String) = File(app.cacheDir, "tv-update-${tag.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")

    fun checkUpdate(force: Boolean = false) {
        if (updateChecking) return
        if (!force && updateChecked) return
        updateChecking = true
        updateError = null
        updateNote = null
        beginTask("检查更新", "正在读取 GitHub 最新版本")
        scope.launch {
            try {
                val release = withContext(io) { Github.latestAny("tonexue/LexiangTV-Toolkit", "乐享电视管家", mirrorChoice, lastGoodMirror) }
                rememberMirror()
                // Only offers an update when the release actually ships a TV-edition APK.
                val asset = release.assets.firstOrNull { isTvEditionApk(it.name) }
                val current = BuildConfig.VERSION_NAME
                updateChecked = true
                updateChecking = false
                if (asset == null || !newer(release.tag, current)) {
                    update = null
                    updateReady = false
                    val msg = if (asset == null) "当前已是最新版本 $current（发布页暂无 TV 端安装包）" else "当前已是最新版本 $current"
                    updateNote = msg
                    endTask(true, msg)
                    say(msg)
                } else {
                    update = AppUpdate(release.tag, release.tag.trimStart('v', 'V').ifBlank { release.tag }, "发现 TV 端新版本，下载后可直接安装升级。", asset, release.page)
                    updateReady = updateFile(release.tag).let { it.isFile && it.length() > 200_000 }
                    val msg = "发现新版本 ${update?.version}，可以下载安装"
                    updateNote = msg
                    endTask(true, msg)
                    say(msg)
                }
            } catch (e: Exception) {
                updateChecking = false
                updateError = e.message ?: "检查更新失败"
                endTask(false, updateError.orEmpty())
                say(updateError.orEmpty())
            }
        }
    }

    /**
     * Picks the TV-edition APK among release assets. The phone tool ships as "LexiangTV-Tool…" /
     * "乐享电视工具…", which also contains "TV", so a plain "TV" match would hand the phone app to
     * a TV. Only names that identify the TV edition (管家 / TV端 / TV版 / TV-x / -TV-) qualify.
     */
    private fun isTvEditionApk(name: String): Boolean {
        if (!name.endsWith(".apk", ignoreCase = true)) return false
        if (name.contains("Tool", ignoreCase = true) || name.contains("工具")) return false
        val lower = name.lowercase()
        return name.contains("电视管家") || name.contains("TV端") || name.contains("TV版") ||
            lower.contains("lexiangtv-tv") || lower.contains("-tv-") || lower.contains("_tv_") ||
            Regex("tv[-_. ]?\\d").containsMatchIn(lower) || lower.endsWith("-tv.apk")
    }

    private fun newer(tag: String, current: String): Boolean {
        fun parts(v: String) = Regex("\\d+").findAll(v).map { it.value.toIntOrNull() ?: 0 }.toList()
        val a = parts(tag)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun downloadUpdate() {
        val u = update ?: run { say("还没有可下载的新版本"); return }
        if (updateDownloading) return
        updateDownloading = true
        updateError = null
        beginTask("下载更新", "正在下载 ${u.version}")
        val dest = updateFile(u.tag)
        scope.launch {
            try {
                if (!dest.isFile || dest.length() < 200_000) {
                    if (dest.exists()) dest.delete()
                    withContext(io) {
                        Github.download(u.asset, dest, mirrorChoice, lastGoodMirror) { sent, total ->
                            val p = if (total > 0) (sent.toFloat() / total).coerceIn(0f, 1f) else 0f
                            taskStep(p, "正在下载 ${fmtBytes(sent)} / ${fmtBytes(total)}")
                        }
                    }
                    rememberMirror()
                }
                if (!dest.isFile || dest.length() < 200_000) throw TvException("更新包下载不完整，请重新下载")
                // Trust the manifest, not the file name: refuse anything that is not this TV app.
                val meta = withContext(io) { ApkInstaller.meta(app, dest) }
                if (meta.pkg != app.packageName) {
                    dest.delete()
                    throw TvException("该发布包不是电视端安装包（${meta.pkg ?: "未知包名"}），已取消更新")
                }
                updateReady = true
                updateDownloading = false
                endTask(true, "更新包已下载，点「安装更新」完成升级")
                say("更新包已下载")
            } catch (e: Exception) {
                updateDownloading = false
                updateError = e.message ?: "下载更新失败"
                endTask(false, updateError.orEmpty())
                say(updateError.orEmpty())
            }
        }
    }

    fun installUpdate() {
        val u = update ?: run { say("还没有可安装的新版本"); return }
        val file = updateFile(u.tag)
        if (!file.isFile || file.length() < 200_000) {
            updateReady = false
            say("更新包不完整，请重新下载")
            return
        }
        if (!ApkInstaller.canInstall(app)) {
            say(ApkInstaller.openInstallPermission(app))
            return
        }
        val err = ApkInstaller.install(app, file)
        say(if (err.isEmpty()) "请用遥控器确认安装新版本" else err)
    }

    // ---- misc ----

    fun report(): String {
        val d = device
        val m = memory
        val s = storage
        return buildString {
            append("乐享电视管家 TV端 · 设备诊断报告\n")
            append("时间：${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())}\n")
            append("版本：${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n")
            append("机型：${d?.displayName ?: "未知"}\n")
            append("品牌：${d?.brand?.ifBlank { "未知" } ?: "未知"}\n")
            append("系统：Android ${d?.android ?: "未知"} (SDK ${d?.sdk ?: 0}) · ${d?.abi ?: "未知"}\n")
            append("屏幕：${d?.resolution ?: "未知"} · ${d?.density ?: "未知"}\n")
            append("网络：${d?.ip ?: "未联网"}\n")
            append("当前桌面：${d?.homeLabel?.ifBlank { d.homePkg } ?: "未知"}\n")
            append("可用内存：${m?.let { fmtBytes(it.availKb * 1024) } ?: "未知"} / ${m?.let { fmtBytes(it.totalKb * 1024) } ?: "未知"}\n")
            append("剩余空间：${s?.let { fmtBytes(it.freeKb * 1024) } ?: "未知"} / ${s?.let { fmtBytes(it.totalKb * 1024) } ?: "未知"}\n")
            if (launchers.isNotEmpty()) {
                append("桌面候选（${launchers.size}）：\n")
                launchers.forEach { append("  · ${it.displayName} ${it.component}${if (it.isDefault) "（默认）" else ""}\n") }
            }
            if (apps.isNotEmpty()) append("已安装应用：${apps.size} 个（第三方 ${apps.count { !it.system }} 个）\n")
            val lastLogs = logs.takeLast(8)
            if (lastLogs.isNotEmpty()) {
                append("最近日志：\n")
                lastLogs.forEach { append("  · $it\n") }
            }
        }
    }
}
