package com.th3web.lean.data.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.th3web.lean.core.engine.ActiveNativeService

internal object PhysicalNetwork {
    fun find(context: Context): Network? = runCatching {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        ActiveNativeService.currentNetwork()
            ?.takeIf { usable(manager.getNetworkCapabilities(it)) }
            ?.let { return@runCatching it }

        @Suppress("DEPRECATION")
        manager.allNetworks
            .mapNotNull { network ->
                manager.getNetworkCapabilities(network)?.let { caps -> network to caps }
            }
            .filter { (_, caps) -> usable(caps) }
            .maxByOrNull { (_, caps) -> rank(linkOf(caps), validated(caps)) }
            ?.first
    }.getOrNull()

    fun describe(context: Context, network: Network?): String {
        if (network == null) return NOT_FOUND
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return UNKNOWN
        val caps = manager.getNetworkCapabilities(network) ?: return UNKNOWN
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "мобильная сеть"
            else -> UNKNOWN
        }
    }

    private fun usable(caps: NetworkCapabilities?): Boolean =
        caps != null &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)

    private fun validated(caps: NetworkCapabilities): Boolean =
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    fun kindOf(context: Context, network: Network?): Link {
        if (network == null) return Link.Other
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return Link.Other
        val caps = manager.getNetworkCapabilities(network) ?: return Link.Other
        return linkOf(caps)
    }

    private fun linkOf(caps: NetworkCapabilities): Link = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Link.Ethernet
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Link.Wifi
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Link.Cellular
        else -> Link.Other
    }

    internal enum class Link { Ethernet, Wifi, Cellular, Other }

    internal fun rank(link: Link, validated: Boolean): Int {
        val transport = when (link) {
            Link.Ethernet -> 4
            Link.Wifi -> 3
            Link.Cellular -> 2
            Link.Other -> 1
        }
        return (if (validated) VALIDATED_WEIGHT else 0) + transport
    }

    private const val VALIDATED_WEIGHT = 16

    internal const val NOT_FOUND = "сеть под туннелем не найдена"
    internal const val UNKNOWN = "неизвестная сеть"
}
