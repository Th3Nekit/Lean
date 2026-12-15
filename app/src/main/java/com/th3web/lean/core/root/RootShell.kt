package com.th3web.lean.core.root

import android.os.Build
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

object RootShell {
    data class Result(val exitCode: Int, val output: String) {
        val ok: Boolean get() = exitCode == 0
    }

    private val CANDIDATES = listOf(
        "su",
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/debug_ramdisk/su",
        "/data/adb/ksu/bin/su",
        "/data/adb/ap/bin/su",
    )

    @Volatile private var resolved: String? = null

    fun available(timeoutMs: Long = GRANT_TIMEOUT_MS): Boolean =
        run("id -u", timeoutMs).let { it.ok && it.output.lines().any { line -> line.trim() == "0" } }

    fun run(script: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): Result {
        val binaries = resolved?.let { listOf(it) } ?: CANDIDATES
        var last = Result(-1, "su not found")
        for (binary in binaries) {
            if (binary.startsWith("/") && !File(binary).exists()) continue
            val result = runWith(binary, script, timeoutMs) ?: continue
            if (result.exitCode != EXEC_FAILED) {
                resolved = binary
                return result
            }
            last = result
        }
        return last
    }

    private fun runWith(binary: String, script: String, timeoutMs: Long): Result? {
        val process = runCatching {
            ProcessBuilder(binary).redirectErrorStream(true).start()
        }.getOrNull() ?: return null
        val output = StringBuilder()
        val reader = thread(name = "lean-su-out", isDaemon = true) {
            runCatching {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        synchronized(output) {
                            if (output.length < OUTPUT_LIMIT) output.appendLine(line)
                        }
                    }
                }
            }
        }
        runCatching {
            process.outputStream.bufferedWriter().use { writer ->
                writer.write(script)
                writer.write("\nexit \$?\n")
            }
        }
        val finished = awaitProcess(process, timeoutMs)
        if (!finished) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                process.destroyForcibly()
            } else {
                process.destroy()
            }
            reader.join(500)
            return Result(TIMED_OUT, synchronized(output) { output.toString() } + "timeout")
        }
        reader.join(1_000)
        return Result(process.exitValue(), synchronized(output) { output.toString() })
    }

    private fun awaitProcess(process: Process, timeoutMs: Long): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return runCatching { process.waitFor(timeoutMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        }
        val waiter = thread(name = "lean-su-wait", isDaemon = true) {
            runCatching { process.waitFor() }
        }
        runCatching { waiter.join(timeoutMs) }
        return !waiter.isAlive
    }

    private const val EXEC_FAILED = 127
    private const val TIMED_OUT = -2
    private const val OUTPUT_LIMIT = 16_384
    const val DEFAULT_TIMEOUT_MS = 15_000L

    const val GRANT_TIMEOUT_MS = 30_000L
}
