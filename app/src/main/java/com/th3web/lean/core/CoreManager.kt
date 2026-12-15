package com.th3web.lean.core

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.th3web.lean.LeanApp
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import com.th3web.lean.ui.tr

object CoreManager {
    const val AUTO_PROFILE_ID = "__auto__"

    private val _state = MutableStateFlow<VpnState>(VpnState.Disconnected)
    val state: StateFlow<VpnState> = _state.asStateFlow()

    private val _traffic = MutableStateFlow(TrafficStats())
    val traffic: StateFlow<TrafficStats> = _traffic.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val logIo = Executors.newSingleThreadExecutor { r ->
        Thread(r, "lean-log-io").apply { isDaemon = true }
    }

    @Volatile private var historyLoaded = false

    @Volatile private var clearGeneration = 0

    private val logFile: File?
        get() = runCatching { File(LeanApp.instance.filesDir, LOG_FILE_NAME) }.getOrNull()

    private val logFileBackup: File?
        get() = runCatching { File(LeanApp.instance.filesDir, LOG_FILE_NAME + ".1") }.getOrNull()

    private fun ensureHistoryLoaded() {
        if (historyLoaded) return
        synchronized(this) {
            if (historyLoaded) return
            historyLoaded = true
        }
        val generation = clearGeneration
        logIo.execute {
            runCatching {
                val lines = ArrayList<String>()
                logFileBackup?.takeIf { it.exists() }?.let { lines += it.readLines() }
                logFile?.takeIf { it.exists() }?.let { lines += it.readLines() }
                if (lines.isNotEmpty() && generation == clearGeneration) {
                    val tail = lines.takeLast(MAX_LOG_LINES)
                    _logs.update { (tail + it).takeLast(MAX_LOG_LINES) }
                }
            }
        }
    }

    private fun persistLines(lines: List<String>) {
        if (lines.isEmpty()) return
        val block = lines.joinToString(separator = "\n", postfix = "\n")
        logIo.execute {
            runCatching {
                val file = logFile ?: return@execute
                if (file.exists() && file.length() > MAX_LOG_FILE_BYTES) {
                    val rotated = logFileBackup?.let { backup ->
                        runCatching { backup.delete() }
                        file.renameTo(backup)
                    } ?: false
                    if (!rotated) runCatching { file.writeText("") }
                }
                file.appendText(block)
            }
        }
    }

    private val _groups = MutableStateFlow<List<OutboundGroupState>>(emptyList())
    val groups: StateFlow<List<OutboundGroupState>> = _groups.asStateFlow()

    val isActive: Boolean
        get() = state.value.let { it is VpnState.Connected || it is VpnState.Connecting }

    internal fun setState(value: VpnState) { _state.value = value }
    internal fun setTraffic(value: TrafficStats) { _traffic.value = value }

    private val _connectedSince = MutableStateFlow(0L)
    val connectedSince: StateFlow<Long> = _connectedSince.asStateFlow()

    internal fun setConnectedSince(millis: Long) { _connectedSince.value = millis }
    private val _groupsAtMs = MutableStateFlow(0L)
    val groupsAtMs: StateFlow<Long> = _groupsAtMs.asStateFlow()

    internal fun setGroups(value: List<OutboundGroupState>) {
        _groups.value = value
        if (value.any { g -> g.items.any { it.delayMs != null } }) {
            _groupsAtMs.value = System.currentTimeMillis()
        }
    }

    @Volatile private var protectHook: ((java.io.FileDescriptor) -> Unit)? = null
    @Volatile private var resolveHook: ((String) -> java.net.InetAddress)? = null
    @Volatile private var protectSocketHook: ((java.net.Socket) -> Boolean)? = null
    val probeProtect: ((java.io.FileDescriptor) -> Unit)? get() = protectHook
    val probeResolve: ((String) -> java.net.InetAddress)? get() = resolveHook
    val probeProtectSocket: ((java.net.Socket) -> Boolean)? get() = protectSocketHook
    internal fun setProtectHook(
        hook: ((java.io.FileDescriptor) -> Unit)?,
        resolver: ((String) -> java.net.InetAddress)? = null,
        socketProtector: ((java.net.Socket) -> Boolean)? = null,
    ) {
        protectHook = hook
        resolveHook = resolver
        protectSocketHook = socketProtector
    }

    @Volatile var tunnelProxy: java.net.Proxy? = null
        private set

    internal fun setTunnelProxy(proxy: java.net.Proxy?) { tunnelProxy = proxy }

    fun openThroughTunnel(url: java.net.URL): java.net.URLConnection =
        tunnelProxy?.let { url.openConnection(it) } ?: url.openConnection()

    internal fun tunnelConnectionFactory(context: android.content.Context): (java.net.URL) -> java.net.HttpURLConnection {
        tunnelProxy?.let { proxy ->
            return { url -> url.openConnection(proxy) as java.net.HttpURLConnection }
        }
        val manager = context.getSystemService(android.net.ConnectivityManager::class.java)
        val network = manager?.let { connectivity ->
            connectivity.allNetworks.firstOrNull { network ->
                connectivity.getNetworkCapabilities(network)
                    ?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == true
            }
        }
        return { url ->
            val vpn = network ?: throw java.io.IOException("VPN network unavailable")
            vpn.openConnection(url) as java.net.HttpURLConnection
        }
    }

    @Volatile private var retestHook: (() -> Unit)? = null
    internal fun setRetestHook(hook: (() -> Unit)?) { retestHook = hook }
    fun retestAuto() { retestHook?.invoke() }
    val canRetest: Boolean get() = retestHook != null
    @Volatile private var clearNativeLogsHook: (() -> Unit)? = null
    internal fun setClearNativeLogsHook(hook: (() -> Unit)?) { clearNativeLogsHook = hook }
    internal fun appendLog(line: String) {
        synchronized(ownLines) {
            ownLines += line
            if (ownLines.size > MAX_OWN_LOG_LINES) {
                ownLines.subList(0, ownLines.size - MAX_OWN_LOG_LINES).clear()
            }
        }
        appendLogs(listOf(line))
    }

    internal fun ownLog(): List<String> = synchronized(ownLines) { ownLines.toList() }

    private val ownLines = mutableListOf<String>()

    internal fun coreFailureCount(): Long = coreFailures.get()

    private val coreFailures = AtomicLong(0)

    private val failureReasons = listOf(
        "no recent network activity",
        "operation was canceled",
        "context deadline exceeded",
        "i/o timeout",
        "unexpected eof",
        "connection reset",
        "broken pipe",
        "status 502",
        "status 503",
        "status 504",
        "failed to dial",
    )

    private fun countFailures(lines: List<String>) {
        var found = 0L
        for (line in lines) {
            if (failureReasons.any { line.contains(it, ignoreCase = true) }) found++
        }
        if (found > 0) coreFailures.addAndGet(found)
    }

    internal fun appendLogs(lines: List<String>) {
        if (lines.isEmpty()) return
        countFailures(lines)
        ensureHistoryLoaded()
        val batch = if (lines.size > MAX_LOG_LINES) lines.takeLast(MAX_LOG_LINES) else lines
        _logs.update { (it + batch).takeLast(MAX_LOG_LINES) }
        persistLines(batch)
    }
    fun clearLogs() {
        runCatching { clearNativeLogsHook?.invoke() }
        clearGeneration++
        _logs.value = emptyList()
        historyLoaded = true
        logIo.execute {
            _logs.value = emptyList()
            runCatching { logFile?.delete() }
            runCatching { logFileBackup?.delete() }
        }
    }

    fun connect(context: Context, profileId: String, restart: Boolean = false) {
        val intent = Intent(context, LeanVpnService::class.java).apply {
            action = LeanVpnService.ACTION_START
            putExtra(LeanVpnService.EXTRA_PROFILE_ID, profileId)
            putExtra(LeanVpnService.EXTRA_RESTART, restart)
        }
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            appendLog(tr("✖ запуск из фона запрещён системой: %s").format(e.message ?: e.javaClass.simpleName))
            setState(VpnState.Error("background start not allowed"))
        }
    }

    fun disconnect(context: Context) {
        val intent = Intent(context, LeanVpnService::class.java).apply {
            action = LeanVpnService.ACTION_STOP
        }
        try {
            context.startService(intent)
        } catch (e: Exception) {
            appendLog(tr("✖ остановка сервиса отклонена системой: %s").format(e.message ?: e.javaClass.simpleName))
        }
    }

    private const val MAX_LOG_LINES = 500
    private const val MAX_OWN_LOG_LINES = 120

    private const val LOG_FILE_NAME = "core.log"

    private const val MAX_LOG_FILE_BYTES = 256L * 1024L

    init {
        ensureHistoryLoaded()
    }
}
