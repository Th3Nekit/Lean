package com.th3web.lean.core.plugin

import android.content.Context
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import com.th3web.lean.core.CoreManager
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
) {
    private val processes = linkedMapOf<String, PluginProcess>()

    fun plan(profiles: List<Pair<String, Outbound>>): List<PluginBinding> {
        val wanted = profiles.filter { (_, outbound) -> isPluginOutbound(outbound) }
        if (wanted.isEmpty()) return emptyList()
        NativePlugin.killOrphans()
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

    fun spawn(binding: PluginBinding, outbound: Outbound): String? {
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
                outbound, binding.localPort, PluginConfig.LOCALHOST, binding.mappingPort,
            )
            else -> error("${outbound.protocol} does not run as a plugin")
        }
        val extension = if (outbound is Outbound.Olcrtc) "yaml" else "json"
        val configFile = File(dir, "${binding.plugin.name.lowercase()}-${binding.profileId}.$extension")
        configFile.writeText(config)

        val environment = mutableMapOf<String, String>()
        val arguments = mutableListOf<String>()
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
                arguments += "run"
                arguments += "-c"
                arguments += configFile.absolutePath
            }
            is Outbound.Naive -> {
                if (outbound.certificates.isNotBlank()) {
                    val certFile = File(dir, "naive-${binding.profileId}.crt")
                    certFile.writeText(outbound.certificates)
                    environment["SSL_CERT_FILE"] = certFile.absolutePath
                }
                arguments += configFile.absolutePath
            }
            else -> Unit
        }

        val process = launch(binding.plugin, configFile, arguments, environment)
            .getOrElse { return it.message ?: it.javaClass.simpleName }
        processes[binding.profileId] = process
        CoreManager.appendLog(
            "▶ ${binding.plugin.displayName}: socks 127.0.0.1:${binding.localPort} → ${binding.serverHost}:${binding.serverPort}",
        )
        return null
    }

    fun spawnAll(entries: List<Pair<PluginBinding, Outbound>>): List<PluginFailure> {
        val xray = entries.mapNotNull { (binding, outbound) ->
            (outbound as? Outbound.Vless)?.takeIf { binding.plugin == NativePlugin.Xray }?.let { binding to it }
        }
        val shared = if (xray.size > 1) xray.map { it.first.profileId }.toSet() else emptySet()
        val failures = mutableListOf<PluginFailure>()
        entries.filter { it.first.profileId !in shared }.forEach { (binding, outbound) ->
            spawn(binding, outbound)?.let { failures += PluginFailure(binding.profileId, it) }
        }
        if (shared.isNotEmpty()) {
            spawnXrayGroup(xray)?.let { reason ->
                xray.forEach { (binding, _) -> failures += PluginFailure(binding.profileId, reason) }
            }
        }
        return failures
    }

    private fun spawnXrayGroup(group: List<Pair<PluginBinding, Outbound.Vless>>): String? {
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
            ),
        )
        val process = launch(plugin, configFile, listOf("run", "-c", configFile.absolutePath), emptyMap())
            .getOrElse { return it.message ?: it.javaClass.simpleName }
        group.forEach { (binding, _) -> processes[binding.profileId] = process }
        CoreManager.appendLog(tr("▶ %s: один процесс на %d серверов").format(plugin.displayName, group.size))
        return null
    }

    private fun launch(
        plugin: NativePlugin,
        configFile: File,
        arguments: List<String>,
        environment: Map<String, String>,
    ): Result<PluginProcess> {
        val process = PluginProcess(
            context = context,
            plugin = plugin,
            configFile = configFile,
            arguments = arguments,
            environment = environment,
            workingDirectory = File(context.filesDir.parentFile, NO_BACKUP_DIR)
                .takeIf { it.isDirectory } ?: context.filesDir,
        )
        return runCatching { process.start() }.map { process }
    }

    fun awaitAllReady(bindings: List<PluginBinding>): List<PluginFailure> {
        if (bindings.isEmpty()) return emptyList()
        val startedAt = System.nanoTime()
        fun budgetOf(binding: PluginBinding): Long =
            readyTimeoutMs ?: binding.plugin.readyTimeoutMs
        val pending = bindings.toMutableList()
        val lastError = mutableMapOf<String, String>()
        val expired = mutableListOf<PluginBinding>()
        while (true) {
            pending.removeAll { binding ->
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
            val elapsed = System.nanoTime() - startedAt
            pending.removeAll { binding ->
                (elapsed >= budgetOf(binding) * 1_000_000L).also { if (it) expired += binding }
            }
            if (pending.isEmpty()) break
            Thread.sleep(READY_POLL_MS)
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
        }
    }

    companion object {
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
                write(byteArrayOf(0x05, 0x01, 0x00))
                flush()
            }
            val reply = ByteArray(2)
            socket.getInputStream().read(reply) == 2 && reply[0] == 0x05.toByte()
        }

        private const val READY_POLL_MS = 250L

        private const val PLUGIN_DIR = "plugins"

        private const val OLCRTC_DATA_DIR = "olcrtc-data"
        private const val NO_BACKUP_DIR = "no_backup"
        private const val PROTECT_SOCKET = "protect_path"
    }
}
