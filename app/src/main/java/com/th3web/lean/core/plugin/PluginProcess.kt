package com.th3web.lean.core.plugin

import android.content.Context
import android.os.Build
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.th3web.lean.core.CoreManager
import com.th3web.lean.core.CoreStatusLogSanitizer
import com.th3web.lean.ui.tr

internal class PluginProcess(
    private val context: Context,
    private val plugin: NativePlugin,
    private val configFile: File,
    private val arguments: List<String>,
    private val environment: Map<String, String>,
    private val workingDirectory: File,
    private val extraFiles: List<File> = emptyList(),
    private val onRestarted: () -> Unit = {},
) {
    @Volatile private var process: Process? = null
    private var supervisor: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var stopping = false

    private val lifecycle = Any()

    fun start() {
        val binary = plugin.binary(context)
            ?: error("${plugin.displayName}: нет бинарного файла для этого устройства")
        spawn(binary)
        supervisor = scope.launch {
            var backoffMs = RESTART_BACKOFF_MS
            while (isActive) {
                val current = process ?: break
                val startedAt = System.nanoTime()
                val code = withContext(Dispatchers.IO) { runCatching { current.waitFor() }.getOrNull() }
                if (stopping || !isActive) break
                val aliveMs = (System.nanoTime() - startedAt) / 1_000_000
                CoreManager.appendLog(
                    tr("⚠ %s: процесс завершился (код %d), перезапуск")
                        .format(plugin.displayName, code),
                )
                if (aliveMs >= HEALTHY_RUN_MS) backoffMs = RESTART_BACKOFF_MS
                delay(backoffMs)
                if (stopping || !isActive) break
                backoffMs = (backoffMs * 2).coerceAtMost(MAX_RESTART_BACKOFF_MS)
                runCatching { spawn(binary) }
                    .onSuccess {
                        delay(RESTART_SETTLE_MS)
                        if (!stopping && isActive) runCatching { onRestarted() }
                    }
                    .onFailure {
                        CoreManager.appendLog(
                            tr("✖ %s: перезапуск не удался: %s")
                                .format(plugin.displayName, it.message),
                        )
                        return@launch
                    }
            }
        }
    }

    private fun spawn(binary: File) {
        val builder = ProcessBuilder(listOf(binary.absolutePath) + arguments)
            .directory(workingDirectory)
            .redirectErrorStream(true)
        builder.environment().putAll(environment)
        val started = builder.start()
        val adopted = synchronized(lifecycle) {
            if (stopping) false else { process = started; true }
        }
        if (!adopted) {
            runCatching { started.destroy() }
            return
        }
        scope.launch {
            runCatching {
                var logged = 0
                var suppressed = 0
                started.inputStream.bufferedReader().forEachLine { line ->
                    if (line.isBlank()) return@forEachLine
                    when {
                        logged < MAX_LOGGED_LINES -> {
                            logged++
                            CoreManager.appendLog(
                                "[${plugin.displayName}] ${CoreStatusLogSanitizer.sanitize(line)}",
                            )
                        }
                        suppressed == 0 -> {
                            suppressed++
                            CoreManager.appendLog(
                                tr("[%s] …дальнейший вывод скрыт (слишком многословный)")
                                    .format(plugin.displayName),
                            )
                        }
                        else -> suppressed++
                    }
                }
            }
        }
    }

    fun stop() {
        supervisor?.cancel()
        val current = synchronized(lifecycle) {
            stopping = true
            process.also { process = null }
        }
        if (current != null) {
            runCatching {
                runCatching { current.outputStream.close() }
                runCatching { current.inputStream.close() }
                current.destroy()
                if (!awaitExit(current, STOP_GRACE_MS)) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        current.destroyForcibly()
                        awaitExit(current, STOP_GRACE_MS)
                    }
                }
            }
        }
        runCatching { configFile.delete() }
        extraFiles.forEach { file -> runCatching { file.delete() } }
        scope.cancel()
    }

    private fun awaitExit(process: Process, timeoutMs: Long): Boolean {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000
        while (System.nanoTime() < deadline) {
            val exited = runCatching { process.exitValue() }.isSuccess
            if (exited) return true
            Thread.sleep(EXIT_POLL_MS)
        }
        return runCatching { process.exitValue() }.isSuccess
    }

    private companion object {
        const val RESTART_BACKOFF_MS = 500L
        const val MAX_RESTART_BACKOFF_MS = 15_000L
        const val STOP_GRACE_MS = 300L
        const val EXIT_POLL_MS = 10L

        const val MAX_LOGGED_LINES = 60

        const val HEALTHY_RUN_MS = 60_000L
        const val RESTART_SETTLE_MS = 250L
    }
}
