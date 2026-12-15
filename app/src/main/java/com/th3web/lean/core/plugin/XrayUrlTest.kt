package com.th3web.lean.core.plugin

import android.content.Context
import android.os.Build
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.th3web.lean.LeanApp
import com.th3web.lean.core.CoreManager
import com.th3web.lean.core.LocalProxyAuth
import com.th3web.lean.core.VpnState
import com.th3web.lean.data.Settings
import com.th3web.lean.data.model.Outbound

internal object XrayUrlTest {
    suspend fun measure(
        context: Context,
        outbound: Outbound.Vless,
        pingUrl: String,
        timeoutMs: Int,
    ): Int? {
        if (pingUrl.isBlank()) return null
        if (!NativePlugin.Xray.isAvailable(context)) return null
        if (!awaitCoreIdle()) return null
        val active = CoreManager.isActive
        val canProtect = CoreManager.probeProtectSocket != null && CoreManager.probeResolve != null
        val bypassesWithoutProtect = CoreManager.tunnelProxy != null
        if (active && !canProtect && !bypassesWithoutProtect) return null
        return if (active) {
            tunnelGate.withPermit {
                gate.withPermit { runProbe(context, outbound, pingUrl, timeoutMs, useProtectedBridge = canProtect) }
            }
        } else {
            gate.withPermit { runProbe(context, outbound, pingUrl, timeoutMs, useProtectedBridge = false) }
        }
    }

    private fun coreBusy(): Boolean = CoreManager.state.value.let {
        it == VpnState.Connecting || it == VpnState.Stopping
    }

    private suspend fun awaitCoreIdle(): Boolean {
        if (!coreBusy()) return true
        return withTimeoutOrNull(CORE_BUSY_WAIT_MS) {
            while (coreBusy()) delay(CORE_BUSY_POLL_MS)
            true
        } ?: false
    }

    private suspend fun runProbe(
        context: Context,
        outbound: Outbound.Vless,
        pingUrl: String,
        timeoutMs: Int,
        useProtectedBridge: Boolean,
    ): Int? = withContext(Dispatchers.IO) {
        val binary = NativePlugin.Xray.binary(context) ?: return@withContext null
        val port = PluginSession.freePort()
        val dir = File(context.cacheDir, PROBE_DIR).apply { mkdirs() }
        val configFile = File(dir, "xray-probe-$port.json")
        val bridge = if (useProtectedBridge) {
            val protector = CoreManager.probeProtectSocket ?: return@withContext null
            val resolver = CoreManager.probeResolve ?: return@withContext null
            runCatching {
                ProtectedSocks5Bridge(
                    protectSocket = protector,
                    resolveHost = resolver,
                    connectTimeoutMs = timeoutMs.coerceAtLeast(MIN_BRIDGE_CONNECT_MS),
                )
            }.getOrNull() ?: return@withContext null
        } else {
            null
        }
        val settings = runCatching { LeanApp.instance.settings.state.value }.getOrElse { Settings() }
        val config = runCatching {
            if (bridge != null) {
                PluginConfig.forXray(outbound, port, PluginConfig.LOCALHOST, bridge.port, settings)
            } else {
                PluginConfig.forXrayProbe(outbound, port, settings)
            }
        }.getOrNull() ?: run {
            runCatching { bridge?.close() }
            return@withContext null
        }
        runCatching { configFile.writeText(config) }.getOrNull() ?: run {
            runCatching { bridge?.close() }
            return@withContext null
        }

        var process: Process? = null
        LocalProxyAuth.registerPort(port)
        try {
            process = runCatching {
                ProcessBuilder(listOf(binary.absolutePath, "run", "-c", configFile.absolutePath))
                    .directory(dir)
                    .apply {
                        environment()["XRAY_LOCATION_ASSET"] = dir.absolutePath
                        environment()["GOMEMLIMIT"] = "48MiB"
                        environment()["GOGC"] = "50"
                    }
                    .redirectErrorStream(true)
                    .start()
            }.getOrNull() ?: return@withContext null
            val started = process
            Thread(
                {
                    runCatching {
                        started.inputStream.use { input ->
                            val sink = ByteArray(1024)
                            while (input.read(sink) >= 0) Unit
                        }
                    }
                },
                "lean-xray-probe-drain",
            ).apply {
                isDaemon = true
                start()
            }

            val ready = withTimeoutOrNull(READY_TIMEOUT_MS) {
                while (true) {
                    if (runCatching { PluginSession.speaksSocks5(port) }.getOrDefault(false)) {
                        return@withTimeoutOrNull true
                    }
                    if (!isAlive(started)) return@withTimeoutOrNull false
                    delay(READY_POLL_MS)
                }
            }
            if (ready != true) return@withContext null

            warmedRequest(pingUrl, port, timeoutMs)
        } finally {
            LocalProxyAuth.unregisterPort(port)
            runCatching {
                process?.let { p ->
                    p.destroy()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        !p.waitFor(STOP_GRACE_MS, TimeUnit.MILLISECONDS)
                    ) {
                        p.destroyForcibly()
                    }
                }
            }
            runCatching { bridge?.close() }
            runCatching { configFile.delete() }
        }
    }

    private fun isAlive(process: Process): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            process.isAlive
        } else {
            runCatching { process.exitValue() }.isFailure
        }

    private fun warmedRequest(pingUrl: String, port: Int, timeoutMs: Int): Int {
        val warm = request(pingUrl, port, timeoutMs)
        if (warm < 0) return warm
        val measured = request(pingUrl, port, timeoutMs)
        return if (measured in 1 until warm) measured else warm
    }

    private fun request(pingUrl: String, port: Int, timeoutMs: Int): Int {
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(PluginConfig.LOCALHOST, port))
        val started = System.nanoTime()
        val connection = runCatching {
            (URL(pingUrl).openConnection(proxy) as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                requestMethod = "GET"
            }
        }.getOrNull() ?: return -1
        return try {
            val code = connection.responseCode
            val elapsed = ((System.nanoTime() - started) / 1_000_000).toInt()
            if (code == 204 || code == 200) {
                runCatching { connection.inputStream.use { it.readBytes() } }
                elapsed.coerceAtLeast(1)
            } else {
                runCatching { connection.errorStream?.use { it.readBytes() } }
                -1
            }
        } catch (_: Throwable) {
            -1
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private val gate = Semaphore(3)
    private val tunnelGate = Semaphore(2)

    private const val PROBE_DIR = "plugins"
    private const val CORE_BUSY_WAIT_MS = 5_000L
    private const val CORE_BUSY_POLL_MS = 150L
    private const val MIN_BRIDGE_CONNECT_MS = 3_000
    private const val READY_TIMEOUT_MS = 4_000L
    private const val READY_POLL_MS = 60L
    private const val STOP_GRACE_MS = 250L
}
