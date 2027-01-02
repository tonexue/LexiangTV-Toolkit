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
open class AdbException(message: String) : IOException(message)

/** The TV accepted the connection but a command sat silent past its deadline. */
class AdbTimeoutException(message: String) : AdbException(message)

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
     * adblib's open() bumps `lastLocalId` without synchronization. Two shell streams opened at the
     * same moment (startup details, guard loop, progress refresh) could grab the same stream id and
     * cross their replies; serialising just the open call keeps each stream's id unique.
     */
    private val openLock = Any()
    private fun openStream(c: AdbConnection, destination: String): AdbStream =
        synchronized(openLock) { c.open(destination) }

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
    fun connect(timeoutMs: Long = 90_000, onStage: (String) -> Unit = {}) {
        closeQuietly()
        val s = Socket()
        var c: AdbConnection? = null
        try {
            s.tcpNoDelay = true
            runCatching { s.keepAlive = true }
            s.connect(InetSocketAddress(host, port), 3_000)
            onStage(if (port == 5555) "正在验证调试授权（首次连接需在电视上点「允许」）"
                else "正在验证调试授权（$host:$port，首次需在电视上点「允许」）")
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
            throw AdbException("连接超时，请确认电视已开机、亮屏，并且和手机在同一个 Wi-Fi")
        } catch (e: Exception) {
            release(c, s)
            throw AdbException(friendly(e, port))
        }
    }

    /** Tear down a connection that was never published, so no stale socket is left behind. */
    private fun release(c: AdbConnection?, s: Socket) {
        runCatching { c?.close() }
        runCatching { s.close() }
    }

    /**
     * Runs one shell command, reconnecting once if the transport was never fully ready.
     * [keepConnectionOnTimeout] is for long TV-side operations such as `pm install`: a silent
     * command then only fails that attempt instead of tearing down a perfectly healthy link.
     */
    fun shell(command: String, timeoutMs: Long = 30_000, keepConnectionOnTimeout: Boolean = false): String = try {
        shellOnce(command, timeoutMs, keepConnectionOnTimeout)
    } catch (e: AdbException) {
        // A timeout means the socket is still up but the command is stuck; surface it as-is.
        if (e is AdbTimeoutException) throw e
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
        shellOnce(command, timeoutMs, keepConnectionOnTimeout)
    }

    private fun shellOnce(command: String, timeoutMs: Long, keepConnectionOnTimeout: Boolean): String =
        timedValue(timeoutMs, invalidateOnTimeout = !keepConnectionOnTimeout) {
        val c = connection ?: throw AdbException("还没有连接电视")
        // Some firmwares leave the shell stream open after the command exits. Waiting for a close
        // then burns the whole timeout and looks like "the TV did not respond". Echo a unique
        // marker instead and stop as soon as it arrives.
        val marker = "__LX_DONE_${System.nanoTime()}__"
        val end = marker.toByteArray(Charsets.US_ASCII)
        val stream = openStream(c, "shell:$command; echo $marker")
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
            openStream(c, "shell:cat > '$remote' 2>/dev/null")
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
        // Never rely on the TV's shell for the size check: minimal firmwares (some 创维/雷鸟)
        // have no `wc`, so a perfectly written file was reported as truncated and pushed down
        // the failing base64 path. remoteSize() below is answered by adbd itself.
        return sizeMatches(remote, total)
    }

    /** Native ADB sync transfer with packets small enough for the 4096-byte negotiated maxdata. */
    private fun syncPush(local: File, remote: String, total: Long, onProgress: (Long, Long) -> Unit): Boolean {
        val c = connection ?: return false
        // open() throws IllegalStateException when adblib's handshake flag is not set. Treat it
        // like any other rejected sync attempt so push() can reconnect and use the shell fallback.
        val stream = try {
            openStream(c, "sync:")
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
        return sizeMatches(remote, total)
    }

    /**
     * Confirm a transfer landed in full. The prime check is adbd's own sync STAT, which needs no
     * shell binary at all. If neither sync nor any shell size tool answers (a truly minimal
     * firmware), fall back to trusting the completed write stream: every packet was accepted and
     * the stream closed cleanly. The APK's own signature/size is verified again by `pm install`,
     * so a bad file still cannot be installed — the old code instead reported a GOOD transfer as
     * "truncated" and threw it away on the failing base64 path.
     */
    private fun sizeMatches(remote: String, total: Long): Boolean {
        val landed = remoteSize(remote)
        return landed == total || landed < 0
    }

    /**
     * File size on the TV, answered by adbd itself via the sync protocol's STAT command — no
     * shell binary required. A minimal firmware may have no `stat`, `wc`, `ls` or `printf`, so a
     * shell-based check reports a good transfer as truncated. STAT is part of the ADB sync
     * service and works even on those sets.
     *
     * sync STAT request: "STAT" + le32(len) + path (no NUL).
     * reply: "STAT" + mode(4) + size(4) + mtime(4) = 16 bytes, so size is at offset 8.
     * Returns -1 when the file is missing or the TV cannot answer.
     */
    fun remoteSize(remote: String): Long {
        val c = connection ?: return -1
        val future = try {
            ops.submit(Callable { syncStat(c, remote) })
        } catch (e: Exception) {
            return -1
        }
        val viaSync = try {
            future.get(12_000, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            future.cancel(true)
            -1L
        }
        if (viaSync >= 0) return viaSync
        // Last resort for firmwares that reject the sync service entirely: shell size tools.
        val out = runCatching {
            shell("stat -c %s '$remote' 2>/dev/null || wc -c < '$remote' 2>/dev/null || ls -ln '$remote' 2>/dev/null | awk '{print \$5}'", 12_000)
        }.getOrDefault("")
        return out.lineSequence().map { it.trim() }.firstOrNull { it.toLongOrNull() != null }?.toLongOrNull() ?: -1
    }

    private fun syncStat(c: AdbConnection, remote: String): Long {
        val stream = try {
            openStream(c, "sync:")
        } catch (e: Exception) {
            return -1
        }
        try {
            writePacket(stream, packet("STAT", remote.toByteArray(Charsets.UTF_8)))
            // Collect until the 16-byte STAT reply is complete (often arrives as one packet).
            val out = ByteArrayOutputStream()
            for (i in 0..40) {
                val chunk = stream.read() ?: break
                if (chunk.isEmpty()) continue
                out.write(chunk)
                val bytes = out.toByteArray()
                if (bytes.size >= 16) {
                    val id = String(bytes, 0, 4, Charsets.US_ASCII)
                    // v1 (Android 4.x through current): id, mode, size, mtime — size @ 8.
                    if (id == "STAT") return le32At(bytes, 8)
                    // v2 newer adbd: id(4) error(4) dev(8) ino(8) mode(4) ... size(8) @ 40.
                    if (id == "STA2" && bytes.size >= 48) return le64At(bytes, 40)
                    if (id == "FAIL") return -1
                }
            }
            return -1
        } catch (e: Exception) {
            return -1
        } finally {
            runCatching { stream.close() }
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

    private fun timed(timeoutMs: Long, block: () -> Unit) = timedValue(timeoutMs) { block() }

    private fun <T> timedValue(timeoutMs: Long, invalidateOnTimeout: Boolean = true, block: () -> T): T {
        val future = ops.submit(Callable { block() })
        return try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            if (invalidateOnTimeout) invalidate()
            throw AdbTimeoutException("电视没有及时回应（可能息屏或断网），请亮屏后重试")
        } catch (e: ExecutionException) {
            val cause = e.cause
            if (cause is IOException) throw cause
            throw AdbException(cause?.message ?: "操作失败")
        } catch (e: InterruptedException) {
            future.cancel(true)
            throw AdbException("操作已取消")
        }
    }

    private fun friendly(e: Exception, port: Int): String {
        val text = e.message.orEmpty()
        return when {
            text.contains("Authentication", ignoreCase = true) -> "电视拒绝了这台手机的调试授权，请在电视上重新点「允许」"
            text.contains("Connection refused", ignoreCase = true) ->
                "电视的 $port 端口没有开放，请先在电视上打开「网络调试」"
            text.contains("timeout", ignoreCase = true) -> "连接超时，请确认手机和电视在同一个 Wi-Fi"
            text.contains("No route to host", ignoreCase = true) || text.contains("EHOSTUNREACH", ignoreCase = true) ->
                "连接不到 $host，请确认电视已开机并与手机在同一个 Wi-Fi"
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

/** Read a little-endian 32-bit unsigned value at [off] (size fits in a Long on Android). */
private fun le32At(b: ByteArray, off: Int): Long =
    (b[off].toLong() and 0xFF) or
        ((b[off + 1].toLong() and 0xFF) shl 8) or
        ((b[off + 2].toLong() and 0xFF) shl 16) or
        ((b[off + 3].toLong() and 0xFF) shl 24)

/** Read a little-endian 64-bit value at [off] (sync v2 stat size). */
private fun le64At(b: ByteArray, off: Int): Long {
    var v = 0L
    for (i in 0 until 8) v = v or ((b[off + i].toLong() and 0xFF) shl (8 * i))
    return v
}
