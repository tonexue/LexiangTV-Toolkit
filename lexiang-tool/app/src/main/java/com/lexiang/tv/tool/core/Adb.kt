package com.lexiang.tv.tool.core

import android.content.Context
import android.util.Base64
import com.tananaev.adblib.AdbBase64
import com.tananaev.adblib.AdbConnection
import com.tananaev.adblib.AdbCrypto
import com.tananaev.adblib.AdbStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/** A failure worth showing to the owner, with a sentence rather than a stack trace. */
class AdbException(message: String) : IOException(message)

/**
 * Where the phone's ADB identity lives. The TV remembers the public key once its owner taps
 * "allow", so the second connection onward is silent. Regenerating the pair would ask again.
 */
object AdbKeys {

    private val base64 = object : AdbBase64 {
        override fun encodeToString(data: ByteArray): String = Base64.encodeToString(data, Base64.NO_WRAP)
    }

    @Synchronized
    fun load(context: Context): AdbCrypto {
        val dir = File(context.filesDir, "adb").apply { mkdirs() }
        val privateKey = File(dir, "adbkey")
        val publicKey = File(dir, "adbkey.pub")
        if (privateKey.isFile && publicKey.isFile) {
            runCatching { AdbCrypto.loadAdbKeyPair(base64, privateKey, publicKey) }.getOrNull()?.let { return it }
        }
        val fresh = AdbCrypto.generateAdbKeyPair(base64)
        runCatching { fresh.saveAdbKeyPair(privateKey, publicKey) }
        return fresh
    }
}

/**
 * One TV, over `adb` on the local network: shell commands, file push and install.
 *
 * adblib moves the bytes and signs the auth token; everything above it is here. A TV drops an
 * idle connection, so [retry] reconnects once before giving up.
 */
class AdbClient(
    val host: String,
    val port: Int,
    private val crypto: AdbCrypto,
) : Closeable {

    // Published only after the ADB handshake succeeds. shell()/syncPush() run on the ops pool
    // while connect() runs on Dispatchers.IO, so these must be visible across threads.
    @Volatile
    private var socket: Socket? = null
    @Volatile
    private var connection: AdbConnection? = null
    private val ops = Executors.newCachedThreadPool { r -> Thread(r, "lexiang-adb").apply { isDaemon = true } }

    /**
     * adblib 1.3 gates every WRITE on `writeReady`, which it only re-arms on an ADB-layer OKAY.
     * Some TV firmwares answer the sync service with a WRTE payload instead, leaving the flag
     * false and blocking the second `stream.write()` forever. Re-arm it before each packet.
     */
    private val writeReadyField: java.lang.reflect.Field? by lazy {
        runCatching {
            AdbStream::class.java.getDeclaredField("writeReady").apply { isAccessible = true }
        }.getOrNull()
    }

    private fun writePacket(stream: AdbStream, payload: ByteArray) {
        runCatching { (writeReadyField?.get(stream) as? AtomicBoolean)?.set(true) }
        stream.write(payload)
    }

    val connected: Boolean get() = connection != null

    /** Called when the transport dies under an operation, so the UI can drop its "connected" state. */
    var onLost: (() -> Unit)? = null

    private fun invalidate() {
        closeQuietly()
        onLost?.invoke()
    }

    /** Opens the transport and waits for the TV to accept the key (the dialog on its screen). */
    @Throws(AdbException::class)
    fun connect(timeoutMs: Long = 90_000) {
        closeQuietly()
        val s = Socket()
        var c: AdbConnection? = null
        try {
            s.tcpNoDelay = true
            s.connect(InetSocketAddress(host, port), 8000)
            val created = AdbConnection.create(s, crypto)
            c = created
            // adblib sets connectAttempted only AFTER writing the CNXN packet. Publishing
            // `connection` before the handshake finishes lets a concurrent shell()/syncPush()
            // grab a half-built AdbConnection and blow up with "connect() must be called first".
            // Publish it only once the handshake has actually succeeded.
            val ok = created.connect(timeoutMs, TimeUnit.MILLISECONDS, false)
            if (!ok) throw AdbException("电视没有接受连接，请在电视上点「允许」后重试")
            socket = s
            connection = created
        } catch (e: AdbException) {
            release(c, s)
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            release(c, s)
            throw AdbException("连接超时，请检查电视的网络调试是否已打开")
        } catch (e: Exception) {
            release(c, s)
            throw AdbException(friendly(e))
        }
    }

    /** Tear down a connection that was never published, so no stale socket is left behind. */
    private fun release(c: AdbConnection?, s: Socket) {
        runCatching { c?.close() }
        runCatching { s.close() }
    }

    /** Runs one shell command, reconnecting once if the transport was never fully ready. */
    fun shell(command: String, timeoutMs: Long = 30_000): String = try {
        shellOnce(command, timeoutMs)
    } catch (e: AdbException) {
        // adblib keeps an internal `connectAttempted` flag. If it is false (handshake aborted or
        // the socket died), open() throws IllegalStateException("connect() must be called first").
        // Never show that raw library text to the owner: rebuild the transport and retry once.
        val message = e.message.orEmpty()
        val stale = message.contains("connect() must be called first", ignoreCase = true) ||
            message.contains("还没有连接电视") ||
            message.contains("Already connected", ignoreCase = true)
        if (!stale) throw e
        runCatching { connect(15_000) }
            .getOrElse { throw AdbException("与电视的连接已断开，请重新连接后重试") }
        shellOnce(command, timeoutMs)
    }

    private fun shellOnce(command: String, timeoutMs: Long): String = timedValue(timeoutMs) {
        val c = connection ?: throw AdbException("还没有连接电视")
        // Some firmwares leave the shell stream open after the command exits. Waiting for a close
        // then burns the whole timeout and looks like "the TV did not respond". Echo a unique
        // marker instead and stop as soon as it arrives.
        val marker = "__LX_DONE_${System.nanoTime()}__"
        val end = marker.toByteArray(Charsets.US_ASCII)
        val stream = c.open("shell:$command; echo $marker")
        val out = ByteArrayOutputStream()
        try {
            while (true) {
                val chunk = stream.read() ?: break
                if (chunk.isEmpty()) continue
                out.write(chunk)
                val bytes = out.toByteArray()
                val at = indexOf(bytes, end)
                if (at >= 0) {
                    out.reset()
                    out.write(bytes, 0, at)
                    break
                }
            }
        } catch (e: IOException) {
            // A closed stream still leaves whatever the command printed in the buffer.
        } finally {
            runCatching { stream.close() }
        }
        out.toString("UTF-8")
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) if (haystack[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }

    /** The same command, retried once on a stale connection. */
    fun shellRetry(command: String, timeoutMs: Long = 30_000): String {
        return try {
            shell(command, timeoutMs)
        } catch (e: IOException) {
            if (connection == null) throw e
            runCatching { connect(15_000) }.getOrElse { throw e }
            shell(command, timeoutMs)
        }
    }

    /**
     * Streams a file to the TV.
     *
     * adblib 1.3 declares CONNECT_MAXDATA = 4096, so every packet on this connection must stay
     * below that. The original implementation sent 32 KB DATA packets, which adbd silently drops
     * -- that is why version 1.1 left a 0-byte file and timed out. We now use native sync with
     * small DATA packets (fast, close to `adb push`), verify the landed byte count, and fall back
     * to [AdbSync.pushViaShell] (base64 shell chunks, slower but firmware-agnostic) if the sync
     * path is rejected by a TV whose adbd answers with its own OKAY payload instead of ADB OKAY.
     */
    fun push(local: File, remote: String, onProgress: (sent: Long, total: Long) -> Unit = { _, _ -> }, timeoutMs: Long = 600_000) {
        if (connection == null) throw AdbException("还没有连接电视")
        val total = local.length()
        val budget = minOf(timeoutMs, maxOf(180_000L, total / 40L))
        // 1) Native sync, the fastest path.
        val synced = try {
            val future = ops.submit(Callable { syncPush(local, remote, total, onProgress) })
            try {
                future.get(budget, TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                future.cancel(true)
                false
            } catch (e: ExecutionException) {
                false
            }
        } catch (e: Exception) {
            false
        }
        if (synced) return

        // 2) Raw bytes over the stdin of a `shell:` stream. This needs nothing but `cat` on the
        // TV: no base64, busybox, toybox or printf escape support. Many firmwares (Android 4.x,
        // TCL/VIDAA) have none of those, which is why the shell-chunk fallback used to report
        // "no base64 tool" and left a truncated APK behind.
        if (stdinPushTimed(local, remote, total, onProgress, budget)) return

        // The sync attempt may have left a half-open stream; retry the stdin path on a clean
        // transport before giving up on the binary channel altogether.
        if (runCatching { connect(15_000) }.isSuccess && stdinPushTimed(local, remote, total, onProgress, budget)) return
        if (!connected) throw AdbException("与电视的连接已断开，请重新连接后重试")

        // 3) Last resort: shell chunks with a probed decoder, for firmware that rejects both
        // `sync:` and `shell:` stdin but can still run short shell commands.
        AdbSync.pushViaShell(this, local, remote, onProgress)
    }

    private fun stdinPushTimed(
        local: File,
        remote: String,
        total: Long,
        onProgress: (Long, Long) -> Unit,
        budget: Long,
    ): Boolean {
        val future = try {
            ops.submit(Callable { stdinPush(local, remote, total, onProgress) })
        } catch (e: Exception) {
            return false
        }
        return try {
            future.get(budget, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            future.cancel(true)
            false
        }
    }

    /**
     * Writes the file as raw bytes into the stdin of `shell:cat > <remote>`.
     *
     * Unlike `sync:`, the shell service is a plain pipe: adblib's A_WRTE packets are handed to
     * the shell's stdin verbatim, so no decoder is needed on the TV. Each packet stays under the
     * negotiated 4096-byte maxdata (24-byte ADB header + 4000 bytes payload = 4024).
     */
    private fun stdinPush(local: File, remote: String, total: Long, onProgress: (Long, Long) -> Unit): Boolean {
        val c = connection ?: return false
        val stream = try {
            c.open("shell:cat > '$remote' 2>/dev/null")
        } catch (e: Exception) {
            return false
        }
        try {
            val buffer = ByteArray(4000)
            var sent = 0L
            local.inputStream().use { input ->
                while (true) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    writePacket(stream, buffer.copyOf(n))
                    sent += n
                    onProgress(sent, total)
                }
            }
        } catch (e: Exception) {
            return false
        } finally {
            // Closing the stream sends A_CLSE, which gives `cat` its EOF and flushes the file.
            runCatching { stream.close() }
        }
        Thread.sleep(300)
        return try {
            val landed = shell("wc -c < '$remote' 2>/dev/null", 15_000).trim().toLongOrNull() ?: -1
            landed == total
        } catch (e: Exception) {
            false
        }
    }

    /** Native ADB sync transfer with packets small enough for the 4096-byte negotiated maxdata. */
    private fun syncPush(local: File, remote: String, total: Long, onProgress: (Long, Long) -> Unit): Boolean {
        val c = connection ?: return false
        // open() throws IllegalStateException when adblib's handshake flag is not set. Treat it
        // like any other rejected sync attempt so push() can reconnect and use the shell fallback.
        val stream = try {
            c.open("sync:")
        } catch (e: Exception) {
            return false
        }
        try {
            // adbd reads the path up to and including its trailing NUL, then pops it.
            writePacket(stream, packet("SEND", "$remote,33188\u0000".toByteArray(Charsets.UTF_8)))
            // Some firmwares never deliver the sync-layer OKAY into adblib's read queue; waiting
            // for it deadlocks. Skip the per-packet ACK read and verify the landed size instead.
            // 4000 + 8 (sync header) + 24 (ADB header) = 4032, just under the 4096 maxdata.
            // Fewer, larger packets cut the per-packet reflection/flush overhead substantially.
            val buffer = ByteArray(4000)
            var sent = 0L
            local.inputStream().use { input ->
                while (true) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    writePacket(stream, packet("DATA", buffer.copyOf(n)))
                    sent += n
                    onProgress(sent, total)
                }
            }
            writePacket(stream, packet("DONE", le32(0)))
            Thread.sleep(300)
        } catch (e: Exception) {
            return false
        } finally {
            runCatching { stream.close() }
        }
        return try {
            val landed = shell("wc -c < '$remote' 2>/dev/null", 15_000).trim().toLongOrNull() ?: -1
            landed == total
        } catch (e: Exception) {
            false
        }
    }

    /** Installs an APK already on the TV, returns what `pm` printed. */
    fun install(remotePath: String, timeoutMs: Long = 300_000): String =
        shell("pm install -r -d '$remotePath' 2>&1", timeoutMs)

    override fun close() {
        closeQuietly()
        ops.shutdownNow()
    }

    private fun closeQuietly() {
        runCatching { connection?.close() }
        runCatching { socket?.close() }
        connection = null
        socket = null
    }

    private fun timed(timeoutMs: Long, block: () -> Unit) = timedValue(timeoutMs, block)

    private fun <T> timedValue(timeoutMs: Long, block: () -> T): T {
        val future = ops.submit(Callable { block() })
        return try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            invalidate()
            throw AdbException("电视没有及时回应（可能息屏或断网），请亮屏后重试")
        } catch (e: ExecutionException) {
            val cause = e.cause
            if (cause is IOException) throw cause
            throw AdbException(cause?.message ?: "操作失败")
        } catch (e: InterruptedException) {
            future.cancel(true)
            throw AdbException("操作已取消")
        }
    }

    private fun friendly(e: Exception): String {
        val text = e.message.orEmpty()
        return when {
            text.contains("Authentication", ignoreCase = true) -> "电视拒绝了这台手机的调试授权，请在电视上重新点「允许」"
            text.contains("Connection refused", ignoreCase = true) -> "电视的 5555 端口没有开放，请先打开「网络调试」"
            text.contains("timeout", ignoreCase = true) -> "连接超时，请确认手机和电视在同一个 Wi-Fi"
            else -> "连接失败：${text.ifBlank { e.javaClass.simpleName }}"
        }
    }

}

/** ADB sync packet: 4-byte id, little-endian payload length, then the payload. */
private fun packet(id: String, payload: ByteArray): ByteArray {
    val out = ByteArray(8 + payload.size)
    id.toByteArray(Charsets.US_ASCII).copyInto(out, 0)
    le32(payload.size).copyInto(out, 4)
    payload.copyInto(out, 8)
    return out
}

private fun le32(value: Int): ByteArray = byteArrayOf(
    (value and 0xFF).toByte(),
    ((value shr 8) and 0xFF).toByte(),
    ((value shr 16) and 0xFF).toByte(),
    ((value shr 24) and 0xFF).toByte(),
)
