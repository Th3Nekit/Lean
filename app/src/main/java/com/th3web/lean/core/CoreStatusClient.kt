package com.th3web.lean.core

import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.th3web.lean.core.engine.NekoBox
import com.th3web.lean.core.engine.TrafficAccumulator
import com.th3web.lean.data.AutoPick
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.net.ConnectionChecker
import com.th3web.lean.ui.tr

class CoreStatusClient(
    parentScope: CoroutineScope,
    private val generation: Long,
    private val isCurrent: (Long) -> Boolean,
    private val box: NekoBox,
    profiles: List<Profile>,
    cacheDir: File,
    private val healthCheckEnabled: () -> Boolean = { false },
    private val corePaused: () -> Boolean = { false },
    private val requestRestart: () -> Unit = {},
    private val verifyTransfer: suspend () -> Boolean? = { null },
    private val onHealthy: () -> Unit = {},
    private val probeUrls: () -> List<String> = { ConnectionChecker.probeUrls(TEST_URL) },
    private val isAutoGroup: Boolean = false,
) {
    private val job = SupervisorJob(parentScope.coroutineContext[Job])
    private val scope = CoroutineScope(Dispatchers.IO + job)
    private val probeJob = SupervisorJob(parentScope.coroutineContext[Job])
    private val probeScope = CoroutineScope(Dispatchers.IO + probeJob)
    private val closed = AtomicBoolean(false)
    private val selectionRevision = AtomicLong()
    private val accumulator = TrafficAccumulator(System.nanoTime())
    private val logTail = NativeLogTail(File(cacheDir, "neko.log"), startAtEnd = true)
    private val stall = TunnelStallWatch()
    private val wakeChannel = Channel<Unit>(Channel.CONFLATED)

    private val health = TunnelHealthCheck()
    private val autoFirstTag = AutoPick.candidates(profiles).firstOrNull()?.let { "node-${it.id}" }.orEmpty()

    private val nodes = profiles.map { profile ->
        OutboundNode(
            tag = "node-${profile.id}",
            type = profile.outbound.protocol,
            delayMs = null,
            name = profile.name,
        )
    }

    fun start(profileId: String) {
        CoreManager.setGroups(
            when {
                (isAutoGroup || profileId == CoreManager.AUTO_PROFILE_ID) && nodes.isNotEmpty() -> listOf(
                    OutboundGroupState(
                        tag = "auto",
                        selected = autoFirstTag,
                        items = nodes,
                        confirmed = nodes.size == 1,
                    ),
                )
                nodes.size > 1 -> listOf(
                    OutboundGroupState(
                        tag = "proxy",
                        selected = "node-$profileId",
                        items = nodes,
                        confirmed = true,
                    ),
                )
                else -> emptyList()
            },
        )
        CoreManager.setRetestHook {
            if (isLive()) {
                probeScope.launch {
                    val revision = selectionRevision.get()
                    val measured = probeTunnelReachability(TEST_TIMEOUT_MS)
                    if (!isLive() || selectionRevision.get() != revision) return@launch
                    CoreManager.setGroups(
                        CoreManager.groups.value.map { group ->
                            group.copy(
                                items = group.items.map { node ->
                                    if (node.tag == group.selected) node.copy(delayMs = measured) else node
                                },
                            )
                        },
                    )
                }
            }
        }
        CoreManager.setClearNativeLogsHook {
            if (isLive()) scope.launch { runCatching { box.clearLogs() } }
        }
        scope.launch {
            while (isActive && isLive()) {
                val up = runCatching { box.queryStats("proxy", "uplink") }.getOrDefault(0)
                val down = runCatching { box.queryStats("proxy", "downlink") }.getOrDefault(0)
                if (!isActive || !isLive()) break
                val sample = accumulator.add(up, down, System.nanoTime())
                CoreManager.setTraffic(
                    TrafficStats(
                        uplink = sample.uplink,
                        downlink = sample.downlink,
                        uplinkTotal = sample.uplinkTotal,
                        downlinkTotal = sample.downlinkTotal,
                    ),
                )
                val stalled = stall.sample(
                    sample.uplinkTotal,
                    sample.downlinkTotal,
                    CoreManager.coreFailureCount(),
                    System.nanoTime(),
                )
                if (stalled) {
                    CoreManager.appendLog(
                        tr("⚠ туннель не отвечает — сбрасываю соединения и DNS"),
                    )
                    suspectSinceNanos = System.nanoTime()
                    runCatching { box.resetNetwork() }
                        .onFailure { error ->
                            CoreManager.appendLog(
                                tr("⚠ сброс не удался: %s")
                                    .format(error.message ?: error.javaClass.simpleName),
                            )
                        }
                }
                if (sample.downlinkTotal > lastDownlinkTotal) {
                    lastDownlinkTotal = sample.downlinkTotal
                    lastDownlinkAtNanos = System.nanoTime()
                    if (suspectSinceNanos != null || health.failures > 0) {
                        suspectSinceNanos = null
                        health.reset()
                        onHealthy()
                    }
                }
                maybeProbeHealth()
                trackLiveNode()
                val intervalMs = if (LeanForeground.visible) STATUS_INTERVAL_MS else STATUS_IDLE_INTERVAL_MS
                withTimeoutOrNull(intervalMs) { wakeChannel.receiveCatching() }
            }
        }
        scope.launch {
            while (isActive && isLive()) {
                CoreManager.appendLogs(logTail.readNewLines())
                delay(if (LeanForeground.visible) LOG_INTERVAL_MS else LOG_IDLE_INTERVAL_MS)
            }
        }
    }

    private var nodeStatsTick = 0

    internal fun trackLiveNode() {
        val currentGroups = CoreManager.groups.value
        val auto = currentGroups.firstOrNull { it.tag == "auto" } ?: return
        if (nodes.size < 2) return
        val cadence = if (auto.confirmed) NODE_STATS_EVERY else 1
        if (nodeStatsTick++ % cadence != 0) return
        var liveTag: String? = null
        var liveBytes = 0L
        nodes.forEach { node ->
            val moved = runCatching { box.queryStats(node.tag, "uplink") }.getOrDefault(0L) +
                runCatching { box.queryStats(node.tag, "downlink") }.getOrDefault(0L)
            if (moved > liveBytes) {
                liveBytes = moved
                liveTag = node.tag
            }
        }
        val tag = liveTag ?: return
        if (!isLive()) return
        val groups = CoreManager.groups.value
        val latest = groups.firstOrNull { it.tag == "auto" } ?: return
        if (latest.selected == tag && latest.confirmed) return
        if (latest.selected != tag) selectionRevision.incrementAndGet()
        CoreManager.setGroups(
            groups.map { group ->
                if (group.tag == "auto") group.copy(selected = tag, confirmed = true) else group
            },
        )
    }

    fun onForegroundResumed() {
        if (!isLive()) return
        wakeChannel.trySend(Unit)
        onWakeFromIdle(forceProbe = false)
    }

    fun onWakeFromIdle(forceProbe: Boolean = false) {
        if (!canProbeHealth()) return
        val now = System.nanoTime()
        val silentTooLong = now - lastDownlinkAtNanos >= WAKE_PROBE_SILENCE_MS * 1_000_000L
        if (!forceProbe && !silentTooLong && suspectSinceNanos == null) return
        if (!probing.compareAndSet(false, true)) return
        lastProbeAtNanos = now
        wakeChannel.trySend(Unit)
        probeScope.launch {
            try {
                runWakeProbe()
            } finally {
                probing.set(false)
            }
        }
    }

    internal suspend fun runWakeProbe() {
        if (!canProbeHealth()) return
        val revision = selectionRevision.get()
        val measured = withContext(Dispatchers.IO) {
            probeTunnelReachability(WAKE_PROBE_TIMEOUT_MS)
        }
        if (!canProbeHealth() || selectionRevision.get() != revision) return
        if (measured >= 0) {
            lastDownlinkAtNanos = System.nanoTime()
            suspectSinceNanos = null
            health.reset()
            onHealthy()
            return
        }
        CoreManager.appendLog(tr("⚠ после сна туннель не отвечает — сбрасываю соединения и DNS"))
        suspectSinceNanos = System.nanoTime()
        runCatching { box.resetNetwork() }
            .onFailure { error ->
                CoreManager.appendLog(
                    tr("⚠ сброс не удался: %s")
                        .format(error.message ?: error.javaClass.simpleName),
                )
            }
        if (health.onProbe(ok = false) == TunnelHealthCheck.Action.Restart) {
            CoreManager.appendLog(tr("↻ сброс не помог — перезапускаю подключение"))
            runCatching { requestRestart() }
        }
    }

    fun onNetworkHandover() {
        if (!isLive()) return
        health.reset()
        stall.reset()
        suspectSinceNanos = null
        nodeStatsTick = 0
        wakeChannel.trySend(Unit)
        if (nodes.size < 2) return
        val groups = CoreManager.groups.value
        val auto = groups.firstOrNull { it.tag == "auto" } ?: return
        if (!auto.confirmed) return
        CoreManager.setGroups(
            groups.map { group ->
                if (group.tag == "auto") group.copy(confirmed = false) else group
            },
        )
    }

    private var lastDownlinkTotal = 0L
    private var lastDownlinkAtNanos = System.nanoTime()
    private var lastProbeAtNanos = System.nanoTime()

    @Volatile private var suspectSinceNanos: Long? = null

    private val probing = AtomicBoolean(false)

    private fun maybeProbeHealth() {
        if (!healthCheckEnabled() || corePaused()) return
        if (!probing.compareAndSet(false, true)) return
        val now = System.nanoTime()
        val idleThresholdMs = if (LeanForeground.visible) {
            TunnelHealthCheck.IDLE_BEFORE_PROBE_MS
        } else {
            TunnelHealthCheck.IDLE_BEFORE_PROBE_IDLE_MS
        }
        if (!TunnelHealthCheck.probeDue(
                now, lastDownlinkAtNanos, lastProbeAtNanos, suspectSinceNanos, idleThresholdMs,
            )
        ) {
            probing.set(false)
            return
        }
        lastProbeAtNanos = now
        probeScope.launch {
            try {
                runProbe()
            } finally {
                probing.set(false)
            }
        }
    }

    private fun probeTunnelReachability(timeoutMs: Int): Int {
        val urls = probeUrls().take(MAX_HEALTH_PROBE_URLS)
        if (urls.isEmpty()) return runCatching { box.urlTest(TEST_URL, timeoutMs) }.getOrDefault(-1)
        for (url in urls) {
            val measured = runCatching { box.urlTest(url, timeoutMs) }.getOrDefault(-1)
            if (measured >= 0) return measured
        }
        return -1
    }

    internal suspend fun runProbe() {
        if (!canProbeHealth()) return
        val revision = selectionRevision.get()
        val measured = withContext(Dispatchers.IO) {
            probeTunnelReachability(TunnelHealthCheck.PROBE_TIMEOUT_MS)
        }
        if (!canProbeHealth() || selectionRevision.get() != revision) {
            health.reset()
            suspectSinceNanos = null
            return
        }
        val survived = if (measured < 0) false else try {
            verifyTransfer()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        }
        if (!canProbeHealth() || selectionRevision.get() != revision) {
            health.reset()
            suspectSinceNanos = null
            return
        }
        if (survived == null) {
            health.reset()
            suspectSinceNanos = null
            onHealthy()
            return
        }
        suspectSinceNanos = if (survived) null else System.nanoTime()
        if (survived) onHealthy()
        when (health.onProbe(ok = survived)) {
            TunnelHealthCheck.Action.None ->
                if (!survived) {
                    CoreManager.appendLog(
                        tr("⚠ проверка туннеля не прошла (%d подряд)").format(health.failures),
                    )
                }

            TunnelHealthCheck.Action.Reset -> {
                CoreManager.appendLog(
                    tr("⚠ туннель молчит на проверках — сбрасываю соединения и DNS"),
                )
                runCatching { box.resetNetwork() }
                    .onFailure { error ->
                        CoreManager.appendLog(
                            tr("⚠ сброс не удался: %s")
                                .format(error.message ?: error.javaClass.simpleName),
                        )
                    }
            }

            TunnelHealthCheck.Action.Restart -> {
                CoreManager.appendLog(tr("↻ сброс не помог — перезапускаю подключение"))
                runCatching { requestRestart() }
            }
        }
    }

    fun selectorChanged(tag: String, selected: String) {
        if (!isLive()) return
        selectionRevision.incrementAndGet()
        CoreManager.setGroups(
            CoreManager.groups.value.map { group ->
                if (group.tag == tag || group.tag == "auto" && tag == "proxy") {
                    group.copy(selected = selected, confirmed = true)
                } else {
                    group
                }
            },
        )
    }

    suspend fun close() {
        if (!closed.compareAndSet(false, true)) return
        CoreManager.setRetestHook(null)
        CoreManager.setClearNativeLogsHook(null)
        probeJob.cancel()
        job.cancel()
        wakeChannel.close()
        withTimeoutOrNull(CLOSE_JOIN_TIMEOUT_MS) { job.join() }
        CoreManager.setGroups(emptyList())
        CoreManager.setTraffic(TrafficStats())
    }

    private fun isLive(): Boolean = !closed.get() && isCurrent(generation)

    private fun canProbeHealth(): Boolean = isLive() && healthCheckEnabled() && !corePaused()

    private companion object {
        const val STATUS_INTERVAL_MS = 1_000L
        const val LOG_INTERVAL_MS = 500L
        const val NODE_STATS_EVERY = 5

        const val STATUS_IDLE_INTERVAL_MS = 10_000L
        const val LOG_IDLE_INTERVAL_MS = 8_000L
        const val TEST_TIMEOUT_MS = 10_000
        const val WAKE_PROBE_TIMEOUT_MS = 4_000
        const val WAKE_PROBE_SILENCE_MS = 30_000L
        const val TEST_URL = "https://www.gstatic.com/generate_204"
        const val MAX_HEALTH_PROBE_URLS = 2
        const val CLOSE_JOIN_TIMEOUT_MS = 300L
    }
}

internal class NativeLogTail(
    private val file: File,
    startAtEnd: Boolean = false,
) {
    private var offset = if (startAtEnd && file.isFile) file.length() else 0L

    fun readNewLines(): List<String> {
        if (!file.isFile) return emptyList()
        val length = file.length()
        if (length < offset) offset = 0L
        if (length == offset) return emptyList()
        return runCatching {
            RandomAccessFile(file, "r").use { input ->
                var start = offset
                var skippedPrefix = false
                if (length - start > MAX_INCREMENTAL_READ_BYTES) {
                    start = length - MAX_INCREMENTAL_READ_BYTES
                    skippedPrefix = true
                }
                input.seek(start)
                val toRead = (length - start).toInt().coerceAtLeast(0)
                if (toRead == 0) return@use emptyList()
                val bytes = ByteArray(toRead)
                var filled = 0
                while (filled < toRead) {
                    if (Thread.currentThread().isInterrupted) return@use emptyList()
                    val count = input.read(bytes, filled, toRead - filled)
                    if (count <= 0) break
                    filled += count
                }
                if (filled == 0) return@use emptyList()
                var pos = 0
                if (skippedPrefix) {
                    while (pos < filled && bytes[pos] != '\n'.code.toByte()) pos++
                    if (pos < filled) pos++
                }
                val lines = ArrayList<String>()
                var lineStart = pos
                var consumed = pos
                while (pos < filled) {
                    if (bytes[pos] == '\n'.code.toByte()) {
                        var lineEnd = pos
                        if (lineEnd > lineStart && bytes[lineEnd - 1] == '\r'.code.toByte()) lineEnd--
                        lines += CoreStatusLogSanitizer.sanitize(
                            String(bytes, lineStart, lineEnd - lineStart, Charsets.UTF_8),
                        )
                        pos++
                        lineStart = pos
                        consumed = pos
                    } else {
                        pos++
                    }
                }
                if (lineStart < filled) {
                    var lineEnd = filled
                    if (lineEnd > lineStart && bytes[lineEnd - 1] == '\r'.code.toByte()) lineEnd--
                    lines += CoreStatusLogSanitizer.sanitize(
                        String(bytes, lineStart, lineEnd - lineStart, Charsets.UTF_8),
                    )
                    consumed = filled
                }
                offset = start + consumed
                lines
            }
        }.getOrDefault(emptyList())
    }

    fun trimTo(maxBytes: Long, keepBytes: Long): Long {
        if (!file.isFile) return 0
        val before = file.length()
        if (before <= maxBytes) return 0
        return runCatching {
            val tail = RandomAccessFile(file, "r").use { input ->
                val start = (before - keepBytes).coerceAtLeast(0)
                input.seek(start)
                if (start > 0) input.readLine()
                val remaining = (before - input.filePointer).toInt().coerceAtLeast(0)
                ByteArray(remaining).also { input.readFully(it) }
            }
            file.writeBytes(tail)
            offset = file.length()
            before - file.length()
        }.getOrDefault(0)
    }

    fun readLastLines(maxLines: Int): List<String> {
        if (!file.isFile || maxLines <= 0) return emptyList()
        return runCatching {
            RandomAccessFile(file, "r").use { input ->
                val length = input.length()
                val start = (length - MAX_FAILURE_TAIL_BYTES).coerceAtLeast(0L)
                input.seek(start)
                val toRead = (length - start).toInt().coerceAtLeast(0)
                if (toRead == 0) return@use emptyList()
                val bytes = ByteArray(toRead)
                input.readFully(bytes)
                var pos = 0
                if (start > 0L) {
                    while (pos < toRead && bytes[pos] != '\n'.code.toByte()) pos++
                    if (pos < toRead) pos++
                }
                val lines = ArrayDeque<String>(maxLines)
                var lineStart = pos
                while (pos < toRead) {
                    if (bytes[pos] == '\n'.code.toByte()) {
                        var lineEnd = pos
                        if (lineEnd > lineStart && bytes[lineEnd - 1] == '\r'.code.toByte()) lineEnd--
                        if (lines.size == maxLines) lines.removeFirst()
                        lines.addLast(
                            CoreStatusLogSanitizer.sanitize(
                                String(bytes, lineStart, lineEnd - lineStart, Charsets.UTF_8),
                            ),
                        )
                        pos++
                        lineStart = pos
                    } else {
                        pos++
                    }
                }
                if (lineStart < toRead) {
                    var lineEnd = toRead
                    if (lineEnd > lineStart && bytes[lineEnd - 1] == '\r'.code.toByte()) lineEnd--
                    if (lines.size == maxLines) lines.removeFirst()
                    lines.addLast(
                        CoreStatusLogSanitizer.sanitize(
                            String(bytes, lineStart, lineEnd - lineStart, Charsets.UTF_8),
                        ),
                    )
                }
                lines.toList()
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val MAX_INCREMENTAL_READ_BYTES = 64L * 1024L
        const val MAX_FAILURE_TAIL_BYTES = 128L * 1024L
    }
}

internal object CoreStatusLogSanitizer {
    private const val REDACTED = "<redacted>"

    private val authenticationHeader = Regex(
        """(?i)\b(authorization|proxy-authorization|cookie|set-cookie)(\s*:\s*)[^\r\n]*""",
    )
    private val vpnShareUri = Regex(
        """(?i)\b(?:vless|vmess|trojan|ss|shadowsocks|hysteria2|hy2|wireguard|wg)://[^\s]+""",
    )
    private val uriUserInfo = Regex("""(?i)(\b[a-z][a-z0-9+.-]*://)[^/\s@]+@""")
    private val sensitiveAssignment = Regex(
        """(?i)(["']?\b(?:private[_ -]?key|pre[_ -]?shared[_ -]?key|preshared[_ -]?key|psk|password|passwd|token|access[_ -]?token|api[_ -]?key|secret|uuid)\b["']?\s*[=:]\s*)(?:"[^"]*"|'[^']*'|[^\s,;&]+)""",
    )

    fun sanitize(line: String): String {
        var result = if (line.length > MAX_LOG_LINE_LENGTH) line.substring(0, MAX_LOG_LINE_LENGTH) else line
        val sessionSecret = LocalProxyAuth.password
        if (sessionSecret.isNotEmpty() && result.contains(sessionSecret)) {
            result = result.replace(sessionSecret, REDACTED)
        }
        val hasColon = result.indexOf(':') >= 0
        val hasEquals = result.indexOf('=') >= 0
        if (hasColon && result.contains("://")) {
            result = vpnShareUri.replace(result, REDACTED)
            if (result.indexOf('@') >= 0) {
                result = uriUserInfo.replace(result) { match ->
                    "${match.groupValues[1]}$REDACTED@"
                }
            }
        }
        if (hasColon && (result.contains("auth", ignoreCase = true) || result.contains("cookie", ignoreCase = true))) {
            result = authenticationHeader.replace(result) { match ->
                "${match.groupValues[1]}${match.groupValues[2]}$REDACTED"
            }
        }
        if (hasColon || hasEquals) {
            result = sensitiveAssignment.replace(result) { match ->
                "${match.groupValues[1]}$REDACTED"
            }
        }
        return result
    }
}

private const val MAX_LOG_LINE_LENGTH = 4_096
