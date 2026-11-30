package com.th3web.lean.core.root

import android.content.Context
import android.content.pm.PackageManager
import com.th3web.lean.core.SingBoxConfig
import com.th3web.lean.data.PerAppMode
import com.th3web.lean.data.Settings
import java.io.File
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.UUID

class RootCapture private constructor(private val context: Context) {
    private val tokenFile = File(context.filesDir, TOKEN_FILE)

    @Volatile var active: Boolean = false
        private set

    fun allocatePorts(): SingBoxConfig.RootPorts {
        val loopback = InetAddress.getByName("127.0.0.1")
        val ipv6 = runCatching {
            ServerSocket().use { it.bind(InetSocketAddress(InetAddress.getByName("::1"), 0)) }
        }.isSuccess
        val tcp = freeTcpPort(loopback)
        var dns = freeTcpPort(loopback)
        for (attempt in 0 until 8) {
            if (dns != tcp && udpFree(loopback, dns)) break
            dns = freeTcpPort(loopback)
        }
        var probe = freeTcpPort(loopback)
        while (probe == tcp || probe == dns) probe = freeTcpPort(loopback)
        return SingBoxConfig.RootPorts(tcp = tcp, dns = dns, probe = probe, ipv6 = ipv6)
    }

    @Synchronized
    fun start(settings: Settings, ports: SingBoxConfig.RootPorts): List<String> {
        val plan = RootRedirect.Plan(
            ownUid = android.os.Process.myUid(),
            tcpPort = ports.tcp,
            dnsPort = ports.dns,
            guardedPorts = listOf(ports.tcp, ports.dns, ports.probe),
            selection = selection(settings),
            ipv6Loopback = ports.ipv6,
        )
        val token = UUID.randomUUID().toString().replace("-", "")
        tokenFile.writeText(token)
        val script = RootRedirect.applyScript(plan) + "\n" +
            RootRedirect.watchdogScript(android.os.Process.myPid(), token, tokenFile.absolutePath)
        val result = RootShell.run(script)
        if (!result.ok) {
            tokenFile.delete()
            if (result.exitCode != -1) RootShell.run(RootRedirect.clearScript(), CLEAR_TIMEOUT_MS)
            val reason = result.output.lines().firstOrNull { it.startsWith("fail:") }
            error(
                when {
                    reason != null -> "Root: iptables отказал (${reason.removePrefix("fail:").trim()})"
                    result.output.contains("timeout") -> "Root: нет ответа от su — выдайте Lean root в менеджере"
                    else -> "Root недоступен: перехват без VPN не включить"
                },
            )
        }
        active = true
        val warnings = result.output.lines().filter { it.startsWith("warn:") }.map { it.removePrefix("warn:").trim() }
        val selection = plan.selection
        val empty = selection is RootRedirect.Selection.Only && selection.uids.isEmpty()
        return if (empty) warnings + "no-apps" else warnings
    }

    @Synchronized
    fun stop() {
        val had = active || tokenFile.exists()
        active = false
        tokenFile.delete()
        if (had) RootShell.run(RootRedirect.clearScript())
    }

    @Synchronized
    fun clearStale() {
        if (active || !tokenFile.exists()) return
        tokenFile.delete()
        RootShell.run(RootRedirect.clearScript(), STALE_CLEAR_TIMEOUT_MS)
    }

    private fun selection(settings: Settings): RootRedirect.Selection {
        val uids = settings.perAppPackages.mapNotNullTo(HashSet()) { uidOf(it) }
        return when (settings.perAppMode) {
            PerAppMode.OFF -> RootRedirect.Selection.All
            PerAppMode.INCLUDE -> RootRedirect.Selection.Only(uids)
            PerAppMode.EXCLUDE -> RootRedirect.Selection.AllExcept(uids)
        }
    }

    private fun uidOf(packageName: String): Int? = try {
        context.packageManager.getApplicationInfo(packageName, 0).uid
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun freeTcpPort(address: InetAddress): Int =
        ServerSocket().use { it.bind(InetSocketAddress(address, 0)); it.localPort }

    private fun udpFree(address: InetAddress, port: Int): Boolean =
        runCatching { DatagramSocket(InetSocketAddress(address, port)).close() }.isSuccess

    companion object {
        const val TOKEN_FILE = "root-capture.token"
        private const val CLEAR_TIMEOUT_MS = 5_000L
        private const val STALE_CLEAR_TIMEOUT_MS = 4_000L

        @Volatile private var instance: RootCapture? = null

        fun get(context: Context): RootCapture =
            instance ?: synchronized(this) {
                instance ?: RootCapture(context.applicationContext).also { instance = it }
            }
    }
}
