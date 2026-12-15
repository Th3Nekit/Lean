package com.th3web.lean.core.plugin

import android.content.Context
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import com.th3web.lean.core.CoreManager
import com.th3web.lean.data.Settings
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.parse.ShareLinks
import com.th3web.lean.ui.tr

internal data class PluginFailure(val profileId: String, val reason: String)

internal data class PluginBinding(
    val profileId: String,
    val plugin: NativePlugin,
    val localPort: Int,
    val mappingPort: Int,
    val serverHost: String,
    val serverPort: Int,
)

internal class PluginSession(
    private val context: Context,
    private val readyTimeoutMs: Long? = null,
    private val onPluginRestarted: () -> Unit = {},
) {
    private val processes = linkedMapOf<String, PluginProcess>()
    @Volatile private var uncleanStop = false

    fun plan(profiles: List<Pair<String, Outbound>>): List<PluginBinding> {
        val wanted = profiles.filter { (_, outbound) -> isPluginOutbound(outbound) }
        if (wanted.isEmpty()) return emptyList()
        if (orphansSwept.compareAndSet(false, true) || uncleanStop) {
            uncleanStop = false
            NativePlugin.killOrphans()
        }
        return wanted.map { (id, outbound) ->
            PluginBinding(
                profileId = id,
                plugin = requireNotNull(pluginFor(outbound)),
                localPort = freePort(),
                mappingPort = freePort(),
                serverHost = outbound.server,
                serverPort = outbound.serverPort,
            )
        }
    }

    fun spawn(binding: PluginBinding, outbound: Outbound, settings: Settings = Settings()): String? {
        if (!binding.plugin.isAvailable(context)) {
            return "${binding.plugin.displayName} недоступен на этом устройстве (нет сборки для этой архитектуры)"
        }
        val dir = File(context.cacheDir, PLUGIN_DIR).apply { mkdirs() }
        val config = when (outbound) {
            is Outbound.Mieru -> PluginConfig.forMieru(
                outbound, binding.localPort, PluginConfig.LOCALHOST, binding.mappingPort,
            )
            is Outbound.Naive -> PluginConfig.forNaive(
                outbound, binding.localPort, PluginConfig.LOCALHOST, binding.mappingPort,
            )
            is Outbound.Olcrtc -> PluginConfig.forOlcrtc(
                outbound, binding.localPort, PluginConfig.LOCALHOST, binding.mappingPort,
                dataDir = File(dir, OLCRTC_DATA_DIR).apply { mkdirs() }.absolutePath,
            )
            is Outbound.Vless -> PluginConfig.forXray(
                outbound, binding.localPort, PluginConfig.LOCALHOST, binding.mappingPort, settings,
            )
            else -> error("${outbound.protocol} does not run as a plugin")
        }
        val extension = if (outbound is Outbound.Olcrtc) "yaml" else "json"
        val configFile = File(dir, "${binding.plugin.name.lowercase()}-${binding.profileId}.$extension")
        configFile.writeText(config)

        val environment = mutableMapOf<String, String>()
        val arguments = mutableListOf<String>()
        val extraFiles = mutableListOf<File>()
        when (outbound) {
            is Outbound.Mieru -> {
                environment["MIERU_CONFIG_JSON_FILE"] = configFile.absolutePath
                environment["MIERU_PROTECT_PATH"] = PROTECT_SOCKET
                arguments += "run"
            }
            is Outbound.Olcrtc -> {
                arguments += configFile.absolutePath
            }
            is Outbound.Vless -> {
                environment["XRAY_LOCATION_ASSET"] = dir.absolutePath
                environment["GOMEMLIMIT"] = XRAY_MEM_LIMIT_SINGLE
                environment["GOGC"] = XRAY_GOGC
                arguments += "run"
                arguments += "-c"
                arguments += configFile.absolutePath
            }
            is Outbound.Naive -> {
                if (outbound.certificates.isNotBlank()) {
                    val certFile = File(dir, "naive-${binding.profileId}.crt")
                    certFile.writeText(outbound.certificates)
                    extraFiles += certFile
                    environment["SSL_CERT_FILE"] = certFile.absolutePath
                }
                arguments += configFile.absolutePath
            }
            else -> Unit
        }

        val process = launch(binding.plugin, configFile, arguments, environment, extraFiles)
            .getOrElse { error ->
                runCatching { configFile.delete() }
                extraFiles.forEach { file -> runCatching { file.delete() } }
                return error.message ?: error.javaClass.simpleName
            }
        processes[binding.profileId] = process
        CoreManager.appendLog(
            "▶ ${binding.plugin.displayName}: socks 127.0.0.1:${binding.localPort} → ${binding.serverHost}:${binding.serverPort}",
        )
        return null
    }

    fun spawnAll(
        entries: List<Pair<PluginBinding, Outbound>>,
        settings: Settings = Settings(),
    ): List<PluginFailure> {
        val xray = entries.mapNotNull { (binding, outbound) ->
            (outbound as? Outbound.Vless)?.takeIf { binding.plugin == NativePlugin.Xray }?.let { binding to it }
        }
        val shared = if (xray.size > 1) xray.map { it.first.profileId }.toSet() else emptySet()
        val failures = mutableListOf<PluginFailure>()
        entries.filter { it.first.profileId !in shared }.forEach { (binding, outbound) ->
            spawn(binding, outbound, settings)?.let { failures += PluginFailure(binding.profileId, it) }
        }
        if (shared.isNotEmpty()) {
            val groupError = spawnXrayGroup(xray, settings)
            if (groupError != null) {
                CoreManager.appendLog(
                    tr("⚠ %s: общий процесс не запустился (%s) — запускаю серверы по отдельности")
                        .format(NativePlugin.Xray.displayName, groupError),
                )
                xray.forEach { (binding, outbound) ->
                    spawn(binding, outbound, settings)?.let { failures += PluginFailure(binding.profileId, it) }
                }
            }
        }
        return failures
    }

    fun startAll(
        entries: List<Pair<PluginBinding, Outbound>>,
        settings: Settings = Settings(),
        isCancelled: () -> Boolean = { false },
    ): List<PluginFailure> {
        if (entries.isEmpty()) return emptyList()
        val xray = entries.mapNotNull { (binding, outbound) ->
            (outbound as? Outbound.Vless)?.takeIf { binding.plugin == NativePlugin.Xray }?.let { binding to it }
        }
        val sharedIds = if (xray.size > 1) xray.map { it.first.profileId }.toSet() else emptySet()
        val failures = mutableListOf<PluginFailure>()
        val spawnedOther = mutableListOf<PluginBinding>()
        entries.filter { it.first.profileId !in sharedIds }.forEach { (binding, outbound) ->
            val err = spawn(binding, outbound, settings)
            if (err != null) failures += PluginFailure(binding.profileId, err) else spawnedOther += binding
        }
        var sharedAttempted = false
        val spawnedIndividualXray = mutableListOf<PluginBinding>()
        if (sharedIds.isNotEmpty()) {
            val groupError = spawnXrayGroup(xray, settings)
            if (groupError == null) {
                sharedAttempted = true
            } else {
                CoreManager.appendLog(
                    tr("⚠ %s: общий процесс не запустился (%s) — запускаю серверы по отдельности")
                        .format(NativePlugin.Xray.displayName, groupError),
                )
                xray.forEach { (binding, outbound) ->
                    val err = spawn(binding, outbound, settings)
                    if (err != null) failures += PluginFailure(binding.profileId, err) else spawnedIndividualXray += binding
                }
            }
        }
        val initialReadyTargets = spawnedOther + spawnedIndividualXray +
            if (sharedAttempted) xray.map { it.first } else emptyList()
        val readyFailures = awaitAllReady(initialReadyTargets, isCancelled)
        if (isCancelled()) return emptyList()
        if (!sharedAttempted) {
            failures += readyFailures
            return failures
        }
        val sharedFailures = readyFailures.filter { it.profileId in sharedIds }
        val otherFailures = readyFailures.filterNot { it.profileId in sharedIds }
        failures += otherFailures
        if (sharedFailures.size == sharedIds.size) {
            CoreManager.appendLog(
                tr("⚠ %s: общий процесс не открыл порты — запускаю серверы по отдельности")
                    .format(NativePlugin.Xray.displayName),
            )
            val retryBindings = mutableListOf<PluginBinding>()
            xray.forEach { (binding, outbound) ->
                val err = spawn(binding, outbound, settings)
                if (err != null) failures += PluginFailure(binding.profileId, err) else retryBindings += binding
            }
            failures += awaitAllReady(retryBindings, isCancelled)
        } else {
            failures += sharedFailures
        }
        return failures
    }

    private fun spawnXrayGroup(
        group: List<Pair<PluginBinding, Outbound.Vless>>,
        settings: Settings = Settings(),
    ): String? {
        val plugin = NativePlugin.Xray
        if (!plugin.isAvailable(context)) {
            return "${plugin.displayName} недоступен на этом устройстве (нет сборки для этой архитектуры)"
        }
        val dir = File(context.cacheDir, PLUGIN_DIR).apply { mkdirs() }
        val configFile = File(dir, "${plugin.name.lowercase()}-shared.json")
        configFile.writeText(
            PluginConfig.forXrayGroup(
                group.map { (binding, outbound) ->
                    PluginConfig.XrayEntry(outbound, binding.localPort, binding.mappingPort)
                },
                PluginConfig.LOCALHOST,
                settings,
            ),
        )
        val env = mapOf(
            "XRAY_LOCATION_ASSET" to dir.absolutePath,
            "GOMEMLIMIT" to XRAY_MEM_LIMIT_GROUP,
            "GOGC" to XRAY_GOGC,
        )
        val process = launch(plugin, configFile, listOf("run", "-c", configFile.absolutePath), env)
            .getOrElse { error ->
                runCatching { configFile.delete() }
                return error.message ?: error.javaClass.simpleName
            }
        group.forEach { (binding, _) -> processes[binding.profileId] = process }
        CoreManager.appendLog(tr("▶ %s: один процесс на %d серверов").format(plugin.displayName, group.size))
        return null
    }

    private fun launch(
        plugin: NativePlugin,
        configFile: File,
        arguments: List<String>,
        environment: Map<String, String>,
        extraFiles: List<File> = emptyList(),
    ): Result<PluginProcess> {
        val process = PluginProcess(
            context = context,
            plugin = plugin,
            configFile = configFile,
            arguments = arguments,
            environment = environment,
            workingDirectory = File(context.filesDir.parentFile, NO_BACKUP_DIR)
                .takeIf { it.isDirectory } ?: context.filesDir,
            extraFiles = extraFiles,
            onRestarted = onPluginRestarted,
        )
        return runCatching { process.start() }.map { process }
    }

    fun awaitAllReady(
        bindings: List<PluginBinding>,
        isCancelled: () -> Boolean = { false },
    ): List<PluginFailure> {
        if (bindings.isEmpty()) return emptyList()
        val startedAt = System.nanoTime()
        fun budgetOf(binding: PluginBinding): Long =
            readyTimeoutMs ?: binding.plugin.readyTimeoutMs
        val pending = bindings.toMutableList()
        val lastError = mutableMapOf<String, String>()
        val expired = mutableListOf<PluginBinding>()
        var pollIndex = 0
        while (true) {
            if (isCancelled()) {
                stopAll()
                return emptyList()
            }
            pending.removeAll { binding ->
                if (isCancelled()) return@removeAll false
                val outcome = runCatching { speaksSocks5(binding.localPort) }
                outcome.exceptionOrNull()?.message?.let { lastError[binding.profileId] = it }
                if (outcome.getOrDefault(false)) {
                    CoreManager.appendLog(
                        tr("✓ %s: локальный socks отвечает").format(binding.plugin.displayName),
                    )
                    true
                } else {
                    false
                }
            }
            if (isCancelled()) {
                stopAll()
                return emptyList()
            }
            val elapsed = System.nanoTime() - startedAt
            pending.removeAll { binding ->
                (elapsed >= budgetOf(binding) * 1_000_000L).also { if (it) expired += binding }
            }
            if (pending.isEmpty()) break
            val waitMs = READY_POLL_STEPS_MS[pollIndex.coerceAtMost(READY_POLL_STEPS_MS.lastIndex)]
            pollIndex++
            Thread.sleep(waitMs)
        }
        if (expired.isEmpty()) return emptyList()
        return expired.map { binding ->
            processes.remove(binding.profileId)?.let { process ->
                if (process !in processes.values) runCatching { process.stop() }
            }
            PluginFailure(
                profileId = binding.profileId,
                reason = "${binding.plugin.displayName} не открыл локальный порт " +
                    "${PluginConfig.LOCALHOST}:${binding.localPort} за ${budgetOf(binding) / 1000} с" +
                    (lastError[binding.profileId]?.let { " ($it)" } ?: ""),
            )
        }
    }

    fun stopAll() {
        val targets = processes.values.distinct()
        processes.clear()
        if (targets.isEmpty()) return
        if (targets.size == 1) {
            runCatching { targets.first().stop() }
            return
        }
        val threads = targets.map { process ->
            Thread({ runCatching { process.stop() } }, "lean-plugin-stop").apply {
                isDaemon = true
                start()
            }
        }
        val deadline = System.nanoTime() + STOP_ALL_BUDGET_MS * 1_000_000L
        threads.forEach { thread ->
            val left = (deadline - System.nanoTime()) / 1_000_000L
            if (left > 0) runCatching { thread.join(left) }
            if (thread.isAlive) uncleanStop = true
        }
    }

    companion object {
        private val orphansSwept = AtomicBoolean(false)
        private const val STOP_ALL_BUDGET_MS = 3_500L

        fun pluginFor(outbound: Outbound): NativePlugin? = when (outbound) {
            is Outbound.Naive -> NativePlugin.Naive
            is Outbound.Mieru -> NativePlugin.Mieru
            is Outbound.Olcrtc -> NativePlugin.Olcrtc
            is Outbound.Vless -> NativePlugin.Xray.takeIf { needsXray(outbound) }
            else -> null
        }

        fun needsXray(outbound: Outbound.Vless): Boolean =
            outbound.transport?.type.equals(ShareLinks.XHTTP, ignoreCase = true) ||
                outbound.encryption.isNotBlank() && outbound.encryption != "none"

        fun isPluginOutbound(outbound: Outbound): Boolean = pluginFor(outbound) != null

        fun freePort(): Int = ServerSocket(0).use { it.localPort }

        internal fun speaksSocks5(port: Int): Boolean = Socket().use { socket ->
            socket.connect(InetSocketAddress(PluginConfig.LOCALHOST, port), READY_POLL_MS.toInt())
            socket.soTimeout = READY_POLL_MS.toInt()
            socket.getOutputStream().apply {
                write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
                flush()
            }
            val reply = ByteArray(2)
            socket.getInputStream().read(reply) == 2 && reply[0] == 0x05.toByte() &&
                (reply[1] == 0x00.toByte() || reply[1] == 0x02.toByte())
        }

        private const val READY_POLL_MS = 250L
        private val READY_POLL_STEPS_MS = longArrayOf(20L, 40L, 80L, 150L)

        private const val PLUGIN_DIR = "plugins"

        private const val OLCRTC_DATA_DIR = "olcrtc-data"
        private const val NO_BACKUP_DIR = "no_backup"
        private const val PROTECT_SOCKET = "protect_path"
        private const val XRAY_MEM_LIMIT_SINGLE = "64MiB"
        private const val XRAY_MEM_LIMIT_GROUP = "96MiB"
        private const val XRAY_GOGC = "50"
    }
}
