package com.lexiang.tv.tool.core

import java.io.File

/** One `pm install` variant and what the TV answered. */
data class InstallAttempt(val label: String, val output: String, val success: Boolean)

/**
 * What happened when the phone tried to install a file. [raw] is what the TV printed, kept so the
 * owner can copy it instead of guessing why "安装失败" appeared.
 */
data class InstallReport(
    val ok: Boolean,
    val remote: String,
    val newPackages: List<String>,
    val attempts: List<InstallAttempt>,
    val note: String? = null,
) {
    val raw: String
        get() = attempts.joinToString("\n") { attempt ->
            val text = attempt.output.trim().replace("\r", "").replace("\n", " ").take(240)
            "${attempt.label} → ${text.ifBlank { "（无输出）" }}"
        }
}

/**
 * Pushing an APK to a television and getting it installed, on the firmwares this tool has met.
 *
 * Four things go wrong in the field: the file lands truncated (so the TV says "解析包错误"), the
 * shell user is not allowed to install silently on that model, `pm install` sits waiting for a
 * verifier that will never finish, and a vendor verifier rejects every adb-side install with
 * INSTALL_FAILED_VERIFICATION_FAILURE. The pipeline checks the size on the TV side, tries the tmp
 * and sdcard paths, turns the AOSP verifier off first, walks through the install commands from the
 * most capable to the plainest, and finally hands the APK to the TV's own installer.
 */
object Installer {

    fun install(
        client: AdbClient,
        local: File,
        tag: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
        onStage: (String) -> Unit = {},
    ): InstallReport {
        onStage("正在关闭安装校验")
        // Best effort: on models that honour it this is the difference between a two-second
        // install and a dialog that never closes. It runs on its own thread while the APK is
        // being pushed, so it costs no extra round-trip before the transfer begins.
        val verifierOff = Thread({
            runCatching {
                client.shell(
                    "settings put global verifier_verify_adb_installs 0 2>/dev/null; " +
                        "settings put global package_verifier_enable 0 2>/dev/null; echo ok",
                    12_000,
                )
            }
        }, "lx-verifier-off").apply { isDaemon = true; start() }

        onStage("正在把安装包送到电视")
        val outcome = pushAnywhere(client, local, tag, onProgress)
        val remote = outcome.remote
            ?: throw AdbException(outcome.note.ifBlank { "安装包传到电视失败，请确认电视空间足够且没有息屏" })

        // The settings command almost always finished during the push; never let it block install.
        runCatching { verifierOff.join(3_000) }

        onStage("电视正在安装")
        val attempts = mutableListOf<InstallAttempt>()
        // Most compatible spelling first: `--user 0` is rejected on some Android 5/6 TVs and `-g`
        // only arrived in Android 6, so those variants run as fallbacks instead of costing every
        // owner a failed round-trip before the real install starts.
        val commands = listOf(
            "pm install -r -d" to "pm install",
            "pm install -r -d -g" to "pm install（授予权限）",
            "cmd package install -r -d -g" to "cmd package install（授予权限）",
            "cmd package install -r" to "cmd package install",
        )
        var success = false
        var verificationBlocked = false
        var timedOut = false
        for ((command, label) in commands) {
            val started = System.currentTimeMillis()
            val output = try {
                // A soft timeout: a silent `pm` must not tear down a healthy ADB link, because
                // the system-installer fallback below still needs it (and 300 s × 4 variants
                // used to leave the owner staring at a spinner for up to 20 minutes).
                client.shell("$command '$remote' 2>&1", 180_000, keepConnectionOnTimeout = true)
            } catch (e: AdbTimeoutException) {
                attempts += InstallAttempt(label, e.message ?: "电视没有及时回应", false)
                timedOut = true
                break
            } catch (e: Exception) {
                attempts += InstallAttempt(label, e.message ?: "命令没有执行", false)
                continue
            }
            val spent = System.currentTimeMillis() - started
            val done = output.contains("Success", ignoreCase = true)
            attempts += InstallAttempt(label, output, done)
            if (done) {
                success = true
                break
            }
            // A vendor verifier (TCL/雷鸟/部分海信) rejects every adb-side install command with
            // the same answer. Trying the remaining `pm`/`cmd` variants only adds minutes; the
            // only working route is the TV's own installer, handled in openSystemInstaller().
            if (output.contains("VERIFICATION_FAILURE", ignoreCase = true)) {
                verificationBlocked = true
                break
            }
            // A code from the package manager is the TV's final answer; another command will not
            // change it, and retrying only makes the owner wait twice as long.
            if (output.contains("INSTALL_", ignoreCase = true) ||
                output.contains("Error: Unable to open file", ignoreCase = true)
            ) {
                break
            }
            // A long silence means the TV is showing a dialog and waiting for the remote. Trying
            // three more commands would just add twenty minutes to the same wait.
            if (spent > 60_000) break
        }

        // `pm list packages` took a second or two on each side and was only used to guess the new
        // package name; callers that need it ask `Installer.installed(pkg)` instead.
        val newPackages = emptyList<String>()

        if (success) {
            runCatching { client.shell("rm -f '$remote' 2>/dev/null", 10_000) }
            return InstallReport(true, remote, newPackages, attempts)
        }

        val lastOutput = attempts.lastOrNull()?.output.orEmpty()
        val blocked = verificationBlocked ||
            lastOutput.contains("SecurityException", ignoreCase = true) ||
            lastOutput.contains("INSTALL_FAILED_USER_RESTRICTED", ignoreCase = true) ||
            lastOutput.contains("permission", ignoreCase = true) ||
            lastOutput.contains("not allowed", ignoreCase = true)
        val note = when {
            timedOut -> openSystemInstaller(client, remote, verification = false, timedOut = true)
            blocked -> openSystemInstaller(client, remote, verificationBlocked)
            else -> null
        }
        return InstallReport(false, remote, newPackages, attempts, note)
    }

    /** `pm install` still succeeded but the TV kept the package hidden? Treat that as done too. */
    fun installed(client: AdbClient, pkg: String): Boolean =
        client.shell("pm path '$pkg' 2>/dev/null", 20_000).contains("package:", ignoreCase = true)

    // ---- push ----

    /** Where a push landed, or why none did. */
    private class PushOutcome(val remote: String?, val note: String)

    /**
     * `/data/local/tmp` is the usual target, but a few models mount it read-only for the shell
     * user. `/sdcard/Download` is the fallback, and both are checked for the exact byte count
     * because a half-written file is what makes the TV say the package is broken.
     */
    private fun pushAnywhere(
        client: AdbClient,
        local: File,
        tag: String,
        onProgress: (Long, Long) -> Unit,
    ): PushOutcome {
        val candidates = listOf(
            "/data/local/tmp/lx-$tag.apk",
            "/sdcard/Download/lx-$tag.apk",
            "/sdcard/lx-$tag.apk",
        )
        val notes = mutableListOf<String>()
        var transportProblem = false
        for (remote in candidates) {
            var pushed = false
            runCatching {
                if (remote.startsWith("/sdcard")) {
                    client.shell("mkdir -p '${remote.substringBeforeLast('/')}' 2>/dev/null", 12_000)
                }
                client.shell("rm -f '$remote' 2>/dev/null", 12_000)
                client.push(local, remote, onProgress = onProgress)
                pushed = true
            }.onFailure {
                notes += "$remote：${it.message}"
                transportProblem = true
            }

            if (!pushed) continue
            val size = remoteSize(client, remote)
            // size < 0 means the TV answered no size tool at all (minimal firmware). push() has
            // already confirmed the write stream completed, so trust it; pm install re-verifies
            // the APK itself. Only reject when adbd reports a definite smaller byte count.
            if (size == local.length() || size < 0) return PushOutcome(remote, "")
            notes += "$remote 只到了 ${size / 1024} KB / ${local.length() / 1024} KB"
            // Wrong size: delete it so the next attempt starts clean.
            runCatching { client.shell("rm -f '$remote' 2>/dev/null", 10_000) }
        }
        val detail = notes.joinToString("；").take(260)
        val prefix = if (transportProblem && notes.none { it.contains("只到了") }) {
            "电视拒绝了安装包传输"
        } else {
            "安装包没传完整"
        }
        return PushOutcome(null, "$prefix（$detail）")
    }

    private fun remoteSize(client: AdbClient, remote: String): Long = client.remoteSize(remote)

    /**
     * When the shell user may not install — or a vendor verifier rejects every adb-side command —
     * hand the APK to the TV's own installer and let the owner tap 安装 with the remote.
     * The file is already on the TV, so nothing is downloaded again.
     *
     * `file://` needs a public path: the system installer cannot read /data/local/tmp on Android
     * 7+, and some firmwares only show their confirmation dialog for files under /sdcard.
     */
    private fun openSystemInstaller(
        client: AdbClient,
        remote: String,
        verification: Boolean,
        timedOut: Boolean = false,
    ): String {
        // `pm install` may have died on a 300s timeout that invalidated the transport. The ADB
        // key is persisted, so a reconnect is silent and needs no new TV authorization.
        if (!client.connected) runCatching { client.connect(15_000) }
        val name = remote.substringAfterLast('/')
        val publicPath = "/sdcard/Download/$name"
        runCatching {
            client.shell(
                "mkdir -p /sdcard/Download 2>/dev/null; cp '$remote' '$publicPath' 2>/dev/null; " +
                    "chmod 0644 '$publicPath' 2>/dev/null; echo ok",
                20_000,
            )
        }
        val intents = listOf(
            "am start -a android.intent.action.VIEW -d file://$publicPath " +
                "-t application/vnd.android.package-archive -f 0x10000000 --grant-read-uri-permission",
            "am start -a android.intent.action.INSTALL_PACKAGE -d file://$publicPath " +
                "-t application/vnd.android.package-archive -f 0x10000000",
            "am start -n com.android.packageinstaller/.PackageInstallerActivity " +
                "-a android.intent.action.VIEW -d file://$publicPath " +
                "-t application/vnd.android.package-archive -f 0x10000000",
            "am start -a android.intent.action.VIEW -d file://$publicPath " +
                "-t application/vnd.android.package-archive -f 0x10000000",
            "am start -a android.intent.action.VIEW -d file://$remote " +
                "-t application/vnd.android.package-archive -f 0x10000000",
        )
        var opened = false
        for (intent in intents) {
            val out = runCatching { client.shell("$intent 2>&1", 20_000) }.getOrNull().orEmpty()
            if (out.contains("Error", ignoreCase = true) || out.contains("Exception", ignoreCase = true)) continue
            opened = true
            break
        }
        return when {
            timedOut && opened ->
                "电视后台安装超时（可能弹出了确认框）。已打开系统安装界面，请用遥控器点「安装 / 同意」；" +
                    "没弹出就用电视的文件管理器打开 $publicPath"
            timedOut ->
                "电视后台安装超时，安装包已放到 $publicPath，请用电视的「文件管理 / 多屏互动」打开它手动安装"
            verification && opened ->
                "电视厂商的安装校验拦下了后台安装（安装包本身没问题）。已打开系统安装界面，" +
                    "请回到电视桌面用遥控器点「安装 / 同意」；没弹出就用电视的文件管理器打开 $publicPath"
            verification ->
                "电视厂商的安装校验拦下了后台安装（安装包本身没问题）。请用电视的「文件管理 / 多屏互动」" +
                    "打开 $publicPath 手动安装；若确认框被视频画面盖住，先回到桌面再试"
            opened ->
                "电视不允许后台安装，已打开系统安装界面，用遥控器点「安装」即可（文件在 $publicPath）"
            else ->
                "电视不允许后台安装，安装包已放在 $publicPath，请用电视的文件管理器打开它"
        }
    }
}
