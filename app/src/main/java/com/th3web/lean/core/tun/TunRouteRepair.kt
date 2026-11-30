package com.th3web.lean.core.tun

import java.net.InetAddress

internal object TunRouteRepair {
    fun restore(
        routes: List<IpPrefix>,
        excludes: List<IpPrefix>,
        needed: List<String>,
    ): List<IpPrefix> {
        if (routes.isEmpty() || excludes.isEmpty() || needed.isEmpty()) return emptyList()
        return needed.distinct().mapNotNull { address ->
            val parsed = parse(address) ?: return@mapNotNull null
            val covered = longestMatch(routes, parsed.address) ?: return@mapNotNull null
            val stolen = longestMatch(excludes, parsed.address) ?: return@mapNotNull null
            if (stolen <= covered) return@mapNotNull null
            IpPrefix(parsed.text, parsed.bits)
        }
    }

    private fun longestMatch(prefixes: List<IpPrefix>, bytes: ByteArray): Int? =
        prefixes.mapNotNull { prefix ->
            val base = parse(prefix.address)?.address ?: return@mapNotNull null
            if (base.size != bytes.size) return@mapNotNull null
            if (prefix.prefixLength !in 0..(base.size * 8)) return@mapNotNull null
            if (sharesPrefix(base, bytes, prefix.prefixLength)) prefix.prefixLength else null
        }.maxOrNull()

    private fun sharesPrefix(left: ByteArray, right: ByteArray, bits: Int): Boolean {
        val wholeBytes = bits / 8
        for (i in 0 until wholeBytes) {
            if (left[i] != right[i]) return false
        }
        val remainder = bits % 8
        if (remainder == 0) return true
        val mask = (0xFF shl (8 - remainder)) and 0xFF
        return (left[wholeBytes].toInt() and mask) == (right[wholeBytes].toInt() and mask)
    }

    private fun parse(address: String): Literal? {
        val trimmed = address.trim().removeSurrounding("[", "]")
        if (trimmed.isEmpty()) return null
        if (trimmed.any { it !in "0123456789abcdefABCDEF.:%" }) return null
        val resolved = runCatching { InetAddress.getByName(trimmed) }.getOrNull() ?: return null
        val text = resolved.hostAddress ?: return null
        return Literal(resolved.address, text.substringBefore('%'))
    }

    private class Literal(val address: ByteArray, val text: String) {
        val bits: Int get() = address.size * 8
    }
}
