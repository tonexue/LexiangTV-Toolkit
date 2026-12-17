package com.lexiang.tv.tv.core

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * Installs an APK that is already sitting on the TV (received from the phone, or downloaded from
 * GitHub). Uses the system package installer so the owner confirms with the remote once; this is
 * the only route that works on stock TVs without root or device-owner provisioning.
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
     * Launches the system installer for [file]. Returns "" when the installer opened, otherwise a
     * sentence explaining why it could not.
     */
    fun install(context: Context, file: File): String {
        if (!looksLikeApk(file)) return "这个文件不是完整的 APK（${fmtBytes(file.length())}），可能还没传完"
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse { return "安装包路径不可用：${it.message.orEmpty()}" }

        fun intentFor(action: String) = Intent(action)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, false)
            .also { it.clipData = ClipData.newRawUri("apk", uri) }

        val pm = context.packageManager
        for (action in listOf(Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE)) {
            val intent = intentFor(action)
            if (runCatching { intent.resolveActivity(pm) }.getOrNull() == null) continue
            val opened = runCatching { context.startActivity(intent) }.isSuccess
            if (opened) return ""
        }
        return "电视上没有可用的系统安装器，请检查系统设置"
    }

    fun installedVersion(context: Context, pkg: String): String? = runCatching {
        val info = context.packageManager.getPackageInfo(pkg, 0)
        info.versionName
    }.getOrNull()

    fun isInstalled(context: Context, pkg: String): Boolean =
        runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
}
