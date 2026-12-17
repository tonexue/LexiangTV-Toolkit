package com.lexiang.tv.tool.core

import android.util.Base64
import java.io.File

/**
 * File transfer to the TV without adblib's sync stream.
 *
 * adblib's AdbStream gates every WRITE on an ADB-layer OKAY packet and only re-arms when that
 * packet arrives. Several TV firmwares answer the sync service with their own OKAY payload
 * instead, so the flag never resets and an `adb push`-style transfer stalls at 0 bytes (the
 * failure seen on the VIDDA set). Sending the bytes through ordinary shell commands sidesteps
 * that flow control entirely: each command rides in a fresh ADB OPEN packet, which adblib writes
 * once and never waits on.
 *
 * Decoding is the other half. Old firmware (Android 4.x, e.g. the VIDDA at 192.168.1.11) has no
 * `base64` binary at all, so a hard-coded `base64 -d` pipe fails on every chunk even though the
 * transport is healthy. We probe decoders once, in order, and finish with a pure-shell `printf`
 * writer that needs no external tool whatsoever.
 */
internal object AdbSync {

    private data class Decoder(
        val name: String,
        val chunk: Int,
        val probe: String,
        val write: (payload: String, redirect: String, remote: String) -> String,
        val encode: (ByteArray) -> String,
    )

    // adblib 1.3 hard-codes CONNECT_MAXDATA = 4096 and the shell wrapper adds ~50 bytes.
    // 900 raw bytes -> 3600 chars of \xHH or \ooo; the 0-prefixed octal form needs 5 chars/byte.
    private val printfChunk = 900
    private val printfChunk0 = 700
    // Base64 is the compact fallback (~1.33 chars/byte), so a larger chunk means far fewer
    // shell round-trips: 2600 raw -> ~3468 chars + wrapper + marker < 4072 bytes maxdata.
    private val base64Chunk = 2600

    private fun hex(n: Int): Char = "0123456789abcdef"[n and 0xF]
    private fun oct(n: Int): Char = ('0'.code + (n and 7)).toChar()

    private val decoders = listOf(
        Decoder(
            name = "base64",
            chunk = base64Chunk,
            probe = "printf '%s' 'TFhPSw==' | base64 -d 2>/dev/null",
            write = { p, r, f -> "printf '%s' '$p' | base64 -d $r '$f' 2>&1" },
            encode = { Base64.encodeToString(it, Base64.NO_WRAP) },
        ),
        Decoder(
            name = "busybox base64",
            chunk = base64Chunk,
            probe = "printf '%s' 'TFhPSw==' | busybox base64 -d 2>/dev/null",
            write = { p, r, f -> "printf '%s' '$p' | busybox base64 -d $r '$f' 2>&1" },
            encode = { Base64.encodeToString(it, Base64.NO_WRAP) },
        ),
        Decoder(
            name = "toybox base64",
            chunk = base64Chunk,
            probe = "printf '%s' 'TFhPSw==' | toybox base64 -d 2>/dev/null",
            write = { p, r, f -> "printf '%s' '$p' | toybox base64 -d $r '$f' 2>&1" },
            encode = { Base64.encodeToString(it, Base64.NO_WRAP) },
        ),
        // mksh (Android's /system/bin/sh) and busybox ash both understand \xHH.
        Decoder(
            name = "printf hex",
            chunk = printfChunk,
            probe = "printf '\\x4c\\x58\\x4f\\x4b' 2>/dev/null",
            write = { p, r, f -> "printf '$p' $r '$f' 2>&1" },
            encode = { bytes ->
                buildString(bytes.size * 4) {
                    for (b in bytes) {
                        val v = b.toInt() and 0xFF
                        append('\\').append('x').append(hex(v shr 4)).append(hex(v and 0x0F))
                    }
                }
            },
        ),
        // POSIX printf octal, up to three digits.
        Decoder(
            name = "printf octal",
            chunk = printfChunk,
            probe = "printf '\\114\\130\\117\\113' 2>/dev/null",
            write = { p, r, f -> "printf '$p' $r '$f' 2>&1" },
            encode = { bytes ->
                buildString(bytes.size * 4) {
                    for (b in bytes) {
                        val v = b.toInt() and 0xFF
                        append('\\').append(oct(v shr 6)).append(oct((v shr 3) and 7)).append(oct(v and 7))
                    }
                }
            },
        ),
        Decoder(
            name = "printf octal (0-prefixed)",
            chunk = printfChunk0,
            probe = "printf '\\0114\\0130\\0117\\0113' 2>/dev/null",
            write = { p, r, f -> "printf '$p' $r '$f' 2>&1" },
            encode = { bytes ->
                buildString(bytes.size * 5) {
                    for (b in bytes) {
                        val v = b.toInt() and 0xFF
                        append('\\').append('0').append(oct(v shr 6)).append(oct((v shr 3) and 7)).append(oct(v and 7))
                    }
                }
            },
        ),
    )

    /** First decoder that can write four known bytes and print them back. */
    private fun pick(client: AdbClient): Decoder {
        val tried = mutableListOf<String>()
        for (decoder in decoders) {
            val answer = runCatching { client.shell(decoder.probe, 10_000) }.getOrNull().orEmpty()
            if (answer.contains("LXOK")) return decoder
            tried += decoder.name
        }
        throw AdbException("电视的 shell 写不了文件（已试：${tried.joinToString("、")}）")
    }

    /** Streams a local file to [remote] using the best decoder this firmware actually has. */
    fun pushViaShell(
        client: AdbClient,
        local: File,
        remote: String,
        onProgress: (sent: Long, total: Long) -> Unit = { _, _ -> },
    ) {
        val total = local.length()
        val decoder = pick(client)
        val buffer = ByteArray(decoder.chunk)
        var sent = 0L
        var first = true
        client.shell(
            "rm -f '$remote' 2>/dev/null; mkdir -p '${remote.substringBeforeLast('/')}' 2>/dev/null; echo ok",
            15_000,
        )
        try {
            local.inputStream().use { input ->
                while (true) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    val payload = decoder.encode(buffer.copyOf(n))
                    val redirect = if (first) ">" else ">>"
                    val out = client.shell(decoder.write(payload, redirect, remote), 30_000)
                    if (out.contains("not found", ignoreCase = true) ||
                        out.contains("syntax error", ignoreCase = true)
                    ) {
                        throw AdbException("电视的 ${decoder.name} 写文件失败：$out")
                    }
                    first = false
                    sent += n
                    onProgress(sent, total)
                }
            }
        } catch (e: AdbException) {
            throw e
        } catch (e: Exception) {
            throw AdbException("传输中断：${e.message}")
        }
    }
}
