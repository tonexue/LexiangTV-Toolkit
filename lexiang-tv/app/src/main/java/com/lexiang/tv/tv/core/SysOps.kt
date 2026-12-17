package com.lexiang.tv.tv.core

import android.app.ActivityManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import java.io.File
import kotlin.math.max

/**
 * Everything the TV app asks of its own device, in one place. Runs directly on the TV: no ADB
 * hop, no shell, only public Android APIs (plus /proc/meminfo, which is world-readable).
 */
object SysOps {

    // ---- device ----

    fun deviceInfo(context: Context): DeviceInfo {
        val pm = context.packageManager
        val homeComponent = resolveDefaultHome(pm)
        val homePkg = homeComponent?.substringBefore('/').orEmpty()
        val homeLabel = homePkg.takeIf { it.isNotBlank() }?.let { pkg ->
            runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
        }.orEmpty()
        val dm = context.resources.displayMetrics
        val w = max(dm.widthPixels, dm.heightPixels)
        val h = minOf(dm.widthPixels, dm.heightPixels)
        val abi = Build.SUPPORTED_ABIS?.firstOrNull() ?: Build.CPU_ABI.orEmpty()
        return DeviceInfo(
            model = Build.MODEL.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            android = Build.VERSION.RELEASE.orEmpty(),
            sdk = Build.VERSION.SDK_INT,
            abi = abi,
            resolution = "${w} × ${h}",
            density = "${dm.densityDpi} dpi",
            homePkg = homePkg,
            homeLabel = homeLabel,
            ip = NetUtil.localIp() ?: "未联网",
        )
    }

    fun memory(): Memory {
        val raw = runCatching { File("/proc/meminfo").readText() }.getOrDefault("")
        var total = 0L
        var avail = 0L
        var free = 0L
        var cached = 0L
        var buffers = 0L
        raw.lineSequence().forEach { line ->
            val value = line.filter { it.isDigit() }.toLongOrNull() ?: return@forEach
            when {
                line.startsWith("MemTotal") -> total = value
                line.startsWith("MemAvailable") -> avail = value
                line.startsWith("MemFree") -> free = value
                line.startsWith("Cached") -> cached = value
                line.startsWith("Buffers") -> buffers = value
            }
        }
        // MemAvailable needs Linux 3.14 / Android 5+; older TV firmwares only report MemFree.
        if (avail == 0L) avail = free + cached + buffers
        return Memory(total, avail)
    }

    /** Storage of the data partition, which is what apps and /sdcard share on a TV. */
    fun storage(): Storage = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        Storage(stat.totalBytes / 1024, stat.availableBytes / 1024)
    }.getOrDefault(Storage(0, 0))

    // ---- apps ----

    fun apps(context: Context): List<TvAppInfo> {
        val pm = context.packageManager
        val infos = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
        return infos.map { ai ->
            val pkg = ai.packageName
            val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(pkg)
            val system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val launchable = runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
            val icon = iconBitmap(runCatching { ai.loadIcon(pm) }.getOrNull())
            TvAppInfo(pkg, label, system, ai.enabled, launchable, icon)
        }.sortedWith(compareBy<TvAppInfo>({ it.system }, { it.label.lowercase() }))
    }

    private fun iconBitmap(drawable: Drawable?, px: Int = 84): ImageBitmap? = runCatching {
        if (drawable == null) return null
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, px, px)
        drawable.draw(canvas)
        bmp.asImageBitmap()
    }.getOrNull()

    fun launchApp(context: Context, app: TvAppInfo): String {
        val intent = runCatching { context.packageManager.getLaunchIntentForPackage(app.pkg) }.getOrNull()
            ?: return "「${app.displayName}」没有可启动的界面"
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            context.startActivity(intent)
            ""
        }.getOrElse { "打开失败：${it.message.orEmpty()}" }
    }

    fun uninstall(context: Context, app: TvAppInfo): String = runCatching {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        ""
    }.getOrElse {
        openAppDetails(context, app.pkg)
        "已打开应用信息，请在系统页面里卸载"
    }

    fun openAppDetails(context: Context, pkg: String) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    // ---- desktop / launchers ----

    private fun isResolver(pkg: String, activity: String): Boolean =
        pkg == "android" && activity.contains("Resolver", ignoreCase = true)

    private fun resolveDefaultHome(pm: PackageManager): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = runCatching { pm.resolveActivity(intent, 0)?.activityInfo }.getOrNull() ?: return null
        if (isResolver(info.packageName, info.name)) return null
        return "${info.packageName}/${info.name}"
    }

    fun launchers(context: Context): List<LauncherInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        val defaultComponent = resolveDefaultHome(pm)
        val seen = mutableSetOf<String>()
        val out = mutableListOf<LauncherInfo>()
        for (ri in resolved) {
            val ai = ri.activityInfo ?: continue
            if (isResolver(ai.packageName, ai.name)) continue
            val component = "${ai.packageName}/${ai.name}"
            if (!seen.add(component)) continue
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(ai.packageName)
            val icon = iconBitmap(runCatching { ai.loadIcon(pm) }.getOrNull(), 72)
            out += LauncherInfo(ai.packageName, ai.name, label, icon, component == defaultComponent)
        }
        // Keep the default launcher first so the list opens on what the TV uses right now.
        return out.sortedByDescending { it.isDefault }
    }

    fun openHomeSettings(context: Context): String = runCatching {
        val intent = Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            "已打开系统「主屏幕」设置，请选择想用的桌面"
        } else {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "已打开系统设置，请找到「主屏幕 / 默认桌面」进行选择"
        }
    }.getOrElse { "打不开系统设置：${it.message.orEmpty()}" }

    /** Ask the system to make [launcher] the default Home. Returns a message for the toast. */
    fun requestDefaultHome(context: Context, launcher: LauncherInfo): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                val started = runCatching {
                    val intent = rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
                    (context as? android.app.Activity)?.startActivity(intent)
                        ?: context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                }.getOrDefault(false)
                if (started) return "请在系统弹窗里选择「${launcher.displayName}」并确认"
            }
        }
        return openHomeSettings(context)
    }

    fun startLauncher(context: Context, launcher: LauncherInfo): String = runCatching {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setComponent(ComponentName(launcher.pkg, launcher.activity))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        ""
    }.getOrElse { "打不开 ${launcher.displayName}：${it.message.orEmpty()}" }

    // ---- cleaning ----

    fun hasFileAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)) return true
        }
        return ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun openAllFilesSettings(context: Context): String = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } else {
            openAppDetails(context, context.packageName)
        }
        "请允许本应用访问存储，返回后重新扫描"
    }.getOrElse { "打不开授权页面：${it.message.orEmpty()}" }

    fun scanJunk(context: Context): List<JunkItem> {
        val items = mutableListOf<JunkItem>()

        // 1. our own caches
        val cacheDirs = listOfNotNull(context.cacheDir, context.externalCacheDir)
        val cacheBytes = cacheDirs.fold(0L) { acc, dir -> acc + dirSize(dir, 6) }
        items += JunkItem(JunkKind.Cache, cacheBytes, cacheDirs.map { it.absolutePath }, enabled = cacheBytes > 0)

        // 2. files previously pushed from the phone and already handled
        val inbox = File(context.filesDir, "incoming")
        val inboxFiles = runCatching { inbox.listFiles()?.filter { it.isFile } }.getOrNull().orEmpty()
        items += JunkItem(JunkKind.Temp, inboxFiles.fold(0L) { a, f -> a + f.length() }, inboxFiles.map { it.absolutePath }, enabled = inboxFiles.isNotEmpty())

        val ext = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        val installed = runCatching { context.packageManager.getInstalledPackages(0).map { it.packageName }.toSet() }
            .getOrDefault(emptySet())

        // 3. thumbnail caches
        val thumbs = if (ext != null) {
            listOf(File(ext, "DCIM/.thumbnails"), File(ext, "Pictures/.thumbnails")).filter { it.isDirectory && it.canRead() }
        } else emptyList()
        items += JunkItem(JunkKind.Thumbs, thumbs.fold(0L) { a, d -> a + dirSize(d, 4) }, thumbs.map { it.absolutePath }, enabled = thumbs.isNotEmpty())

        // 4. stray APK files the owner may want to clear (opt-in, never enabled by default)
        val apks = mutableListOf<File>()
        if (ext != null) {
            for (root in listOf(File(ext, "Download"), File(ext, "Downloads"), ext)) {
                if (!root.isDirectory || !root.canRead()) continue
                walk(root, 3) { f ->
                    if (f.isFile && f.name.endsWith(".apk", ignoreCase = true) && f.length() > 512 * 1024) apks += f
                }
            }
        }
        val uniqueApks = apks.distinctBy { it.absolutePath }.take(80)
        items += JunkItem(JunkKind.Apks, uniqueApks.fold(0L) { a, f -> a + f.length() }, uniqueApks.map { it.absolutePath }, enabled = false)

        // 5. data folders of apps that are no longer installed
        val orphans = mutableListOf<File>()
        if (ext != null && installed.isNotEmpty()) {
            runCatching {
                File(ext, "Android/data").listFiles()?.forEach { child ->
                    if (child.isDirectory && child.name.contains('.') && child.name !in installed) orphans += child
                }
            }
        }
        items += JunkItem(JunkKind.Orphan, orphans.fold(0L) { a, d -> a + dirSize(d, 3) }, orphans.map { it.absolutePath }, enabled = orphans.isNotEmpty())

        return items
    }

    fun clean(context: Context, items: List<JunkItem>): CleanSummary {
        val before = storage()
        var removed = 0
        val extRoot = runCatching { Environment.getExternalStorageDirectory().canonicalPath }.getOrNull() ?: "/sdcard"
        val cacheRoots = listOfNotNull(context.cacheDir, context.externalCacheDir).mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
        val inboxRoot = runCatching { File(context.filesDir, "incoming").canonicalPath }.getOrNull()

        for (item in items.filter { it.enabled && it.paths.isNotEmpty() }) {
            if (item.kind == JunkKind.Cache) {
                for (dir in listOfNotNull(context.cacheDir, context.externalCacheDir)) {
                    val kids = runCatching { dir.listFiles() }.getOrNull() ?: continue
                    for (kid in kids) {
                        if (runCatching { kid.deleteRecursively() }.getOrDefault(false)) removed++
                    }
                }
                continue
            }
            for (path in item.paths) {
                val file = File(path)
                val canonical = runCatching { file.canonicalPath }.getOrNull() ?: continue
                // Only ever delete inside our own folders or shared storage.
                val allowed = cacheRoots.any { canonical.startsWith(it) } ||
                    (inboxRoot != null && canonical.startsWith(inboxRoot)) ||
                    canonical.startsWith(extRoot)
                if (!allowed) continue
                if (item.kind == JunkKind.Apks && !file.isFile) continue
                val ok = runCatching { if (file.isFile) file.delete() else file.deleteRecursively() }.getOrDefault(false)
                if (ok) removed++
            }
        }
        val after = storage()
        return CleanSummary(
            freedStorage = (after.freeKb - before.freeKb).coerceAtLeast(0) * 1024,
            freedMemory = 0,
            removed = removed,
            beforeFree = before.freeKb * 1024,
            afterFree = after.freeKb * 1024,
            beforeAvail = 0,
            afterAvail = 0,
        )
    }

    /** One-tap boost: drop our caches and ask the system to end every third-party background process. */
    fun boost(context: Context): CleanSummary {
        val beforeMem = memory()
        val beforeStore = storage()
        for (dir in listOfNotNull(context.cacheDir, context.externalCacheDir)) {
            runCatching { dir.listFiles()?.forEach { it.deleteRecursively() } }
        }
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val pm = context.packageManager
        val defaultHome = resolveDefaultHome(pm)?.substringBefore('/')
        val keep = setOf(context.packageName, defaultHome, "com.android.systemui", "com.android.settings", "com.android.tv.settings")
        val installed = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
        var touched = 0
        for (ai in installed) {
            if ((ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
            if (ai.packageName in keep) continue
            runCatching { am?.killBackgroundProcesses(ai.packageName) }
            touched++
        }
        runCatching { Thread.sleep(650) }
        System.gc()
        val afterMem = memory()
        val afterStore = storage()
        return CleanSummary(
            freedStorage = (afterStore.freeKb - beforeStore.freeKb).coerceAtLeast(0) * 1024,
            freedMemory = (afterMem.availKb - beforeMem.availKb).coerceAtLeast(0) * 1024,
            removed = touched,
            beforeFree = beforeStore.freeKb * 1024,
            afterFree = afterStore.freeKb * 1024,
            beforeAvail = beforeMem.availKb * 1024,
            afterAvail = afterMem.availKb * 1024,
            boost = true,
        )
    }

    private fun walk(dir: File, depth: Int, visit: (File) -> Unit) {
        if (depth < 0) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            visit(child)
            if (child.isDirectory && !child.name.startsWith(".") && child.name != "Android") {
                walk(child, depth - 1, visit)
            }
        }
    }

    private fun dirSize(dir: File, depth: Int): Long {
        if (depth < 0 || !dir.exists()) return 0
        if (dir.isFile) return dir.length()
        var total = 0L
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return 0
        for (child in children) {
            total += if (child.isDirectory) dirSize(child, depth - 1) else child.length()
        }
        return total
    }
}
