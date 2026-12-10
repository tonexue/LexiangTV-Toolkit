package app.orchard.tv.system

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.ApplicationInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Home's swipe-right cleanup. It stops other apps' background processes and asks this process to
 * trim its own heaps. The foreground app, this launcher and system-signed packages are left alone:
 * on a TV those are often the settings or the channel stack, and killing them buys nothing.
 *
 * [Result.freedMb] is the change in the memory Android reports as available. Firmwares differ in
 * how promptly that figure moves, so zero is a valid answer even when processes were stopped.
 */
object MemoryBooster {
    data class Result(val freedMb: Int, val stopped: Int)

    suspend fun clean(context: Context): Result = withContext(Dispatchers.Default) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val pm = app.packageManager
        val before = availableMb(am)

        val running = runCatching { am.runningAppProcesses.orEmpty() }.getOrDefault(emptyList())
        val foreground = running
            .filter { it.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE }
            .flatMap { it.pkgList?.toList().orEmpty() }
            .toSet()
        val background = running
            .filter { it.importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE }
            .flatMap { it.pkgList?.toList().orEmpty() }
            .toSet()

        val targets = background.filter { pkg ->
            pkg != app.packageName && pkg !in foreground && runCatching {
                val info = pm.getApplicationInfo(pkg, 0)
                (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0 &&
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            }.getOrDefault(false)
        }.take(40)

        var stopped = 0
        targets.forEach { pkg ->
            if (runCatching { am.killBackgroundProcesses(pkg) }.isSuccess) stopped++
        }
        // Let the framework reap them, then drop what our own heaps can give back.
        delay(400)
        (app as? Application)?.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        System.gc()
        delay(150)
        val after = availableMb(am)
        Result((after - before).coerceAtLeast(0L).toInt(), stopped)
    }

    private fun availableMb(am: ActivityManager): Long {
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.availMem / (1024L * 1024L)
    }
}
