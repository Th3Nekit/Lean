package com.th3web.lean.data.parse

import com.th3web.lean.data.model.AmneziaParams
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile

object WgConfig {
    fun looksLikeWgConf(text: String): Boolean =
        text.contains("[Interface]", ignoreCase = true)

    fun parse(text: String, fallbackName: String): Outbound.WireGuard? {
        var section = ""
        var seenInterface = false

        var privateKey = ""
        val addresses = mutableListOf<String>()
        val dnsServers = mutableListOf<String>()
        var mtu = 0
        var jc = 0; var jmin = 0; var jmax = 0
        var s1 = 0; var s2 = 0; var s3 = 0; var s4 = 0
        var h1 = ""; var h2 = ""; var h3 = ""; var h4 = ""
        var i1 = ""; var i2 = ""; var i3 = ""; var i4 = ""; var i5 = ""
        var sawAwgKey = false

        data class Peer(
            var publicKey: String = "",
            var preSharedKey: String = "",
            var endpoint: String = "",
            val allowedIps: MutableList<String> = mutableListOf(),
            var keepalive: Int = 0,
        )
        val peers = mutableListOf<Peer>()
        fun currentPeer(): Peer? = peers.lastOrNull()

        for (rawLine in text.lineSequence()) {
            val line = stripComment(rawLine).trim()
            if (line.isEmpty()) continue

            if (line.startsWith("[") && line.endsWith("]")) {
                when (line.substring(1, line.length - 1).trim().lowercase()) {
                    "interface" -> {
                        if (seenInterface) return null
                        seenInterface = true
                        section = "interface"
                    }
                    "peer" -> {
                        section = "peer"
                        peers.add(Peer())
                    }
                    else -> section = ""
                }
                continue
            }

            val eq = line.indexOf('=')
            if (eq < 0) return null
            val key = line.substring(0, eq).trim().lowercase()
            val value = line.substring(eq + 1).trim()

            when (section) {
                "interface" -> when (key) {
                    "privatekey" -> privateKey = value
                    "address" -> addresses += splitList(value).map { normalizeCidr(it) }
                    "mtu" -> mtu = value.toIntOrNull() ?: 0
                    "listenport" -> {}
                    "dns" -> dnsServers += splitList(value).filter(::isIpLiteral)
                    "jc" -> { jc = value.toIntOrNull() ?: 0; sawAwgKey = true }
                    "jmin" -> { jmin = value.toIntOrNull() ?: 0; sawAwgKey = true }
                    "jmax" -> { jmax = value.toIntOrNull() ?: 0; sawAwgKey = true }
                    "s1" -> { s1 = value.toIntOrNull() ?: 0; sawAwgKey = true }
                    "s2" -> { s2 = value.toIntOrNull() ?: 0; sawAwgKey = true }
                    "s3" -> { s3 = value.toIntOrNull() ?: 0; sawAwgKey = true }
                    "s4" -> { s4 = value.toIntOrNull() ?: 0; sawAwgKey = true }
                    "h1" -> { h1 = value; sawAwgKey = true }
                    "h2" -> { h2 = value; sawAwgKey = true }
                    "h3" -> { h3 = value; sawAwgKey = true }
                    "h4" -> { h4 = value; sawAwgKey = true }
                    "i1" -> { i1 = value; sawAwgKey = true }
                    "i2" -> { i2 = value; sawAwgKey = true }
                    "i3" -> { i3 = value; sawAwgKey = true }
                    "i4" -> { i4 = value; sawAwgKey = true }
                    "i5" -> { i5 = value; sawAwgKey = true }
                    else -> {}
                }
                "peer" -> {
                    val peer = currentPeer() ?: return null
                    when (key) {
                        "publickey" -> peer.publicKey = value
                        "presharedkey" -> peer.preSharedKey = value
                        "endpoint" -> peer.endpoint = value
                        "allowedips" -> peer.allowedIps += splitList(value).map { normalizeCidr(it) }
                        "persistentkeepalive" -> peer.keepalive = value.toIntOrNull() ?: 0
                        else -> {}
                    }
                }
                else -> return null
            }
        }

        if (!seenInterface || privateKey.isEmpty()) return null
        if (addresses.isEmpty()) return null
        val peer = peers.firstOrNull() ?: return null
        if (peer.publicKey.isEmpty()) return null
        val (peerHost, peerPort) = splitEndpoint(peer.endpoint) ?: return null

        fun hCustom(h: String, default: String) = h.isNotEmpty() && h != default
        val isAwg = sawAwgKey && (
            jc != 0 || jmin != 0 || jmax != 0 ||
                s1 != 0 || s2 != 0 || s3 != 0 || s4 != 0 ||
                i1.isNotEmpty() || i2.isNotEmpty() || i3.isNotEmpty() ||
                i4.isNotEmpty() || i5.isNotEmpty() ||
                hCustom(h1, "1") || hCustom(h2, "2") || hCustom(h3, "3") || hCustom(h4, "4")
            )
        val awgParams = if (isAwg) AmneziaParams(
            jc = jc, jmin = jmin, jmax = jmax,
            s1 = s1, s2 = s2, s3 = s3, s4 = s4,
            h1 = h1, h2 = h2, h3 = h3, h4 = h4,
            i1 = i1, i2 = i2, i3 = i3, i4 = i4, i5 = i5,
        ) else null

        return Outbound.WireGuard(
            server = peerHost,
            serverPort = peerPort,
            privateKey = privateKey,
            peerPublicKey = peer.publicKey,
            preSharedKey = peer.preSharedKey,
            localAddresses = addresses,
            dnsServers = dnsServers,
            allowedIps = peer.allowedIps.ifEmpty { listOf("0.0.0.0/0", "::/0") },
            persistentKeepalive = peer.keepalive,
            mtu = mtu,
            awg = awgParams,
        )
    }

    fun parseProfile(text: String, fallbackName: String): Profile? {
        val outbound = parse(text, fallbackName) ?: return null
        val name = leadingNameComment(text) ?: fallbackName.ifBlank { outbound.server }
        return Profile(name = name, outbound = outbound)
    }

    private fun stripComment(line: String): String {
        val hash = line.indexOf('#')
        val semi = line.indexOf(';')
        val cut = when {
            hash < 0 -> semi
            semi < 0 -> hash
            else -> minOf(hash, semi)
        }
        return if (cut < 0) line else line.substring(0, cut)
    }

    private fun leadingNameComment(text: String): String? {
        for (raw in text.lineSequence()) {
            val t = raw.trim()
            if (t.isEmpty()) continue
            if (t.startsWith("#") || t.startsWith(";")) {
                val name = t.drop(1).trim()
                return name.ifEmpty { null }
            }
            return null
        }
        return null
    }

    private fun splitList(value: String): List<String> =
        value.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private fun normalizeCidr(addr: String): String {
        if ('/' in addr) return addr
        return if (':' in addr) "$addr/128" else "$addr/32"
    }

    private fun isIpLiteral(value: String): Boolean {
        val candidate = value.trim()
        if (candidate.isEmpty()) return false
        val looksV6 = ':' in candidate
        val looksV4 = candidate.count { it == '.' } == 3 &&
            candidate.all { it.isDigit() || it == '.' }
        if (!looksV4 && !looksV6) return false
        return runCatching { java.net.InetAddress.getByName(candidate) }
            .getOrNull()
            ?.let { (looksV6 && it is java.net.Inet6Address) || (looksV4 && it is java.net.Inet4Address) }
            ?: false
    }

    private fun splitEndpoint(endpoint: String): Pair<String, Int>? {
        val ep = endpoint.trim()
        if (ep.isEmpty()) return null
        val host: String
        val portStr: String
        if (ep.startsWith("[")) {
            val close = ep.indexOf(']')
            if (close < 0) return null
            host = ep.substring(1, close)
            val after = ep.substring(close + 1)
            if (!after.startsWith(":")) return null
            portStr = after.substring(1)
        } else {
            val idx = ep.lastIndexOf(':')
            if (idx < 0) return null
            host = ep.substring(0, idx)
            portStr = ep.substring(idx + 1)
            if (':' in host) return null
        }
        if (host.isEmpty()) return null
        val port = portStr.toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        return host to port
    }
}
