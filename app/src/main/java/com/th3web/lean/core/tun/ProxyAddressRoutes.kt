package com.th3web.lean.core.tun

import java.net.InetAddress

internal object ProxyAddressRoutes {
    fun hostRoutes(addresses: List<String>): List<IpPrefix> = addresses.mapNotNull { value ->
        val text = value.trim().removeSurrounding("[", "]")
        val ipv4 = text.matches(Regex("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}")) &&
            text.split('.').all { it.toIntOrNull()?.let { octet -> octet in 0..255 } == true }
        val ipv6 = ':' in text && text.all { it in "0123456789abcdefABCDEF:" }
        if (!ipv4 && !ipv6) return@mapNotNull null
        val address = runCatching { InetAddress.getByName(text) }.getOrNull() ?: return@mapNotNull null
        IpPrefix(address.hostAddress ?: return@mapNotNull null, address.address.size * 8)
    }.distinct()
}
