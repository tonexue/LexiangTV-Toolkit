package com.lexiang.tv.tv.core

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Installs an APK that is already sitting on the TV (received from the phone, or downloaded from
 * GitHub). Uses the system package installer so the owner confirms with the remote once; this is
 * the only route that works on stock TVs without root or device-owner provisioning.
 *
 * TV firmwares differ a lot in how they accept an APK intent: some reject `content://` URIs from
 * FileProvider, some installers don't carry CATEGORY_DEFAULT so `resolveActivity` returns null even
 * though `startActivity` works, and some need an explicit component name. We therefore try several
 * URI/action/component combinations on the main thread instead of pre-gating on `resolveActivity`.
 */
object ApkInstaller {

    data class ApkMeta(val pkg: String?, val label: String, val version: String, val size: Long)

    fun looksLikeApk(file: File): Boolean = runCatching {
        if (!file.isFile || file.length() < 10_000) return false
        val head = ByteArray(4)
        file.inputStream().use { it.read(head) }
        head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
    }.getOrDefault(false)

    fun meta(context: Context, file: File): ApkMeta {
        val pm = context.packageManager
        val info = runCatching { pm.getPackageArchiveInfo(file.absolutePath, 0) }.getOrNull()
            ?: return ApkMeta(null, file.name.removeSuffix(".apk").removeSuffix(".APK"), "", file.length())
        val ai = info.applicationInfo
        if (ai != null) {
            ai.sourceDir = file.absolutePath
            ai.publicSourceDir = file.absolutePath
        }
        val label = runCatching { ai?.loadLabel(pm)?.toString() }.getOrNull().orEmpty()
            .ifBlank { file.name.removeSuffix(".apk").removeSuffix(".APK") }
        return ApkMeta(info.packageName, label, info.versionName.orEmpty(), file.length())
    }

    /** True when Android lets this app open the installer without extra steps. */
    fun canInstall(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
        } else true

    /** Opens the system screen where "安装未知应用" can be granted to this app. */
    fun openInstallPermission(context: Context): String = runCatching {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        } else {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        "请在电视上允许本应用安装应用，返回后会自动继续安装"
    }.getOrElse { "打不开安装权限页面：${it.message.orEmpty()}" }

    /**
     * Copies the APK to a world-readable public path. Many TV system installers only accept a
     * `file://` path under /sdcard and refuse a `content://` URI coming from the app's cache.
     */
    fun publicCopy(context: Context, file: File): File? {
        val dirs = listOfNotNull(
            File(Environment.getExternalStorageDirectory(), "Download"),
            context.getExternalFilesDir(null),
        )
        for (dir in dirs) {
            val target = runCatching {
                if (!dir.exists()) dir.mkdirs()
                val out = File(dir, "lx-${file.name}")
                file.copyTo(out, overwrite = true)
                out.setReadable(true, false)
                out
            }.getOrNull() ?: continue
            if (target.isFile && target.length() == file.length()) return target
        }
        return null
    }

    /**
     * Launches the system installer for [file]. Returns "" when the installer opened, otherwise a
     * sentence explaining why it could not (and where to find the APK for manual install).
     */
    fun install(context: Context, file: File): String {
        if (!looksLikeApk(file)) return "这个文件不是完整的 APK（${fmtBytes(file.length())}），可能还没传完"

        val public = publicCopy(context, file)
        val uris = buildList<Pair<Uri, Boolean>> {
            runCatching { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file) }
                .getOrNull()?.let { add(it to true) }
            public?.let { add(Uri.fromFile(it) to false) }
        }
        if (uris.isEmpty()) return "安装包路径不可用，请重试"

        fun base(action: String, uri: Uri): Intent = Intent(action)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, false)
            .also { it.clipData = ClipData.newRawUri("apk", uri) }

        val intents = buildList<Intent> {
            // content:// first (FileProvider), then file:// public path — different TVs accept different ones.
            for ((uri, _) in uris) {
                add(base(Intent.ACTION_VIEW, uri))
                add(base(Intent.ACTION_INSTALL_PACKAGE, uri))
            }
            // Explicit component fallback for firmwares whose installer lacks CATEGORY_DEFAULT.
            for ((uri, _) in uris) {
                for (component in listOf(
                    ComponentName("com.android.packageinstaller", "com.android.packageinstaller.PackageInstallerActivity"),
                    ComponentName("com.google.android.packageinstaller", "com.android.packageinstaller.PackageInstallerActivity"),
                )) {
                    add(base(Intent.ACTION_VIEW, uri).setComponent(component))
                }
            }
        }

        // startActivity must run on the main thread; callers may be on Dispatchers.IO.
        val opened = runOnMain {
            var ok = false
            for (intent in intents) {
                if (runCatching { context.startActivity(intent) }.isSuccess) {
                    ok = true
                    break
                }
            }
            ok
        }
        val hint = public?.absolutePath?.let { "；如未弹出，可用电视文件管理器打开 $it" }.orEmpty()
        return if (opened) "" else "电视上没有可用的系统安装器$hint"
    }

    /** Runs [block] on the main thread and waits for its result, from any caller thread. */
    private fun runOnMain(block: () -> Boolean): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) return runCatching(block).getOrDefault(false)
        val latch = CountDownLatch(1)
        var result = false
        Handler(Looper.getMainLooper()).post {
            result = runCatching(block).getOrDefault(false)
            latch.countDown()
        }
        latch.await(10, TimeUnit.SECONDS)
        return result
    }

    fun installedVersion(context: Context, pkg: String): String? = runCatching {
        val info = context.packageManager.getPackageInfo(pkg, 0)
        info.versionName
    }.getOrNull()

    fun isInstalled(context: Context, pkg: String): Boolean =
        runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
}
