package com.th3web.lean.core.plugin

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.th3web.lean.core.CoreManager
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
        if (CoreManager.isActive) return null
        return gate.withPermit { runProbe(context, outbound, pingUrl, timeoutMs) }
    }

    private suspend fun runProbe(
        context: Context,
        outbound: Outbound.Vless,
        pingUrl: String,
        timeoutMs: Int,
    ): Int? = withContext(Dispatchers.IO) {
        val binary = NativePlugin.Xray.binary(context) ?: return@withContext null
        val port = PluginSession.freePort()
        val dir = File(context.cacheDir, PROBE_DIR).apply { mkdirs() }
        val configFile = File(dir, "xray-probe-$port.json")
        val config = runCatching { PluginConfig.forXrayProbe(outbound, port) }.getOrNull()
            ?: return@withContext null
        runCatching { configFile.writeText(config) }.getOrNull() ?: return@withContext null

        var process: Process? = null
        try {
            process = runCatching {
                ProcessBuilder(listOf(binary.absolutePath, "run", "-c", configFile.absolutePath))
                    .directory(dir)
                    .apply { environment()["XRAY_LOCATION_ASSET"] = dir.absolutePath }
                    .redirectErrorStream(true)
                    .start()
            }.getOrNull() ?: return@withContext null

            withTimeoutOrNull(READY_TIMEOUT_MS) {
                while (!runCatching { PluginSession.speaksSocks5(port) }.getOrDefault(false)) {
                    delay(READY_POLL_MS)
                }
            } ?: return@withContext null

            warmedRequest(pingUrl, port, timeoutMs)
        } finally {
            runCatching { process?.destroy() }
            runCatching { configFile.delete() }
        }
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
        }
    }

    private val gate = Semaphore(2)

    private const val PROBE_DIR = "plugins"
    private const val READY_TIMEOUT_MS = 4_000L
    private const val READY_POLL_MS = 100L
}
