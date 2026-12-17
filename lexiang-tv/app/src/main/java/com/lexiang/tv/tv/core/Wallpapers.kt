package com.lexiang.tv.tv.core

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Applies a wallpaper image received from the phone: saves a copy into the gallery folder the
 * desktop apps look at (Pictures/LexiangTV), asks Aerial TV to pick it up, and also sets it as the
 * system wallpaper when the firmware supports one.
 */
object TvWallpapers {

    data class ApplyResult(
        val ok: Boolean,
        val systemSet: Boolean,
        val savedPath: String?,
        val message: String,
        val preview: ImageBitmap?,
    )

    fun decodePreview(file: File, maxW: Int = 1280): ImageBitmap? = runCatching {
        decodeScaled(file, maxW)?.asImageBitmap()
    }.getOrNull()

    private fun decodeScaled(file: File, maxW: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) > maxW) sample *= 2
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    private fun extension(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return if (ext in setOf("jpg", "jpeg", "png", "webp", "bmp")) ext else "jpg"
    }

    private fun mimeOf(ext: String): String = when (ext) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        else -> "image/jpeg"
    }

    fun apply(context: Context, file: File): ApplyResult {
        val preview = decodePreview(file, 1280)
            ?: return ApplyResult(false, false, null, "这张图片无法识别，请换一张 JPG / PNG 图片", null)
        val ext = extension(file.name)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "lexiang_$stamp.$ext"
        val saved = saveCopy(context, file, fileName, ext)
        val absolutePath = saved?.second

        // Let Aerial TV's desktop pick the new picture up straight away (it watches this broadcast).
        val aerialSent = if (absolutePath != null) notifyAerial(context, absolutePath) else false

        var systemSet = false
        val bitmap = if (absolutePath != null) decodeScaled(File(absolutePath), 1920) else decodeScaled(file, 1920)
        if (bitmap != null) {
            systemSet = runCatching {
                val wm = WallpaperManager.getInstance(context)
                wm.setBitmap(bitmap)
                true
            }.getOrDefault(false)
            if (!systemSet) {
                systemSet = runCatching {
                    file.inputStream().use { input ->
                        WallpaperManager.getInstance(context).setStream(input)
                        true
                    }
                }.getOrDefault(false)
            }
        }

        val where = saved?.first
        val message = when {
            systemSet && aerialSent -> "壁纸已更换，桌面已生效"
            systemSet -> "壁纸已更换为系统壁纸"
            aerialSent -> "图片已保存到 $where，Aerial 桌面已接收"
            where != null -> "图片已保存到 $where，可在桌面壁纸设置里选择"
            else -> "壁纸保存或设置失败，请重试"
        }
        return ApplyResult(systemSet || aerialSent || saved != null, systemSet, where, message, preview)
    }

    /** Returns (readable location, absolute path) for the saved copy. */
    private fun saveCopy(context: Context, source: File, fileName: String, ext: String): Pair<String, String>? {
        // 1) Public Pictures/LexiangTV — what Aerial TV and gallery apps read.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val viaMediaStore = runCatching {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeOf(ext))
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LexiangTV")
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                resolver.openOutputStream(uri)?.use { out -> source.inputStream().use { it.copyTo(out) } }
                    ?: return@runCatching null
                val abs = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "LexiangTV/$fileName").absolutePath
                "Pictures/LexiangTV/$fileName" to abs
            }.getOrNull()
            if (viaMediaStore != null) return viaMediaStore
        } else {
            val viaFile = runCatching {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "LexiangTV")
                if (!dir.exists()) dir.mkdirs()
                val dest = File(dir, fileName)
                source.inputStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
                "Pictures/LexiangTV/$fileName" to dest.absolutePath
            }.getOrNull()
            if (viaFile != null && File(viaFile.second).length() > 0) return viaFile
        }
        // 2) Our own external files folder always works, even under strict scoped storage.
        return runCatching {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "LexiangTV")
            if (!dir.exists()) dir.mkdirs()
            val dest = File(dir, fileName)
            source.inputStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
            "应用壁纸目录/$fileName" to dest.absolutePath
        }.getOrNull()
    }

    private fun notifyAerial(context: Context, absolutePath: String): Boolean = runCatching {
        val installed = context.packageManager.getPackageInfo("app.orchard.tv", 0) != null
        if (!installed) return false
        val intent = Intent("app.orchard.tv.CONFIG")
            .setComponent(ComponentName("app.orchard.tv", "app.orchard.tv.guard.ConfigReceiver"))
            .putExtra("photo", absolutePath)
        context.sendBroadcast(intent)
        true
    }.getOrDefault(false)
}
