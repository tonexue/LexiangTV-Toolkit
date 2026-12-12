package com.lexiang.tv.tool.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Self-update for the phone app itself.
 *
 * The latest release of this repository carries the APK. Version tags are compared numerically
 * (v1.4.8 > v1.4.7) instead of as strings, so v1.4.10 sorts after v1.4.9.
 */
object Updater {

    const val REPO = "tonexue/LexiangTV-Toolkit"
    private const val PAGE = "https://github.com/$REPO"

    private fun parts(value: String): List<Int> =
        Regex("\\d+").findAll(value).map { it.value.toIntOrNull() ?: 0 }.toList()

    fun newer(tag: String, current: String): Boolean {
        val a = parts(tag)
        val b = parts(current)
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    suspend fun check(
        current: String,
        picked: String?,
        lastGoodId: String?,
    ): AppUpdate? = withContext(Dispatchers.IO) {
        val release = Github.latestAny(REPO, "乐享电视管家", picked, lastGoodId)
        val asset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            ?: return@withContext null
        if (!newer(release.tag, current)) return@withContext null
        AppUpdate(
            tag = release.tag,
            version = release.tag.trimStart('v', 'V').ifBlank { release.tag },
            notes = "新版本已发布，下载后直接安装即可，无需重新到 GitHub 找安装包。",
            asset = asset,
            page = "$PAGE/releases/latest",
        )
    }
}
