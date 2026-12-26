package com.lexiang.tv.tv.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * A small HTTP server that runs on the TV while the push page is open. A phone on the same Wi-Fi
 * opens http://<tv-ip>:<port>/ and uploads an APK or a wallpaper straight into the TV.
 *
 * Uploads use a raw POST body (the browser sends the File object as-is), so the bytes are streamed
 * once to disk while progress is reported to both screens. No multipart parsing, no temp copies.
 */
class UploadServer(
    private val incomingDir: File,
    private val pageHtml: () -> String,
    private val statusJson: () -> String,
    private val onUploadBegin: (kind: String, name: String, total: Long) -> Unit,
    private val onUploadProgress: (received: Long, total: Long) -> Unit,
    private val onUploadReceived: (kind: String, name: String, file: File) -> String,
    private val onUploadError: (kind: String, name: String, message: String) -> Unit,
    private val onBusyChanged: (Boolean) -> Unit = {},
    private val searchPageHtml: (() -> String)? = null,
    private val onSearch: (String) -> Unit = {},
) {
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile var port: Int = 0
        private set
    private val running = AtomicBoolean(false)
    private val busy = AtomicBoolean(false)

    /** Binds the first free port from [preferred] and starts accepting connections. */
    fun start(preferred: List<Int> = listOf(8080, 8081, 8082, 8088, 8090)): Int {
        if (running.get()) return port
        runCatching { incomingDir.mkdirs() }
        var socket: ServerSocket? = null
        for (p in preferred) {
            socket = runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress("0.0.0.0", p), 16)
                }
            }.getOrNull()
            if (socket != null) break
        }
        if (socket == null) socket = ServerSocket(0, 16, InetAddress.getByName("0.0.0.0"))
        port = socket.localPort
        serverSocket = socket
        running.set(true)
        val listener = socket
        thread(name = "lx-push-accept", isDaemon = true) {
            while (running.get()) {
                val client = try {
                    listener.accept()
                } catch (e: Exception) {
                    if (running.get()) continue else break
                }
                thread(name = "lx-push-conn", isDaemon = true) {
                    try {
                        handle(client)
                    } catch (_: Exception) {
                    } finally {
                        runCatching { client.close() }
                    }
                }
            }
        }
        return port
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        port = 0
    }

    val isRunning: Boolean get() = running.get()
    val isBusy: Boolean get() = busy.get()

    // ---- request handling ----

    private fun handle(socket: Socket) {
        socket.soTimeout = 30_000
        socket.tcpNoDelay = true
        val input = BufferedInputStream(socket.getInputStream(), 64 * 1024)
        val output = BufferedOutputStream(socket.getOutputStream(), 32 * 1024)
        val requestLine = readLine(input) ?: return
        val parts = requestLine.split(' ')
        if (parts.size < 2) return
        val method = parts[0].uppercase()
        val target = parts[1]

        val headers = HashMap<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
        }

        val qIndex = target.indexOf('?')
        val path = if (qIndex >= 0) target.substring(0, qIndex) else target
        val query = if (qIndex >= 0) parseQuery(target.substring(qIndex + 1)) else emptyMap()

        when {
            method == "GET" && (path == "/" || path == "/index.html") -> {
                respond(output, 200, "text/html; charset=utf-8", pageHtml().toByteArray(Charsets.UTF_8))
            }
            method == "GET" && path == "/search" && searchPageHtml != null -> {
                respond(output, 200, "text/html; charset=utf-8", searchPageHtml().toByteArray(Charsets.UTF_8))
            }
            method == "GET" && path == "/api/search" -> {
                val q = query["q"].orEmpty().trim().take(80)
                if (q.isEmpty()) {
                    respondJson(output, 400, err("请输入搜索关键词"))
                } else {
                    onSearch(q)
                    respondJson(output, 200, "{\"ok\":true,\"q\":${json(q)}}")
                }
            }
            method == "GET" && path == "/api/status" -> {
                respondJson(output, 200, statusJson())
            }
            method == "GET" && path == "/api/ping" -> {
                respondJson(output, 200, "{\"ok\":true,\"port\":$port}")
            }
            method == "GET" && path == "/favicon.ico" -> {
                respond(output, 204, "image/x-icon", ByteArray(0))
            }
            method == "POST" && path == "/api/upload" -> {
                handleUpload(input, output, headers, query)
            }
            else -> respondJson(output, 404, err("没有这个地址"))
        }
        runCatching { output.flush() }
    }

    private fun handleUpload(
        input: BufferedInputStream,
        output: OutputStream,
        headers: Map<String, String>,
        query: Map<String, String>,
    ) {
        val kind = (query["type"] ?: "").lowercase()
        if (kind != "apk" && kind != "wallpaper") {
            respondJson(output, 400, err("上传类型不对"))
            return
        }
        val rawName = sanitizeName(runCatching { URLDecoder.decode(query["name"].orEmpty(), "UTF-8") }.getOrDefault(""))
        val total = headers["content-length"]?.trim()?.toLongOrNull() ?: -1L
        if (total <= 0) {
            respondJson(output, 411, err("缺少文件大小，无法接收"))
            return
        }
        val limit = if (kind == "apk") 600L * 1024 * 1024 else 80L * 1024 * 1024
        if (total > limit) {
            respondJson(output, 413, err("文件太大（上限 ${limit / 1024 / 1024} MB）"))
            return
        }
        val extOk = if (kind == "apk") rawName.endsWith(".apk", ignoreCase = true) else isImageName(rawName)
        if (rawName.isBlank() || !extOk) {
            respondJson(output, 400, err(if (kind == "apk") "请选择 .apk 安装包" else "请选择 JPG / PNG / WebP 图片"))
            return
        }
        if (headers["expect"].equals("100-continue", ignoreCase = true)) {
            output.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
            output.flush()
        }
        if (!busy.compareAndSet(false, true)) {
            respondJson(output, 409, err("电视正在接收另一个文件，请稍候"))
            return
        }
        onBusyChanged(true)
        val tmp = File(incomingDir, ".upload_${System.currentTimeMillis()}.part")
        try {
            onUploadBegin(kind, rawName, total)
            var received = 0L
            var lastTick = 0L
            val buf = ByteArray(64 * 1024)
            FileOutputStream(tmp).use { fileOut ->
                while (received < total) {
                    val want = minOf(buf.size.toLong(), total - received).toInt()
                    val n = input.read(buf, 0, want)
                    if (n < 0) break
                    fileOut.write(buf, 0, n)
                    received += n
                    val now = System.currentTimeMillis()
                    if (now - lastTick >= 80) {
                        lastTick = now
                        onUploadProgress(received, total)
                    }
                }
            }
            if (received != total) {
                runCatching { tmp.delete() }
                val message = "传输中断，只收到 ${fmtBytes(received)}"
                onUploadError(kind, rawName, message)
                respondJson(output, 400, err(message))
                return
            }

            // A quick sanity check before the file is handed to the installer / wallpaper setter.
            val bad = if (kind == "apk") {
                if (!ApkInstaller.looksLikeApk(tmp)) "这不是有效的 APK 安装包（文件不完整或格式不对）" else null
            } else {
                if (TvWallpapers.decodePreview(tmp, 64) == null) "图片无法识别，请换一张 JPG / PNG 图片" else null
            }
            if (bad != null) {
                runCatching { tmp.delete() }
                onUploadError(kind, rawName, bad)
                respondJson(output, 400, err(bad))
                return
            }
            onUploadProgress(total, total)
            val dest = uniqueFile(incomingDir, rawName)
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            val message = onUploadReceived(kind, rawName, dest)
            respondJson(output, 200, "{\"ok\":true,\"message\":${json(message)},\"name\":${json(rawName)},\"size\":$total}")
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            val message = e.message ?: "接收失败"
            onUploadError(kind, rawName, message)
            runCatching { respondJson(output, 500, err(message)) }
        } finally {
            busy.set(false)
            onBusyChanged(false)
        }
    }

    // ---- HTTP helpers ----

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        var any = false
        while (true) {
            val b = input.read()
            if (b < 0) return if (any) sb.toString() else null
            any = true
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length > 8192) return sb.toString()
            sb.append(b.toChar())
        }
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val out = HashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val value = if (idx >= 0) pair.substring(idx + 1) else ""
            out[runCatching { URLDecoder.decode(key, "UTF-8") }.getOrDefault(key)] =
                runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
        }
        return out
    }

    private fun respond(output: OutputStream, code: Int, contentType: String, body: ByteArray) {
        val reason = when (code) {
            200 -> "OK"
            204 -> "No Content"
            400 -> "Bad Request"
            404 -> "Not Found"
            409 -> "Conflict"
            411 -> "Length Required"
            413 -> "Payload Too Large"
            500 -> "Internal Server Error"
            else -> "OK"
        }
        val head = "HTTP/1.1 $code $reason\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\n" +
            "Connection: close\r\n\r\n"
        output.write(head.toByteArray(Charsets.ISO_8859_1))
        if (body.isNotEmpty()) output.write(body)
        output.flush()
    }

    private fun respondJson(output: OutputStream, code: Int, jsonText: String) =
        respond(output, code, "application/json; charset=utf-8", jsonText.toByteArray(Charsets.UTF_8))

    private fun err(message: String) = "{\"ok\":false,\"message\":${json(message)}}"

    companion object {
        fun json(text: String): String {
            val sb = StringBuilder("\"")
            for (ch in text) {
                when (ch) {
                    '\\' -> sb.append("\\\\")
                    '"' -> sb.append("\\\"")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> if (ch.code < 0x20) sb.append("\\u").append(String.format("%04x", ch.code)) else sb.append(ch)
                }
            }
            return sb.append('"').toString()
        }

        fun sanitizeName(name: String): String {
            val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
            val cleaned = buildString {
                for (ch in base) {
                    if (ch.code < 0x20 || ch in "\\/:*?\"<>|" || ch.code == 0x7f) append('_') else append(ch)
                }
            }.trim().trimEnd('.')
            return cleaned.take(96)
        }

        private fun isImageName(name: String): Boolean {
            val lower = name.lowercase()
            return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
                lower.endsWith(".webp") || lower.endsWith(".bmp")
        }

        private fun uniqueFile(dir: File, name: String): File {
            var dest = File(dir, name)
            if (!dest.exists()) return dest
            val stem = name.substringBeforeLast('.', name)
            val ext = if (name.contains('.')) "." + name.substringAfterLast('.') else ""
            var i = 1
            while (dest.exists() && i < 100) {
                dest = File(dir, "${stem}_$i$ext")
                i++
            }
            return dest
        }
    }
}
