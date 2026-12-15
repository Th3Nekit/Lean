package com.th3web.lean.data.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import com.th3web.lean.core.CoreManager
import java.io.FileDescriptor
import java.io.IOException
import java.net.InetAddress

class ProbeRoute(
    val protect: ((FileDescriptor) -> Unit)?,
    val resolve: ((String) -> InetAddress)?,
) {
    companion object {
        private val PLAIN = ProbeRoute(null, null)

        fun current(context: Context): ProbeRoute? {
            CoreManager.probeProtect?.let { return ProbeRoute(it, CoreManager.probeResolve) }
            if (CoreManager.isActive) return null
            if (!vpnIsDefault(context)) return PLAIN
            val network = bypassNetwork(context) ?: return null
            return ProbeRoute(
                protect = { fd -> network.bindSocket(fd) },
                resolve = { host ->
                    network.getAllByName(host).firstOrNull() ?: throw IOException("no address for $host")
                },
            )
        }

        fun bindPastVpn(context: Context, fd: Int): Boolean = runCatching {
            if (!vpnIsDefault(context)) return false
            val network = bypassNetwork(context) ?: return false
            ParcelFileDescriptor.fromFd(fd).use { network.bindSocket(it.fileDescriptor) }
            true
        }.getOrDefault(false)

        private fun vpnIsDefault(context: Context): Boolean = runCatching {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
            val active = manager.activeNetwork ?: return false
            manager.getNetworkCapabilities(active)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }.getOrDefault(false)

        private class Bypass(val atMs: Long, val network: Network?)

        @Volatile private var lastBypass: Bypass? = null

        private fun bypassNetwork(context: Context): Network? {
            val now = SystemClock.elapsedRealtime()
            lastBypass?.takeIf { now - it.atMs < BYPASS_CACHE_MS }?.let { return it.network }
            val network = PhysicalNetwork.find(context)?.takeIf(::canBind)
            lastBypass = Bypass(now, network)
            return network
        }

        private fun canBind(network: Network): Boolean {
            val fd = runCatching { Os.socket(OsConstants.AF_INET, OsConstants.SOCK_DGRAM, 0) }
                .getOrNull() ?: return false
            return try {
                network.bindSocket(fd)
                true
            } catch (_: Exception) {
                false
            } finally {
                runCatching { Os.close(fd) }
            }
        }

        private const val BYPASS_CACHE_MS = 3_000L
    }
}

class ProbeRouteLost(cause: Throwable? = null) : IOException("probe could not bypass the tunnel", cause)
