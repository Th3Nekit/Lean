package com.th3web.lean.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import libcore.Libcore
import com.th3web.lean.LeanApp
import com.th3web.lean.core.engine.LibcoreNekoCore
import com.th3web.lean.core.engine.NekoBox
import com.th3web.lean.core.plugin.PluginSession
import com.th3web.lean.core.plugin.XrayUrlTest
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.net.ConnectionChecker
import com.th3web.lean.data.net.Http
import com.th3web.lean.data.net.LoadCheck
import com.th3web.lean.data.net.LoadReading
import com.th3web.lean.data.net.Pinger
import com.th3web.lean.data.net.TransferCheck
import com.th3web.lean.data.net.TransferVerdict
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

object UrlTestPinger {
    fun supports(outbound: Outbound): Boolean = Pinger.supportsUrlTest(outbound)

    suspend fun measure(outbound: Outbound, pingUrl: String, timeoutMs: Int): Int? {
        if (pingUrl.isBlank()) return null
        if (outbound is Outbound.Vless && PluginSession.needsXray(outbound)) {
            return XrayUrlTest.measure(LeanApp.instance, outbound, pingUrl, timeoutMs)
        }
        if (!supports(outbound)) return null
        if (!awaitCoreIdle()) return null
        return if (CoreManager.isActive) {
            tunnelGate.withPermit {
                concurrencyGate.withPermit { measureUnbounded(outbound, pingUrl, timeoutMs) }
            }
        } else {
            concurrencyGate.withPermit { measureUnbounded(outbound, pingUrl, timeoutMs) }
        }
    }

    private suspend fun measureUnbounded(outbound: Outbound, pingUrl: String, timeoutMs: Int): Int? =
        tracked { measureInstance(outbound, pingUrl, timeoutMs) }

    suspend fun transfer(outbound: Outbound, timeoutMs: Int = TRANSFER_TIMEOUT_MS): TransferVerdict {
        if (outbound is Outbound.Vless && PluginSession.needsXray(outbound)) return TransferVerdict.Unchecked
        if (!supports(outbound)) return TransferVerdict.Unchecked
        if (!awaitCoreIdle()) return TransferVerdict.Unchecked
        return if (CoreManager.isActive) {
            tunnelGate.withPermit {
                concurrencyGate.withPermit { tracked { transferInstance(outbound, timeoutMs) } }
            }
        } else {
            concurrencyGate.withPermit { tracked { transferInstance(outbound, timeoutMs) } }
        }
    }

    suspend fun load(outbound: Outbound, timeoutMs: Int = LOAD_PROBE_TIMEOUT_MS): LoadReading? {
        if (outbound is Outbound.Vless && PluginSession.needsXray(outbound)) return null
        if (!supports(outbound)) return null
        if (!awaitCoreIdle()) return null
        return loadGate.withPermit {
            if (CoreManager.isActive) {
                tunnelGate.withPermit {
                    concurrencyGate.withPermit { tracked { loadInstance(outbound, timeoutMs) } }
                }
            } else {
                concurrencyGate.withPermit { tracked { loadInstance(outbound, timeoutMs) } }
            }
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

    private suspend fun <T> tracked(block: suspend () -> T): T {
        inFlight.incrementAndGet()
        try {
            return block()
        } finally {
            if (inFlight.decrementAndGet() == 0) releaseProbeMemory()
        }
    }

    private fun releaseProbeMemory() {
        Thread({ runCatching { Libcore.forceGc() } }, "lean-probe-gc").apply {
            isDaemon = true
            start()
        }
    }

    private suspend fun measureInstance(outbound: Outbound, pingUrl: String, timeoutMs: Int): Int? {
        val app = LeanApp.instance
        val settings = app.settings.state.value
        val config = runCatching { SingBoxConfig.buildUrlTestJson(outbound, settings) }
            .getOrNull() ?: return null
        val box: NekoBox = runCatching { LibcoreNekoCore(app).newInstance(config) }.getOrNull() ?: return null
        return try {
            val started = awaitNative(START_TIMEOUT_MS) { box.start() }
            if (started == null || started.isFailure) return null
            val warm = awaitNative(timeoutMs + URL_TEST_SLACK_MS) { box.urlTest(pingUrl, timeoutMs) }
            val warmMs = warm?.getOrNull() ?: return null
            if (warmMs < 0) return warmMs
            val measured = awaitNative(timeoutMs + URL_TEST_SLACK_MS) {
                box.urlTest(pingUrl, timeoutMs)
            }?.getOrNull()
            if (measured != null && measured in 1 until warmMs) measured else warmMs
        } catch (e: Exception) {
            null
        } finally {
            awaitNative(CLOSE_TIMEOUT_MS) { box.close() }
        }
    }

    private suspend fun transferInstance(outbound: Outbound, timeoutMs: Int): TransferVerdict {
        val app = LeanApp.instance
        val port = runCatching { PluginSession.freePort() }.getOrNull() ?: return TransferVerdict.Unchecked
        val config = runCatching {
            SingBoxConfig.buildUrlTestJson(outbound, app.settings.state.value, socksPort = port)
        }.getOrNull() ?: return TransferVerdict.Unchecked
        val box: NekoBox = runCatching { LibcoreNekoCore(app).newInstance(config) }.getOrNull()
            ?: return TransferVerdict.Unchecked
        LocalProxyAuth.registerPort(port)
        return try {
            val started = awaitNative(START_TIMEOUT_MS) { box.start() }
            if (started == null || started.isFailure) return TransferVerdict.Unchecked
            awaitNative(timeoutMs + TRANSFER_SLACK_MS) { transferThrough(port, timeoutMs) }
                ?.getOrNull() ?: TransferVerdict.Failed
        } finally {
            LocalProxyAuth.unregisterPort(port)
            awaitNative(CLOSE_TIMEOUT_MS) { box.close() }
        }
    }

    private fun transferThrough(port: Int, timeoutMs: Int): TransferVerdict {
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(LOOPBACK, port))
        val started = System.nanoTime()
        val deadline = started + timeoutMs * 1_000_000L
        fun remainingMs(): Int =
            ((deadline - System.nanoTime()) / 1_000_000L).coerceIn(1L, timeoutMs.toLong()).toInt()
        fun open(url: String): HttpURLConnection =
            (URL(url).openConnection(proxy) as HttpURLConnection).apply {
                connectTimeout = remainingMs()
                readTimeout = remainingMs()
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("User-Agent", Http.userAgent)
            }

        var received = 0
        runCatching {
            val down = open(ConnectionChecker.stressUrl(TransferCheck.DOWNLOAD_BYTES))
            try {
                if (down.responseCode == 200) {
                    down.inputStream.use { input ->
                        val buf = ByteArray(16 * 1024)
                        while (received < TransferCheck.DOWNLOAD_BYTES && System.nanoTime() < deadline) {
                            val n = input.read(buf, 0, minOf(buf.size, TransferCheck.DOWNLOAD_BYTES - received))
                            if (n < 0) break
                            received += n
                        }
                    }
                }
            } finally {
                down.disconnect()
            }
        }
        TransferVerdict.ofDownload(received, TransferCheck.DOWNLOAD_BYTES)?.let { return it }

        val uploaded = runCatching {
            val up = open(ConnectionChecker.STRESS_UPLOAD_URL).apply {
                requestMethod = "POST"
                doOutput = true
                setFixedLengthStreamingMode(TransferCheck.UPLOAD_BYTES)
                setRequestProperty("Content-Type", "application/octet-stream")
            }
            try {
                up.outputStream.use { it.write(ByteArray(TransferCheck.UPLOAD_BYTES)) }
                up.responseCode in 200..299
            } finally {
                up.disconnect()
            }
        }.getOrDefault(false)
        if (!uploaded) return TransferVerdict.Failed
        return TransferVerdict.Passed(((System.nanoTime() - started) / 1_000_000L).toInt().coerceAtLeast(1))
    }

    private suspend fun loadInstance(outbound: Outbound, timeoutMs: Int): LoadReading? {
        val app = LeanApp.instance
        val port = runCatching { PluginSession.freePort() }.getOrNull() ?: return null
        val config = runCatching {
            SingBoxConfig.buildUrlTestJson(outbound, app.settings.state.value, socksPort = port)
        }.getOrNull() ?: return null
        val box: NekoBox = runCatching { LibcoreNekoCore(app).newInstance(config) }.getOrNull()
            ?: return null
        LocalProxyAuth.registerPort(port)
        return try {
            val started = awaitNative(START_TIMEOUT_MS) { box.start() }
            if (started == null || started.isFailure) return null
            awaitNative(LoadCheck.WINDOW_MS + timeoutMs + LOAD_SLACK_MS) {
                loadThrough(port, timeoutMs)
            }?.getOrNull()
        } finally {
            LocalProxyAuth.unregisterPort(port)
            awaitNative(CLOSE_TIMEOUT_MS) { box.close() }
        }
    }

    private fun loadThrough(port: Int, probeTimeoutMs: Int): LoadReading? {
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(LOOPBACK, port))
        fun open(url: String, timeoutMs: Int): HttpURLConnection =
            (URL(url).openConnection(proxy) as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("User-Agent", Http.userAgent)
            }

        fun probe(): Int? = runCatching {
            val probeStarted = System.nanoTime()
            val connection = open(ConnectionChecker.stressUrl(0), probeTimeoutMs)
            try {
                if (connection.responseCode !in 200..299) return@runCatching null
                ((System.nanoTime() - probeStarted) / 1_000_000L).toInt().coerceAtLeast(1)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()

        probe() ?: return null
        val idleMs = probe() ?: return null

        val moved = java.util.concurrent.atomic.AtomicLong(0)
        val rampBytes = java.util.concurrent.atomic.AtomicLong(-1)
        val rampAt = java.util.concurrent.atomic.AtomicLong(0)
        val startedAt = System.nanoTime()
        val deadline = startedAt + LoadCheck.WINDOW_MS * 1_000_000L
        fun running(): Boolean = System.nanoTime() < deadline && moved.get() < LoadCheck.MAX_BYTES

        val streams = (0 until LoadCheck.STREAMS).map { index ->
            Thread({
                while (running()) {
                    val carried = runCatching {
                        val connection = open(ConnectionChecker.stressUrl(LOAD_CHUNK_BYTES), probeTimeoutMs)
                        try {
                            if (connection.responseCode != 200) return@runCatching -1L
                            var sum = 0L
                            connection.inputStream.use { input ->
                                val buffer = ByteArray(64 * 1024)
                                while (running()) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    sum += read
                                    moved.addAndGet(read.toLong())
                                }
                            }
                            sum
                        } finally {
                            connection.disconnect()
                        }
                    }.getOrDefault(-1L)
                    if (carried <= 0L) break
                }
            }, "lean-load-$index").apply { isDaemon = true; start() }
        }

        val loaded = mutableListOf<Int>()
        while (System.nanoTime() < deadline) {
            Thread.sleep(PROBE_TICK_MS)
            if ((System.nanoTime() - startedAt) / 1_000_000L < LoadCheck.RAMP_MS) continue
            if (moved.get() <= 0L) continue
            if (rampBytes.get() < 0L) {
                rampBytes.set(moved.get())
                rampAt.set(System.nanoTime())
            }
            probe()?.let { loaded += it }
        }
        streams.forEach { runCatching { it.join(LOAD_JOIN_MS) } }

        val total = moved.get()
        if (total <= 0L) return null
        val mark = rampBytes.get().coerceAtLeast(0L)
        val since = rampAt.get().takeIf { it > 0L } ?: startedAt
        val median = loaded.sorted().takeIf { it.isNotEmpty() }?.let { it[it.size / 2] }
        return LoadReading(
            idleMs = idleMs,
            loadedMs = median ?: probeTimeoutMs,
            mbps = megabits(total - mark, System.nanoTime() - since),
            bytes = total,
            starved = median == null,
        )
    }

    private fun megabits(bytes: Long, nanos: Long): Double =
        if (bytes <= 0L || nanos <= 0L) 0.0 else bytes * 8_000.0 / nanos

    private const val CORE_BUSY_WAIT_MS = 8_000L
    private const val CORE_BUSY_POLL_MS = 150L

    private const val MAX_CONCURRENT = 5
    private val concurrencyGate = Semaphore(MAX_CONCURRENT)

    private const val MAX_CONCURRENT_WITH_TUNNEL = 2
    private val tunnelGate = Semaphore(MAX_CONCURRENT_WITH_TUNNEL)

    private val inFlight = java.util.concurrent.atomic.AtomicInteger(0)

    private const val START_TIMEOUT_MS = 10_000L
    private const val CLOSE_TIMEOUT_MS = 5_000L
    private const val URL_TEST_SLACK_MS = 2_000L
    private const val TRANSFER_TIMEOUT_MS = 12_000
    private const val TRANSFER_SLACK_MS = 3_000L

    private val loadGate = Semaphore(1)

    private const val LOAD_PROBE_TIMEOUT_MS = 3_000

    private const val LOAD_SLACK_MS = 4_000L

    private const val LOAD_CHUNK_BYTES = 8 * 1024 * 1024

    private const val PROBE_TICK_MS = 250L

    private const val LOAD_JOIN_MS = 1_500L
    private const val LOOPBACK = "127.0.0.1"

    private suspend fun <T> awaitNative(timeoutMs: Long, block: () -> T): Result<T>? {
        val done = CompletableDeferred<Result<T>>()
        Thread({ done.complete(runCatching(block)) }, "lean-urltest-probe").apply {
            isDaemon = true
            start()
        }
        return withTimeoutOrNull(timeoutMs) { done.await() }
    }
}
