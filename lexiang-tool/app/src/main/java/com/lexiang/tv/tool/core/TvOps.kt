package com.lexiang.tv.tool.core

import android.util.Base64
import java.io.File

/**
 * Everything the tool asks a TV to do, in one place: the shell scripts, and the parsing of what
 * they print. Kept free of Compose so the rules are easy to follow.
 */
object TvOps {

    /** Package names that must keep running, whatever the owner taps. */
    private val ALWAYS_KEEP = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.tv.settings",
        "com.android.shell",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.providers.settings",
        "com.android.providers.media",
        "com.android.bluetooth",
        "com.android.inputmethod.latin",
    )

    fun isProtected(pkg: String, home: String, guardPkg: String = ""): Boolean {
        if (pkg in ALWAYS_KEEP) return true
        if (pkg.startsWith("app.orchard.tv")) return true
        // The launcher that answers Home right now: disabling it leaves the TV on a black screen.
        if (home.startsWith("$pkg/")) return true
        // The launcher the tool is restoring: stopping it would defeat the guard.
        if (guardPkg.isNotBlank() && pkg == guardPkg) return true
        return false
    }

    // ---- device ----

    /**
     * The quick half of the device info: five getprop reads in one shell round-trip (~0.2 s).
     * The connect screen publishes this first so the TV shows as connected immediately, then
     * [desktopInfo], memory and storage load in parallel in the background.
     */
    fun fastInfo(client: AdbClient): TvInfo {
        val raw = client.shell(
            "echo @@M; getprop ro.product.model; echo @@B; getprop ro.product.brand; " +
                "echo @@R; getprop ro.build.version.release; echo @@S; getprop ro.build.version.sdk; " +
                "echo @@A; getprop ro.product.cpu.abi",
            12_000,
        )
        val s = sections(raw)
        return TvInfo(
            model = s["M"]?.firstOrNull()?.trim().orEmpty(),
            brand = s["B"]?.firstOrNull()?.trim().orEmpty(),
            android = s["R"]?.firstOrNull()?.trim().orEmpty(),
            sdk = s["S"]?.firstOrNull()?.trim()?.toIntOrNull() ?: 0,
            abi = s["A"]?.firstOrNull()?.trim().orEmpty(),
            home = "",
            hasDesktop = false,
        )
    }

    /**
     * The slow half: current Home and installed launchers. `cmd package resolve-activity` and a
     * `pm list packages` grep can each take a second or two on older TVs, so this runs beside the
     * memory and storage reads instead of in front of them.
     */
    fun desktopInfo(client: AdbClient, base: TvInfo): TvInfo {
        val raw = client.shell(
            "echo @@H; cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | tail -n 1; " +
                "echo @@D; pm list packages 2>/dev/null | grep -E 'app\\.orchard\\.tv|app\\.halotv\\.launcher' | head -10",
            25_000,
        )
        val s = sections(raw)
        // `cmd package resolve-activity` arrived in Android 6.0. On 4.x it prints nothing, which
        // used to leave "当前桌面" as 未知 and, worse, disabled the "don't disable the live home
        // launcher" guard. Fall back to the resumed activity from dumpsys.
        var home = s["H"]?.firstOrNull()?.trim().orEmpty()
        if (home.isBlank() || home.contains("not found", ignoreCase = true)) {
            val resumed = runCatching {
                client.shell("dumpsys activity activities 2>/dev/null | grep -m1 'mResumedActivity'", 20_000)
            }.getOrNull().orEmpty()
            home = Regex("""([a-zA-Z0-9_.]+)/([a-zA-Z0-9_.$]+)""").find(resumed)?.value.orEmpty()
        }
        val desktops = s["D"].orEmpty().map { it.removePrefix("package:").trim() }.filter { it.isNotEmpty() }
        return base.copy(
            home = home,
            hasDesktop = desktops.isNotEmpty(),
            desktopPackages = desktops,
        )
    }

    fun info(client: AdbClient): TvInfo = desktopInfo(client, fastInfo(client))

    fun memory(client: AdbClient): Memory = parseMemory(client.shell("cat /proc/meminfo 2>/dev/null", 15_000))

    fun storage(client: AdbClient): Storage = parseStorage(client.shell("df -k /data 2>/dev/null || df /data 2>/dev/null", 15_000))

    // ---- junk ----

    /**
     * One round trip: external caches, data of apps that are gone, stray APKs, thumbnails and the
     * shell's own temp folder. `du` on a 32 GB TV takes a few seconds; the caller shows progress.
     */
    fun scanJunk(client: AdbClient): Triple<Memory, Storage, List<Junk>> {
        val raw = client.shell(
            "echo @@MEM; cat /proc/meminfo 2>/dev/null; " +
                "echo @@DF; df -k /data 2>/dev/null || df /data 2>/dev/null; " +
                "echo @@EXT; du -sk /sdcard/Android/data/* 2>/dev/null; " +
                "echo @@CACHE; du -sk /sdcard/Android/data/*/cache 2>/dev/null; " +
                "echo @@APK; find /sdcard -maxdepth 4 -type f -iname '*.apk' -size +512k " +
                "-exec stat -c '%s|%n' {} \\; 2>/dev/null | head -40; " +
                "echo @@THUMB; du -sk /sdcard/DCIM/.thumbnails /sdcard/Pictures/.thumbnails 2>/dev/null; " +
                "echo @@TMP; du -sk /data/local/tmp 2>/dev/null; " +
                "echo @@PKGS; pm list packages 2>/dev/null | sed 's/^package://'",
            180_000,
        )
        val s = sections(raw)
        val installed = s["PKGS"].orEmpty().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

        val caches = mutableListOf<Pair<String, Long>>()
        var cacheBytes = 0L
        s["CACHE"].orEmpty().forEach { line ->
            val (kb, path) = sizeAndPath(line) ?: return@forEach
            val pkg = path.removePrefix("/sdcard/Android/data/").substringBefore('/')
            if (pkg in installed) {
                caches += path to kb
                cacheBytes += kb
            }
        }

        val orphans = mutableListOf<Pair<String, Long>>()
        var orphanBytes = 0L
        s["EXT"].orEmpty().forEach { line ->
            val (kb, path) = sizeAndPath(line) ?: return@forEach
            val pkg = path.removePrefix("/sdcard/Android/data/").trimEnd('/')
            if (pkg.isNotEmpty() && '/' !in pkg && pkg !in installed && pkg != "obb") {
                orphans += path to kb
                orphanBytes += kb
            }
        }

        val apks = mutableListOf<Pair<String, Long>>()
        var apkBytes = 0L
        s["APK"].orEmpty().forEach { line ->
            val size = line.substringBefore('|').trim().toLongOrNull() ?: return@forEach
            val path = line.substringAfter('|', "").trim()
            if (path.isNotEmpty()) {
                apks += path to size / 1024
                apkBytes += size / 1024
            }
        }

        val thumbs = mutableListOf<Pair<String, Long>>()
        var thumbBytes = 0L
        s["THUMB"].orEmpty().forEach { line ->
            val (kb, path) = sizeAndPath(line) ?: return@forEach
            thumbs += path to kb
            thumbBytes += kb
        }

        val temp = mutableListOf<Pair<String, Long>>()
        var tempBytes = 0L
        s["TMP"].orEmpty().forEach { line ->
            val (kb, path) = sizeAndPath(line) ?: return@forEach
            temp += path to kb
            tempBytes += kb
        }

        val junk = buildList {
            add(Junk(JunkKind.Cache, cacheBytes * 1024, caches.map { it.first }))
            add(Junk(JunkKind.Orphan, orphanBytes * 1024, orphans.map { it.first }))
            add(Junk(JunkKind.Apks, apkBytes * 1024, apks.map { it.first }, enabled = false))
            add(Junk(JunkKind.Thumbs, thumbBytes * 1024, thumbs.map { it.first }))
            add(Junk(JunkKind.Temp, tempBytes * 1024, temp.map { it.first }))
        }
        return Triple(parseMemory(s["MEM"].orEmpty().joinToString("\n")), parseStorage(s["DF"].orEmpty().joinToString("\n")), junk)
    }

    /** Deletes what the owner ticked, then says what the TV actually got back. */
    fun clean(client: AdbClient, junk: List<Junk>): CleanResult {
        val beforeFree = parseStorage(client.shell("df -k /data 2>/dev/null || df /data 2>/dev/null", 15_000)).freeKb
        val beforeMem = parseMemory(client.shell("cat /proc/meminfo 2>/dev/null", 15_000)).availKb

        val commands = mutableListOf<String>()
        var targets = 0
        junk.filter { it.enabled && it.paths.isNotEmpty() }.forEach { item ->
            when (item.kind) {
                JunkKind.Cache -> {
                    commands += "pm trim-caches 64G 2>/dev/null"
                    commands += "rm -rf /sdcard/Android/data/*/cache/* 2>/dev/null"
                    targets++
                }
                JunkKind.Temp -> {
                    commands += "rm -rf /data/local/tmp/* 2>/dev/null"
                    targets += item.paths.size
                }
                else -> {
                    commands += item.paths.joinToString("; ") { p ->
                        if (item.kind == JunkKind.Apks) "rm -f ${quote(p)}" else "rm -rf ${quote(p)}"
                    }
                    targets += item.paths.size
                }
            }
        }
        commands += "sync"
        if (commands.isNotEmpty()) client.shell(commands.joinToString("; "), 240_000)

        val afterFree = parseStorage(client.shell("df -k /data 2>/dev/null || df /data 2>/dev/null", 15_000)).freeKb
        val afterMem = parseMemory(client.shell("cat /proc/meminfo 2>/dev/null", 15_000)).availKb
        return CleanResult(
            freedStorage = (afterFree - beforeFree).coerceAtLeast(0) * 1024,
            freedMemory = (afterMem - beforeMem).coerceAtLeast(0) * 1024,
            removed = targets,
            failed = 0,
            beforeFree = beforeFree * 1024,
            afterFree = afterFree * 1024,
            beforeAvail = beforeMem * 1024,
            afterAvail = afterMem * 1024,
        )
    }

    /** "One-tap boost": end background processes, trim every app's cache, flush writes. */
    fun boost(client: AdbClient): CleanResult {
        val beforeFree = parseStorage(client.shell("df -k /data 2>/dev/null || df /data 2>/dev/null", 15_000)).freeKb
        val beforeMem = parseMemory(client.shell("cat /proc/meminfo 2>/dev/null", 15_000)).availKb
        client.shell(
            "am kill-all 2>/dev/null; pm trim-caches 64G 2>/dev/null; " +
                "rm -rf /sdcard/Android/data/*/cache/* 2>/dev/null; sync",
            120_000,
        )
        val afterFree = parseStorage(client.shell("df -k /data 2>/dev/null || df /data 2>/dev/null", 15_000)).freeKb
        val afterMem = parseMemory(client.shell("cat /proc/meminfo 2>/dev/null", 15_000)).availKb
        return CleanResult(
            freedStorage = (afterFree - beforeFree).coerceAtLeast(0) * 1024,
            freedMemory = (afterMem - beforeMem).coerceAtLeast(0) * 1024,
            removed = 1,
            failed = 0,
            beforeFree = beforeFree * 1024,
            afterFree = afterFree * 1024,
            beforeAvail = beforeMem * 1024,
            afterAvail = afterMem * 1024,
            boost = true,
        )
    }

    // ---- apps ----

    fun apps(client: AdbClient): List<TvApp> {
        val raw = client.shell(
            "echo @@A; pm list packages 2>/dev/null | sed 's/^package://'; " +
                "echo @@T; pm list packages -3 2>/dev/null | sed 's/^package://'; " +
                "echo @@S; pm list packages -s 2>/dev/null | sed 's/^package://'; " +
                "echo @@D; pm list packages -d 2>/dev/null | sed 's/^package://'",
            45_000,
        )
        val s = sections(raw)
        val all = s["A"].orEmpty().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val third = s["T"].orEmpty().map { it.trim() }.toSet()
        val system = s["S"].orEmpty().map { it.trim() }.toSet()
        val disabled = s["D"].orEmpty().map { it.trim() }.toSet()
        return all.map { pkg ->
            TvApp(pkg, system = pkg in system && pkg !in third, enabled = pkg !in disabled)
        }.sortedWith(compareBy({ it.system }, { it.pkg }))
    }

    /**
     * Reads the real application label and launcher icon from the TV.
     *
     * A tiny dex (packed in assets) is pushed to /data/local/tmp and run through `app_process`,
     * which has access to the system PackageManager -- `pm dump` only exposes resource IDs, not
     * the actual text or bitmap. Lines look like `LX1|<pkg>|<label-b64>|<icon-png-b64>`.
     * Any failure returns an empty map so the list can still fall back to package names.
     */
    fun appMeta(client: AdbClient, probe: File): Map<String, AppMeta> {
        val remote = "/data/local/tmp/lxprobe.dex"
        val raw = try {
            client.push(probe, remote, timeoutMs = 30_000)
            client.shell(
                "CLASSPATH=$remote app_process /system/bin com.lexiang.probe.Probe",
                120_000,
            )
        } finally {
            runCatching { client.shell("rm -f $remote", 10_000) }
        }
        if (raw.contains("LXERR|")) return emptyMap()
        val out = HashMap<String, AppMeta>(160)
        for (line in raw.lineSequence()) {
            if (!line.startsWith("LX1|")) continue
            val parts = line.split('|', limit = 4)
            if (parts.size < 4 || parts[1].isEmpty()) continue
            val label = runCatching {
                String(Base64.decode(parts[2], Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrDefault("")
            val icon = runCatching {
                Base64.decode(parts[3], Base64.NO_WRAP)
            }.getOrNull()?.takeIf { it.isNotEmpty() }
            out[parts[1]] = AppMeta(label, icon)
        }
        return out
    }

    fun disable(client: AdbClient, pkg: String): String =
        client.shell("pm disable-user --user 0 ${quote(pkg)} 2>&1", 30_000)

    fun enable(client: AdbClient, pkg: String): String =
        client.shell("pm enable ${quote(pkg)} 2>&1", 30_000)

    fun uninstall(client: AdbClient, pkg: String): String =
        client.shell("pm uninstall --user 0 ${quote(pkg)} 2>&1", 60_000)

    // ---- desktop ----

    /** Whichever launcher answers Home right now, as a `package/activity` string. */
    fun currentHome(client: AdbClient): String {
        val resolved = client.shell(
            "cmd package resolve-activity --brief -a android.intent.action.MAIN " +
                "-c android.intent.category.HOME 2>/dev/null | tail -n 1",
            20_000,
        ).trim()
        if (resolved.contains('/') && !resolved.contains("not found", ignoreCase = true)) return resolved
        // `cmd` arrived in Android 6.0. Older firmwares still report the resumed activity.
        val resumed = runCatching {
            client.shell("dumpsys activity activities 2>/dev/null | grep -m1 'mResumedActivity'", 15_000)
        }.getOrNull().orEmpty()
        return Regex("""([a-zA-Z0-9_.]+)/([a-zA-Z0-9_.$]+)""").find(resumed)?.value.orEmpty()
    }

    /** Set the preferred Home activity, with the old `pm` spelling for pre-6.0 firmwares. */
    fun setHome(client: AdbClient, component: String): String {
        val commands = listOf(
            "cmd package set-home-activity --user 0 ${quote(component)} 2>&1",
            "cmd package set-home-activity ${quote(component)} 2>&1",
            "pm set-home-activity ${quote(component)} 2>&1",
        )
        var last = ""
        for (command in commands) {
            val out = runCatching { client.shell(command, 20_000) }.getOrNull().orEmpty()
            if (out.isBlank() || out.contains("Error", ignoreCase = true) ||
                out.contains("not found", ignoreCase = true) ||
                out.contains("Unknown command", ignoreCase = true)
            ) {
                last = out
                continue
            }
            return out
        }
        return last
    }

    /**
     * Every activity that can answer Home. Some firmwares need the `--user 0` variant, others
     * refuse it, so try both and keep whichever returns components.
     */
    fun homeCandidates(client: AdbClient): List<String> {
        val commands = listOf(
            "cmd package query-activities --brief --user 0 -a android.intent.action.MAIN " +
                "-c android.intent.category.HOME 2>/dev/null",
            "cmd package query-activities --brief -a android.intent.action.MAIN " +
                "-c android.intent.category.HOME 2>/dev/null",
        )
        for (cmd in commands) {
            val out = client.shell(cmd, 25_000)
            val found = out.lineSequence()
                .map { it.trim() }
                .filter { it.contains('/') && !it.contains("Error", ignoreCase = true) }
                .distinct()
                .toList()
            if (found.isNotEmpty()) return found
        }
        return legacyHomeCandidates(client)
    }

    /**
     * Pre-6.0 shell has no `cmd`. Walk third-party packages and read their HOME filter from
     * `dumpsys package`, which every version has. This is only a one-shot detection cost.
     */
    private fun legacyHomeCandidates(client: AdbClient): List<String> {
        val packages = client.shell("pm list packages -3 2>/dev/null | sed 's/^package://'", 25_000)
            .lineSequence().map { it.trim() }.filter { it.contains('.') }.take(80).toList()
        val component = Regex("""[a-zA-Z0-9_.]+/[a-zA-Z0-9_.$]+""")
        val found = mutableListOf<String>()
        for (pkg in packages) {
            val dump = runCatching {
                client.shell("dumpsys package ${quote(pkg)} 2>/dev/null", 12_000)
            }.getOrNull().orEmpty()
            val lines = dump.lines()
            for (i in lines.indices) {
                if (!lines[i].contains("android.intent.category.HOME")) continue
                for (j in (i - 1) downTo maxOf(0, i - 8)) {
                    val match = component.find(lines[j])?.value ?: continue
                    // Filter tables can list another component just above; keep looking.
                    if (!match.startsWith("$pkg/")) continue
                    if (match !in found) found += match
                    break
                }
            }
        }
        return found
    }

    /** Bring back a system app that was disabled or uninstalled for the current user. */
    fun restore(client: AdbClient, pkg: String): String {
        val enabled = client.shell("pm enable --user 0 ${quote(pkg)} 2>&1", 30_000)
        if (enabled.contains("new state", ignoreCase = true) || enabled.contains("enabled", ignoreCase = true)) {
            return enabled
        }
        return client.shell("pm install-existing --user 0 ${quote(pkg)} 2>&1", 45_000)
    }

    fun startDesktop(client: AdbClient, component: String): String =
        client.shell("am start -n ${quote(component)} 2>&1", 25_000)

    /**
     * Vendor-private power-on properties. Stock firmwares ignore the standard HOME role at boot
     * and instead launch a launcher named in these settings; without them the original launcher
     * shows first and the guard has to pull the desktop back seconds later. Mirrors aerial-tv's
     * install.sh: each property is written only on the firmware that reads it, and the old value
     * is saved in Settings.Global so restore.sh can put it back. [pkg]/[component] are whatever
     * desktop was actually installed, so this works for any launcher, not just Aerial.
     * Returns the human-readable list of what was written (empty when nothing applied).
     */
    fun configureBootLaunch(client: AdbClient, pkg: String, component: String, sdk: Int): List<String> {
        val done = mutableListOf<String>()
        fun blank(value: String) = value.isBlank() || value.equals("null", ignoreCase = true)
        // Official script writes `pkg/.MainActivity`; our targets use the fully-qualified class.
        // Expand the shorthand so repeat installs compare equal and don't rewrite the property.
        fun norm(c: String): String {
            val p = c.substringBefore('/')
            val a = c.substringAfter('/', "").let { if (it.startsWith(".")) p + it else it }
            return "$p/$a"
        }

        // Read every value the rules need in ONE shell round-trip. The previous version ran up to
        // eight sequential `sh()` calls, which added several seconds to every desktop install on
        // older TVs before anything was even written.
        val read = client.shell(
            "echo @@BA; settings get system boot_app_componentname 2>/dev/null; " +
                "echo @@BM; settings get system boot_app_mode 2>/dev/null; " +
                "echo @@TCL; pm path com.tcl.ttvs 2>/dev/null; " +
                "echo @@JAM; pm path com.jamdeo.tv.vod 2>/dev/null; " +
                "echo @@VT; getprop persist.vt.use_home_pkg; " +
                "echo @@BS; getprop persist.sys.boot.source_pkg",
            20_000,
        )
        val sec = sections(read)
        fun first(key: String): String =
            sec[key].orEmpty().firstOrNull { it.isNotBlank() }?.trim().orEmpty().let { if (it == "null") "" else it }

        val writes = mutableListOf<String>()

        // TCL / FFALCON: com.tcl.ttvs reads boot_app_mode / boot_app_componentname at power-on.
        // Only where the firmware has the setting: the service is installed or a value exists.
        val bootApp = first("BA")
        val bootMode = first("BM")
        val tclFw = sec["TCL"].orEmpty().any { it.contains("package:") }
        if ((tclFw || bootApp.isNotBlank()) && norm(bootApp) != norm(component)) {
            val savedApp = bootApp.ifBlank { "none" }
            val savedMode = bootMode.ifBlank { "none" }
            writes += "settings put global aerial_boot_app_componentname ${quote(savedApp)}"
            writes += "settings put global aerial_boot_app_mode ${quote(savedMode)}"
            if (savedMode == "none") writes += "settings put system boot_app_mode boot_launcher"
            writes += "settings put system boot_app_componentname ${quote(component)}"
            done += "TCL/雷鸟 开机组件 → $component（原值 $savedApp / $savedMode 已备份）"
        }

        // Hisense VIDAA: the firmware opens this package by explicit component, past the HOME role.
        // Also cover the case where it is empty but 聚好看 (com.jamdeo.tv.vod) is the launcher.
        val hasJamdeo = sec["JAM"].orEmpty().any { it.contains("package:") }
        var vtHome = first("VT")
        if (vtHome.isBlank() && hasJamdeo) vtHome = "-"
        if (vtHome.isNotBlank() && vtHome != pkg) {
            writes += "settings put global aerial_vt_home_pkg ${quote(vtHome)}"
            writes += "setprop persist.vt.use_home_pkg ${quote(pkg)}"
            done += "海信 主页包 → $pkg（原值 $vtHome 已备份）"
        }

        // VIDAA on Android 14+ (MT9655) also reads this one at cold boot / wake. Only where empty.
        if (sdk >= 34 && hasJamdeo) {
            val bootSource = first("BS")
            if (bootSource.isBlank()) {
                writes += "settings put global aerial_boot_source_pkg -"
                writes += "setprop persist.sys.boot.source_pkg ${quote(pkg)}"
                done += "海信 开机来源包 → $pkg（原值空，已备份 -）"
            }
        }
        if (writes.isNotEmpty()) {
            // One more round-trip for all writes, preserving their order.
            runCatching { client.shell(writes.joinToString("; ") + "; echo ok", 20_000) }
        }
        return done
    }

    /**
     * Undo the vendor power-on properties set by [configureBootLaunch]. Mirrors restore.sh: read
     * each saved value, write it back (empty when the backup is "-" / "none"), then delete the
     * backup key. [pkg]/[component] are the desktop we configured, so the fallback branches can
     * recognise our own value. Returns a human-readable list of what was restored.
     */
    fun restoreBootLaunch(client: AdbClient, pkg: String, component: String): List<String> {
        val done = mutableListOf<String>()
        fun sh(cmd: String): String = runCatching { client.shell(cmd, 20_000) }.getOrDefault("").trim()
        fun blank(value: String) = value.isBlank() || value.equals("null", ignoreCase = true)
        fun norm(c: String): String {
            val p = c.substringBefore('/')
            val a = c.substringAfter('/', "").let { if (it.startsWith(".")) p + it else it }
            return "$p/$a"
        }

        // TCL / FFALCON
        val savedApp = sh("settings get global aerial_boot_app_componentname 2>/dev/null")
        if (!blank(savedApp)) {
            val savedMode = sh("settings get global aerial_boot_app_mode 2>/dev/null")
            for ((key, value) in listOf("boot_app_componentname" to savedApp, "boot_app_mode" to savedMode)) {
                val v = if (value in setOf("none", "null", "")) "''" else quote(value)
                sh("settings put system $key $v")
            }
            sh("settings delete global aerial_boot_app_componentname")
            sh("settings delete global aerial_boot_app_mode")
            done += "TCL/雷鸟 开机组件已还原为 $savedApp / ${if (blank(savedMode)) "空" else savedMode}"
        } else if (norm(sh("settings get system boot_app_componentname 2>/dev/null")) == norm(component)) {
            sh("settings put system boot_app_componentname ''")
            done += "TCL/雷鸟 开机组件已清空（无备份值）"
        }

        // Hisense VIDAA Android 14+ boot source
        if (sh("settings get global aerial_boot_source_pkg 2>/dev/null") == "-") {
            sh("setprop persist.sys.boot.source_pkg ''")
            sh("settings delete global aerial_boot_source_pkg")
            done += "海信 开机来源包已清空"
        }

        // Hisense VIDAA home package
        val vtHome = sh("settings get global aerial_vt_home_pkg 2>/dev/null")
        when {
            vtHome == "-" -> {
                sh("setprop persist.vt.use_home_pkg ''")
                sh("settings delete global aerial_vt_home_pkg")
                done += "海信 主页包已清空（恢复固件默认）"
            }
            !blank(vtHome) -> {
                sh("setprop persist.vt.use_home_pkg ${quote(vtHome)}")
                sh("settings delete global aerial_vt_home_pkg")
                done += "海信 主页包已还原为 $vtHome"
            }
            sh("getprop persist.vt.use_home_pkg") == pkg &&
                sh("pm path com.jamdeo.tv.vod 2>/dev/null").contains("package:") -> {
                // Set by hand before we kept backups: VIDAA's own launcher is 聚好看.
                sh("setprop persist.vt.use_home_pkg com.jamdeo.tv.vod")
                done += "海信 主页包已还原为聚好看"
            }
        }
        return done
    }

    /** Current values of the vendor power-on properties, for the diagnostics sheet. */
    fun bootLaunchInfo(client: AdbClient): String {
        fun sh(cmd: String): String = runCatching { client.shell(cmd, 15_000) }.getOrDefault("").trim()
        fun blank(value: String) = value.isBlank() || value.equals("null", ignoreCase = true)
        val rows = listOf(
            "TCL 开机组件" to sh("settings get system boot_app_componentname 2>/dev/null"),
            "TCL 开机模式" to sh("settings get system boot_app_mode 2>/dev/null"),
            "海信 主页包" to sh("getprop persist.vt.use_home_pkg"),
            "海信 开机来源" to sh("getprop persist.sys.boot.source_pkg"),
        )
        return rows.joinToString("\n") { (label, value) ->
            "$label：${if (blank(value)) "未设置" else value}"
        }
    }

    /** A package installed but signed by someone else cannot be updated: say so plainly. */
    fun packagePath(client: AdbClient, pkg: String): String =
        client.shell("pm path ${quote(pkg)} 2>/dev/null", 20_000)

    fun grantWriteSecure(client: AdbClient, pkg: String): String =
        client.shell("pm grant ${quote(pkg)} android.permission.WRITE_SECURE_SETTINGS 2>&1", 20_000)

    /**
     * A guard build keeps Home through its accessibility service. Add it to the existing list
     * rather than replacing it: TalkBack or another service may already be in there.
     */
    fun enableGuard(client: AdbClient, pkg: String, service: String): String {
        val component = "$pkg/$service"
        val current = client.shell("settings get secure enabled_accessibility_services 2>/dev/null", 15_000).trim()
        val merged = when {
            current.isBlank() || current.equals("null", ignoreCase = true) -> component
            current.contains(service, ignoreCase = true) -> current
            else -> "$current:$component"
        }
        return client.shell(
            "settings put secure enabled_accessibility_services ${quote(merged)}; " +
                "settings put secure accessibility_enabled 1; echo guard_on",
            20_000,
        )
    }

    fun disableGuard(client: AdbClient, pkg: String, service: String): String {
        val current = client.shell("settings get secure enabled_accessibility_services 2>/dev/null", 15_000).trim()
        val left = current.split(':').filter {
            it.isNotBlank() && !it.contains(service, ignoreCase = true) &&
                !it.equals("null", ignoreCase = true)
        }
        return client.shell(
            "settings put secure enabled_accessibility_services ${quote(left.joinToString(":"))}; " +
                "echo guard_off",
            20_000,
        )
    }

    /**
     * Open the television's own accessibility settings so the owner can switch on a launcher's
     * guard service by hand. This is the fallback for firmwares that ignore `set-home-activity`
     * or clear the secure setting at boot. Settings packages differ per vendor, so try the
     * standard action first and then the known components, and always end at the plain Settings
     * app so the owner still lands somewhere usable.
     */
    fun openAccessibilitySettings(client: AdbClient): String {
        val attempts = listOf(
            "am start -a android.settings.ACCESSIBILITY_SETTINGS 2>&1" to "无障碍设置",
            "am start -n ${quote("com.android.tv.settings/com.android.tv.settings.accessibility.AccessibilitySettingsActivity")} 2>&1" to "Android TV 无障碍",
            "am start -n ${quote("com.android.settings/com.android.settings.Settings\$AccessibilitySettingsActivity")} 2>&1" to "系统设置 · 无障碍",
            "am start -n ${quote("com.android.tv.settings/com.android.tv.settings.MainSettings")} 2>&1" to "Android TV 设置",
            "am start -n ${quote("com.xiaomi.mitv.settings/.entry.MainActivity")} 2>&1" to "小米设置",
            "am start -a android.settings.SETTINGS 2>&1" to "系统设置",
        )
        val tried = mutableListOf<String>()
        for ((cmd, name) in attempts) {
            val out = runCatching { client.shell(cmd, 15_000) }.getOrNull() ?: continue
            val bad = out.isBlank() ||
                out.contains("Error", ignoreCase = true) ||
                out.contains("not found", ignoreCase = true) ||
                out.contains("has no activity", ignoreCase = true) ||
                out.contains("unable to resolve", ignoreCase = true)
            if (!bad) return "已在电视打开$name"
            tried += name
        }
        return "电视上没有通用的无障碍入口（已试：${tried.joinToString("、")}）。请在原厂桌面的设置里找「无障碍 / 辅助功能」，手动开启第三方桌面的守护服务。"
    }

    // ---- remote ----

    fun key(client: AdbClient, code: Int) {
        client.shell("input keyevent $code", 12_000)
    }

    /**
     * Types into the focused TV field, or opens the TV's global search with [value].
     *
     * `input text` cannot carry Chinese; the search Intent and the clipboard fallback can. The
     * return value is a short status for the phone UI, and a failure throws so the caller can tell
     * the owner which route is missing on their firmware.
     */
    fun text(client: AdbClient, value: String, search: Boolean = false): String {
        if (value.isBlank()) return "没有输入内容"
        val ascii = value.all { it.code in 32..126 }
        if (search || !ascii) {
            val intents = listOf(
                "am start -a android.search.action.SEARCH --es query ${quote(value)}",
                "am start -a android.intent.action.SEARCH --es query ${quote(value)}",
            )
            for (cmd in intents) {
                val out = runCatching { client.shell(cmd, 15_000) }.getOrNull() ?: continue
                val bad = out.contains("Error", ignoreCase = true) ||
                    out.contains("not found", ignoreCase = true) ||
                    out.contains("unable", ignoreCase = true)
                if (!bad) return "已在电视打开搜索：$value"
            }
            // Android 13+ exposes a clipboard command; PASTE is keyevent 279.
            val clip = runCatching { client.shell("cmd clipboard set-text ${quote(value)}", 15_000) }.getOrNull()
            if (clip != null && !clip.contains("Error", ignoreCase = true) &&
                !clip.contains("unknown", ignoreCase = true)
            ) {
                runCatching { client.shell("input keyevent 279", 12_000) }
                return "已将「$value」送到电视输入框并粘贴"
            }
            if (ascii) return typeAscii(client, value)
            throw AdbException("这台电视不支持中文直接输入；请换英文/拼音，或在电视应用里手动粘贴")
        }
        return typeAscii(client, value)
    }

    private fun typeAscii(client: AdbClient, value: String): String {
        val escaped = value.replace(" ", "%s").replace("'", "")
        client.shell("input text ${quote(escaped)}", 15_000)
        return "已输入"
    }

    // ---- parse ----

    private fun sections(raw: String): Map<String, List<String>> {
        val out = linkedMapOf<String, MutableList<String>>()
        var current: String? = null
        raw.lineSequence().forEach { line ->
            val marker = line.trim()
            if (marker.startsWith("@@")) {
                current = marker.removePrefix("@@")
                out.getOrPut(current!!) { mutableListOf() }
            } else {
                current?.let { out[it]?.add(line) }
            }
        }
        return out
    }

    private fun sizeAndPath(line: String): Pair<Long, String>? {
        val parts = line.trim().split(Regex("\\s+"), limit = 2)
        if (parts.size < 2) return null
        val kb = parts[0].toLongOrNull() ?: return null
        return kb to parts[1].trim()
    }

    fun parseMemory(raw: String): Memory {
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
        // MemAvailable only exists on Linux 3.14+ / Android 5+. Android 4.x only reports
        // MemFree, so estimate usable memory the way the kernel does: free + page cache.
        if (avail == 0L) avail = free + cached + buffers
        return Memory(total, avail)
    }

    /** `df` prints either raw 1K-blocks or suffixed sizes, and old toolbox columns vary. */
    private fun parseSize(text: String): Long? {
        val m = Regex("""(?i)^([0-9]+(?:\.[0-9]+)?)\s*([KMGTP]?)B?$""").matchEntire(text.trim())
            ?: return null
        val value = m.groupValues[1].toDoubleOrNull() ?: return null
        val scale = when (m.groupValues[2].uppercase()) {
            "K" -> 1L
            "M" -> 1024L
            "G" -> 1024L * 1024
            "T" -> 1024L * 1024 * 1024
            else -> 1L
        }
        return (value * scale).toLong()
    }

    fun parseStorage(raw: String): Storage {
        // Prefer the row that actually mounts /data; the last row can be a tmpfs or a header.
        val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val row = lines.firstOrNull { it.contains("/data") } ?: lines.lastOrNull { line ->
            parseSize(line.split(Regex("\\s+")).getOrNull(1).orEmpty()) != null
        } ?: return Storage(0, 0)
        val parts = row.split(Regex("\\s+"))
        if (parts.size < 4) return Storage(0, 0)
        val total = parseSize(parts[1]) ?: return Storage(0, 0)
        val free = parseSize(parts[3]) ?: return Storage(0, 0)
        return Storage(total, free)
    }

    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
