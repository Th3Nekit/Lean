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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.th3web.lean.core.engine.NekoBox
import com.th3web.lean.core.engine.TrafficAccumulator
import com.th3web.lean.data.model.Profile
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
) {
    private val job = SupervisorJob(parentScope.coroutineContext[Job])
    private val scope = CoroutineScope(Dispatchers.IO + job)
    private val closed = AtomicBoolean(false)
    private val selectionRevision = AtomicLong()
    private val accumulator = TrafficAccumulator(System.nanoTime())
    private val logTail = NativeLogTail(File(cacheDir, "neko.log"))
    private val stall = TunnelStallWatch()

    private val health = TunnelHealthCheck()
    private val nodes = profiles.map { profile ->
        OutboundNode(
            tag = "node-${profile.id}",
            type = profile.outbound.protocol,
            delayMs = null,
        )
    }

    fun start(profileId: String) {
        CoreManager.setGroups(
            if (nodes.size > 1) {
                listOf(
                    OutboundGroupState(
                        tag = if (profileId == CoreManager.AUTO_PROFILE_ID) "auto" else "proxy",
                        selected = if (profileId == CoreManager.AUTO_PROFILE_ID) nodes.firstOrNull()?.tag.orEmpty()
                        else "node-$profileId",
                        items = nodes,
                    ),
                )
            } else {
                emptyList()
            },
        )
        CoreManager.setRetestHook {
            if (isLive()) {
                scope.launch {
                    val revision = selectionRevision.get()
                    val measured = runCatching { box.urlTest(TEST_URL, TEST_TIMEOUT_MS) }
                        .getOrDefault(-1)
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
                }
                maybeProbeHealth()
                delay(if (LeanForeground.visible) STATUS_INTERVAL_MS else STATUS_IDLE_INTERVAL_MS)
            }
        }
        scope.launch {
            while (isActive && isLive()) {
                CoreManager.appendLogs(logTail.readNewLines())
                delay(if (LeanForeground.visible) LOG_INTERVAL_MS else LOG_IDLE_INTERVAL_MS)
            }
        }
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
        scope.launch {
            try {
                runProbe()
            } finally {
                probing.set(false)
            }
        }
    }

    private suspend fun runProbe() {
        if (!canProbeHealth()) return
        val revision = selectionRevision.get()
        val measured = withContext(Dispatchers.IO) {
            runCatching { box.urlTest(TEST_URL, TunnelHealthCheck.PROBE_TIMEOUT_MS) }
                .getOrDefault(-1)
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
        if (!canProbeHealth() || selectionRevision.get() != revision || survived == null) {
            health.reset()
            suspectSinceNanos = null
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
                    group.copy(selected = selected)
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
        job.cancel()
        withTimeoutOrNull(CLOSE_JOIN_TIMEOUT_MS) { job.join() }
        CoreManager.setGroups(emptyList())
        CoreManager.setTraffic(TrafficStats())
    }

    private fun isLive(): Boolean = !closed.get() && isCurrent(generation)

    private fun canProbeHealth(): Boolean = isLive() && healthCheckEnabled() && !corePaused()

    private companion object {
        const val STATUS_INTERVAL_MS = 1_000L
        const val LOG_INTERVAL_MS = 500L

        const val STATUS_IDLE_INTERVAL_MS = 10_000L
        const val LOG_IDLE_INTERVAL_MS = 8_000L
        const val TEST_TIMEOUT_MS = 10_000
        const val TEST_URL = "https://www.gstatic.com/generate_204"
        const val CLOSE_JOIN_TIMEOUT_MS = 300L
    }
}

internal class NativeLogTail(private val file: File) {
    private var offset = 0L

    fun readNewLines(): List<String> {
        if (!file.isFile) return emptyList()
        val length = file.length()
        if (length < offset) offset = 0
        if (length == offset) return emptyList()
        return runCatching {
            RandomAccessFile(file, "r").use { input ->
                input.seek(offset)
                val lines = buildList {
                    while (true) {
                        val line = input.readLine() ?: break
                        add(
                            CoreStatusLogSanitizer.sanitize(
                                line.toByteArray(Charsets.ISO_8859_1).toString(Charsets.UTF_8),
                            ),
                        )
                    }
                }
                offset = input.filePointer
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
                val start = (input.length() - MAX_FAILURE_TAIL_BYTES).coerceAtLeast(0)
                input.seek(start)
                if (start > 0) input.readLine()
                val lines = ArrayDeque<String>(maxLines)
                while (true) {
                    val line = input.readLine() ?: break
                    if (lines.size == maxLines) lines.removeFirst()
                    lines.addLast(
                        CoreStatusLogSanitizer.sanitize(
                            line.toByteArray(Charsets.ISO_8859_1).toString(Charsets.UTF_8),
                        ),
                    )
                }
                lines.toList()
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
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
        var result = line.take(MAX_LOG_LINE_LENGTH)
        result = authenticationHeader.replace(result) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}$REDACTED"
        }
        result = vpnShareUri.replace(result, REDACTED)
        result = uriUserInfo.replace(result) { match ->
            "${match.groupValues[1]}$REDACTED@"
        }
        return sensitiveAssignment.replace(result) { match ->
            "${match.groupValues[1]}$REDACTED"
        }
    }
}

private const val MAX_LOG_LINE_LENGTH = 4_096
