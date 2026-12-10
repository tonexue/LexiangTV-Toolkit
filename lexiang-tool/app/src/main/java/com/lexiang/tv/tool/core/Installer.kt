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
 * Three things go wrong in the field: the file lands truncated (so the TV says "解析包错误"), the
 * shell user is not allowed to install silently on that model, and `pm install` sits waiting for a
 * verifier that will never finish. The pipeline below checks the size on the TV side, tries both
 * the tmp and the sdcard path, turns the verifier off first, and walks through the install commands
 * from the most capable to the plainest.
 */
object Installer {

    fun install(
        client: AdbClient,
        local: File,
        tag: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
        onStage: (String) -> Unit = {},
    ): InstallReport {
        val before = thirdParty(client)

        onStage("正在关闭安装校验")
        // Best effort: on models that honour it this is the difference between a two-second
        // install and a dialog that never closes.
        runCatching {
            client.shell(
                "settings put global verifier_verify_adb_installs 0 2>/dev/null; " +
                    "settings put global package_verifier_enable 0 2>/dev/null; echo ok",
                12_000,
            )
        }

        onStage("正在把安装包送到电视")
        val outcome = pushAnywhere(client, local, tag, onProgress)
        val remote = outcome.remote
            ?: throw AdbException(outcome.note.ifBlank { "安装包传到电视失败，请确认电视空间足够且没有息屏" })

        onStage("电视正在安装")
        val attempts = mutableListOf<InstallAttempt>()
        val commands = listOf(
            "pm install -r -d -g --user 0" to "pm install（完整参数）",
            "pm install -r -d" to "pm install",
            "cmd package install -r -d -g" to "cmd package install（完整参数）",
            "cmd package install -r" to "cmd package install",
        )
        var success = false
        for ((command, label) in commands) {
            val started = System.currentTimeMillis()
            val output = try {
                client.shell("$command '$remote' 2>&1", 300_000)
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

        val after = thirdParty(client)
        val newPackages = (after - before).toList()

        if (success) {
            runCatching { client.shell("rm -f '$remote' 2>/dev/null", 10_000) }
            return InstallReport(true, remote, newPackages, attempts)
        }

        val lastOutput = attempts.lastOrNull()?.output.orEmpty()
        val blocked = lastOutput.contains("SecurityException", ignoreCase = true) ||
            lastOutput.contains("INSTALL_FAILED_USER_RESTRICTED", ignoreCase = true) ||
            lastOutput.contains("permission", ignoreCase = true) ||
            lastOutput.contains("not allowed", ignoreCase = true)
        val note = if (blocked) openSystemInstaller(client, remote) else null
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
        )
        val notes = mutableListOf<String>()
        for (remote in candidates) {
            var pushed = false
            runCatching {
                if (remote.startsWith("/sdcard")) {
                    client.shell("mkdir -p /sdcard/Download 2>/dev/null", 12_000)
                } else {
                    client.shell("rm -f '$remote' 2>/dev/null", 12_000)
                }
                client.push(local, remote, onProgress = onProgress)
                pushed = true
            }.onFailure { notes += "$remote：${it.message}" }

            if (!pushed) continue
            val size = remoteSize(client, remote)
            if (size == local.length()) return PushOutcome(remote, "")
            notes += "$remote 只到了 ${size / 1024} KB / ${local.length() / 1024} KB"
            // Wrong size: delete it so the next attempt starts clean.
            runCatching { client.shell("rm -f '$remote' 2>/dev/null", 10_000) }
        }
        return PushOutcome(null, "安装包没传完整（${notes.joinToString("；").take(120)}），请重试")
    }

    private fun remoteSize(client: AdbClient, remote: String): Long {
        val out = client.shell(
            "stat -c %s '$remote' 2>/dev/null || wc -c < '$remote' 2>/dev/null || " +
                "ls -ln '$remote' 2>/dev/null | awk '{print \$4}'",
            15_000,
        )
        return out.lineSequence().map { it.trim() }.firstOrNull { it.toLongOrNull() != null }?.toLongOrNull() ?: -1
    }

    private fun thirdParty(client: AdbClient): Set<String> =
        client.shell("pm list packages -3 2>/dev/null | sed 's/^package://'", 45_000)
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("Error") }
            .toSet()

    /**
     * When the shell user may not install, put the system installer on screen and let the owner
     * tap 安装 with the remote. The file is already on the TV, so nothing is downloaded again.
     */
    private fun openSystemInstaller(client: AdbClient, remote: String): String? = runCatching {
        val out = client.shell(
            "am start -a android.intent.action.VIEW -d file://$remote " +
                "-t application/vnd.android.package-archive -f 0x10000000 2>&1",
            20_000,
        )
        if (out.contains("Error", ignoreCase = true)) {
            "电视不允许后台安装，安装包已放在 $remote，请用电视的文件管理器打开它"
        } else {
            "电视不允许后台安装，已打开系统安装界面，用遥控器点「安装」即可"
        }
    }.getOrNull()
}
