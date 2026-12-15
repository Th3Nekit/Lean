package com.th3web.lean.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import com.th3web.lean.core.tun.ProxyAddressRoutes
import com.th3web.lean.core.plugin.PluginSession
import com.th3web.lean.data.AutoPick
import com.th3web.lean.data.RoutingMode
import com.th3web.lean.data.Settings
import com.th3web.lean.data.SettingsDefaults
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.TlsSettings
import com.th3web.lean.data.model.TransportSettings

object SingBoxConfig {
    const val TUN_INET4 = "172.19.0.1/30"
    const val TUN_INET6 = "fdfe:dcba:9876::1/126"
    const val TUN_MTU = 9000
    const val TUN_STACK = "gvisor"
    private const val TUN_MIN_MTU = 1280

    const val WG_DEFAULT_MTU = 1280

    const val UTLS_OFF = "off"

    private const val TAG_PROXY = "proxy"
    private const val TAG_PROXY_IN = "proxy-in"
    private const val TAG_TRANSFER_IN = "transfer-in"
    private const val TAG_AUTO = "auto"
    private const val TAG_DIRECT = "direct"
    private const val TAG_DNS_REMOTE = "dns-remote"
    private const val TAG_DNS_DIRECT = "dns-direct"
    private const val TAG_DNS_LOCAL = "dns-local"
    private const val TAG_DNS_FAKE = "dns-fake"

    private const val LOCALHOST = "127.0.0.1"

    fun build(
        profile: Profile,
        settings: Settings,
        smoke: Boolean = false,
    ): JsonObject = build(listOf(profile), settings, smoke)

    fun build(
        profiles: List<Profile>,
        settings: Settings,
        smoke: Boolean = false,
        plugins: Map<String, PluginPorts> = emptyMap(),
        rootPorts: RootPorts? = null,
        autoUrl: String = "",
        autoInterval: String = "",
    ): JsonObject = buildJsonObject {
        require(profiles.isNotEmpty()) { "SingBoxConfig.build: empty profile list" }
        require(profiles.none { (it.outbound as? Outbound.WireGuard)?.awg != null }) {
            "AmneziaWG должен запускаться отдельным движком Amnezia Go"
        }
        val profiles = profiles.distinctBy { it.id }
        put("log", buildJsonObject {
            put("level", settings.logLevel)
            put("timestamp", true)
        })
        val redirect = rootPorts?.takeIf { usesRootRedirect(settings) && !smoke }
        val fakeDnsEnabled = settings.fakeDns && !smoke && redirect == null
        val ruDirectActive = settings.ruDirect &&
            settings.routingMode != RoutingMode.GLOBAL &&
            settings.routingMode != RoutingMode.SELECTIVE
        put("dns", dns(profiles, settings, fakeDnsEnabled, ruDirectActive))
        putJsonArray("inbounds") {
            if (smoke) {
                add(smokeInbound())
            } else {
                if (usesTun(settings)) add(tunInbound(settings, tunMtuFor(profiles, settings)))
                redirect?.let { ports -> rootInbounds(settings, ports).forEach { add(it) } }
                if (usesProxy(settings)) add(proxyInbound(settings))
            }
            profiles.forEach { p ->
                plugins[p.id]?.let { ports -> add(pluginMappingInbound(p, ports)) }
            }
        }
        putJsonArray("outbounds") {
            if (profiles.size > 1) {
                val tags = profiles.map { "node-${it.id}" }
                profiles.forEachIndexed { i, p ->
                    if (p.outbound !is Outbound.WireGuard) {
                        add(pluginOrDirect(p, settings, tags[i], plugins))
                    }
                }
                val testTags = AutoPick.candidates(profiles).map { "node-${it.id}" }
                add(urltest(testTags, autoUrl.ifBlank { settings.pingUrl }, autoInterval))
                add(selector(tags))
            } else {
                val only = profiles.first()
                if (only.outbound !is Outbound.WireGuard) {
                    add(pluginOrDirect(only, settings, TAG_PROXY, plugins))
                }
            }
            add(buildJsonObject { put("type", "direct"); put("tag", TAG_DIRECT) })
        }
        val wgProfiles = profiles.filter { it.outbound is Outbound.WireGuard }
        if (wgProfiles.isNotEmpty()) {
            putJsonArray("endpoints") {
                if (profiles.size > 1) {
                    wgProfiles.forEach { p ->
                        add(wireguardEndpoint(p.outbound as Outbound.WireGuard, "node-${p.id}", settings.wgMtu))
                    }
                } else {
                    add(wireguardEndpoint(profiles.first().outbound as Outbound.WireGuard, TAG_PROXY, settings.wgMtu))
                }
            }
        }
        put(
            "route",
            route(
                settings,
                profiles.filter { plugins.containsKey(it.id) }.map { pluginMappingTag(it.id) },
                rootDnsTags = if (redirect != null) rootDnsTags(redirect) else emptyList(),
            ),
        )
        put("experimental", experimental())
    }

    fun buildJson(
        profile: Profile,
        settings: Settings,
        smoke: Boolean = false,
    ): String = buildJson(listOf(profile), settings, smoke)

    fun buildJson(
        profiles: List<Profile>,
        settings: Settings,
        smoke: Boolean = false,
        plugins: Map<String, PluginPorts> = emptyMap(),
        rootPorts: RootPorts? = null,
        autoUrl: String = "",
        autoInterval: String = "",
    ): String =
        PrettyJson.encodeToString(
            JsonObject.serializer(),
            build(profiles, settings, smoke, plugins, rootPorts, autoUrl, autoInterval),
        )

    fun buildUrlTestJson(outbound: Outbound, settings: Settings, socksPort: Int? = null): String =
        PrettyJson.encodeToString(JsonObject.serializer(), buildUrlTestConfig(outbound, settings, socksPort))

    private fun buildUrlTestConfig(o: Outbound, settings: Settings, socksPort: Int?): JsonObject = buildJsonObject {
        require(o !is Outbound.WireGuard) { "URL Test не поддерживает WireGuard/AmneziaWG" }
        require(o !is Outbound.Auto) { "URL Test не поддерживает Auto-группу напрямую" }
        put("log", buildJsonObject { put("level", "error"); put("timestamp", false) })
        if (socksPort != null) {
            putJsonArray("inbounds") {
                add(
                    buildJsonObject {
                        put("type", "socks")
                        put("tag", TAG_TRANSFER_IN)
                        put("listen", LOCALHOST)
                        put("listen_port", socksPort)
                        sessionUsers()
                    },
                )
            }
        }
        put("dns", buildJsonObject {
            putJsonArray("servers") {
                add(localDnsServer(TAG_DNS_LOCAL))
                add(directDnsServer(TAG_DNS_DIRECT, settings.directDns, serverDialStrategy(settings)))
            }
            put("final", TAG_DNS_DIRECT)
            put("strategy", answerStrategy(settings))
        })
        putJsonArray("outbounds") {
            add(outbound(o, settings, TAG_PROXY))
            add(buildJsonObject { put("type", "direct"); put("tag", TAG_DIRECT) })
        }
        put("route", buildJsonObject {
            putJsonObject("default_domain_resolver") {
                put("server", TAG_DNS_DIRECT)
                put("strategy", serverDialStrategy(settings))
            }
            put("final", TAG_PROXY)
            put("auto_detect_interface", true)
        })
    }

    private fun answerStrategy(settings: Settings): String = when (settings.ipStrategy) {
        "prefer_ipv4", "prefer_ipv6", "ipv4_only", "ipv6_only" -> settings.ipStrategy
        else -> if (settings.ipv6) "prefer_ipv4" else "ipv4_only"
    }

    private fun serverDialStrategy(settings: Settings): String = when (settings.ipStrategy) {
        "prefer_ipv4", "prefer_ipv6", "ipv4_only", "ipv6_only" -> settings.ipStrategy
        else -> SettingsDefaults.SERVER_DIAL_STRATEGY
    }

    private fun dns(
        profiles: List<Profile>,
        settings: Settings,
        fakeDnsEnabled: Boolean,
        ruDirectActive: Boolean = false,
    ): JsonObject = buildJsonObject {
        putJsonArray("servers") {
            add(
                dnsServer(
                    TAG_DNS_REMOTE,
                    settings.remoteDns,
                    detour = TAG_PROXY,
                    resolverTag = TAG_DNS_DIRECT,
                    resolverStrategy = serverDialStrategy(settings),
                ),
            )
            add(localDnsServer(TAG_DNS_LOCAL))
            add(directDnsServer(TAG_DNS_DIRECT, settings.directDns, serverDialStrategy(settings)))
            if (fakeDnsEnabled) {
                add(buildJsonObject {
                    put("type", "fakeip")
                    put("tag", TAG_DNS_FAKE)
                    put("inet4_range", "198.18.0.0/15")
                    put("inet6_range", "fc00::/18")
                })
            }
        }
        putJsonArray("rules") {
            if (!settings.wgDnsThroughTunnel) {
                add(buildJsonObject {
                    putJsonArray("outbound") { add("any") }
                    put("action", "route")
                    put("server", TAG_DNS_DIRECT)
                })
            }
            if (fakeDnsEnabled) {
                val directDnsHost = bootstrapHost(settings.directDns)
                    ?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && !isIpLiteral(it) }
                if (directDnsHost != null) {
                    add(buildJsonObject {
                        putJsonArray("domain") { add(directDnsHost) }
                        put("action", "route")
                        put("server", TAG_DNS_LOCAL)
                    })
                }
                val directDomains = directBootstrapDomains(profiles, settings, directDnsHost)
                if (directDomains.isNotEmpty()) {
                    add(buildJsonObject {
                        putJsonArray("domain") { directDomains.forEach { add(it) } }
                        put("action", "route")
                        put("server", TAG_DNS_DIRECT)
                    })
                }
            }
            if (ruDirectActive) {
                add(buildJsonObject {
                    putJsonArray("domain_suffix") {
                        RU_DIRECT_SUFFIXES.forEach { add(it) }
                    }
                    put("action", "route")
                    put("server", TAG_DNS_DIRECT)
                })
            }
            if (fakeDnsEnabled) {
                add(buildJsonObject {
                    putJsonArray("inbound") { add("tun-in") }
                    putJsonArray("query_type") { add("HTTPS"); add("SVCB") }
                    put("action", "predefined")
                    put("rcode", "NOERROR")
                })
                add(buildJsonObject {
                    putJsonArray("inbound") { add("tun-in") }
                    put("action", "route")
                    put("server", TAG_DNS_FAKE)
                    put("disable_cache", true)
                })
            }
        }
        put("final", TAG_DNS_REMOTE)
        put("strategy", answerStrategy(settings))
        put("independent_cache", true)
    }

    private fun directBootstrapDomains(
        profiles: List<Profile>,
        settings: Settings,
        directDnsHost: String?,
    ): List<String> {
        val result = LinkedHashSet<String>()
        profiles.forEach { profile ->
            val host = profile.outbound.server.trim().lowercase()
            if (host.isNotEmpty() && !isIpLiteral(host) && host != directDnsHost) result += host
        }
        val remoteDnsHost = bootstrapHost(settings.remoteDns)?.trim()?.lowercase().orEmpty()
        if (remoteDnsHost.isNotEmpty() && !isIpLiteral(remoteDnsHost) && remoteDnsHost != directDnsHost) {
            result += remoteDnsHost
        }
        return result.toList()
    }

    private fun dnsServer(
        tag: String,
        spec: String,
        detour: String?,
        resolverTag: String? = null,
        resolverStrategy: String? = null,
    ): JsonObject {
        val s = spec.trim()
        if (bootstrapHost(s) == null) return localDnsServer(tag)
        return buildJsonObject {
            put("tag", tag)
            when {
                s.startsWith("https://") -> {
                    val (hostPort, path) = splitAuthorityPath(s.removePrefix("https://"))
                    val (host, port) = splitHostPort(hostPort)
                    put("type", "https")
                    put("server", host)
                    if (port != null) put("server_port", port)
                    if (path.isNotEmpty() && path != "/" && path != "/dns-query") put("path", path)
                }
                s.startsWith("tls://") -> {
                    val (host, port) = splitHostPort(splitAuthorityPath(s.removePrefix("tls://")).first)
                    put("type", "tls"); put("server", host)
                    if (port != null) put("server_port", port)
                }
                s.startsWith("quic://") -> {
                    val (host, port) = splitHostPort(splitAuthorityPath(s.removePrefix("quic://")).first)
                    put("type", "quic"); put("server", host)
                    if (port != null) put("server_port", port)
                }
                s.startsWith("h3://") -> {
                    val (hostPort, path) = splitAuthorityPath(s.removePrefix("h3://"))
                    val (host, port) = splitHostPort(hostPort)
                    put("type", "h3"); put("server", host)
                    if (port != null) put("server_port", port)
                    if (path.isNotEmpty() && path != "/" && path != "/dns-query") put("path", path)
                }
                else -> {
                    val (host, port) = splitHostPort(s)
                    put("type", "udp"); put("server", host)
                    if (port != null) put("server_port", port)
                }
            }
            if (detour != null) put("detour", detour)
            if (resolverTag != null && bootstrapHost(s)?.let { !isIpLiteral(it) } == true) {
                putJsonObject("domain_resolver") {
                    put("server", resolverTag)
                    if (resolverStrategy != null) put("strategy", resolverStrategy)
                }
            }
        }
    }

    private fun directDnsServer(tag: String, spec: String, strategy: String): JsonObject {
        val s = spec.trim()
        if (s.isEmpty() || s.equals("local", ignoreCase = true) || s.equals("system", ignoreCase = true)) {
            return localDnsServer(tag)
        }
        val host = bootstrapHost(s) ?: return localDnsServer(tag)
        val server = dnsServer(tag, s, detour = null)
        if (isIpLiteral(host)) {
            return server
        }
        return JsonObject(
            server + ("domain_resolver" to buildJsonObject {
                put("server", TAG_DNS_LOCAL)
                put("strategy", strategy)
            }),
        )
    }

    private fun localDnsServer(tag: String): JsonObject = buildJsonObject {
        put("tag", tag)
        put("type", "local")
    }

    private fun bootstrapHost(spec: String): String? {
        if (spec.isEmpty()) return null
        val authority = when {
            spec.startsWith("https://") -> spec.removePrefix("https://")
            spec.startsWith("tls://") -> spec.removePrefix("tls://")
            spec.startsWith("quic://") -> spec.removePrefix("quic://")
            spec.startsWith("h3://") -> spec.removePrefix("h3://")
            else -> spec
        }
        val hostPort = splitAuthorityPath(authority).first
        val host = splitHostPort(hostPort).first
        return host.ifEmpty { null }
    }

    private fun splitAuthorityPath(s: String): Pair<String, String> {
        val slash = s.indexOf('/')
        return if (slash < 0) s to "" else s.substring(0, slash) to s.substring(slash)
    }

    private fun splitHostPort(s: String): Pair<String, Int?> {
        if (s.startsWith("[")) {
            val close = s.indexOf(']')
            if (close > 0) {
                val host = s.substring(1, close)
                val rest = s.substring(close + 1)
                val port = if (rest.startsWith(":")) rest.substring(1).toIntOrNull() else null
                return host to port
            }
            return s to null
        }
        val firstColon = s.indexOf(':')
        if (firstColon < 0) return s to null
        if (s.indexOf(':', firstColon + 1) >= 0) return s to null
        val host = s.substring(0, firstColon)
        val port = s.substring(firstColon + 1).toIntOrNull()
        return (if (port != null) host else s) to port
    }

    private fun isIpLiteral(host: String): Boolean {
        if (host.isEmpty()) return false
        if (host.contains(':')) {
            return host.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }
        }
        val parts = host.split('.')
        if (parts.size != 4) return false
        return parts.all { p -> p.isNotEmpty() && p.length <= 3 && p.all(Char::isDigit) && p.toInt() in 0..255 }
    }

    private fun tunMtuFor(profiles: List<Profile>, settings: Settings): Int {
        val tunMtu = settings.tunMtu.coerceIn(TUN_MIN_MTU, TUN_MTU)
        return if (profiles.any { it.outbound is Outbound.WireGuard }) {
            minOf(tunMtu, settings.wgMtu.coerceIn(TUN_MIN_MTU, TUN_MTU))
        } else {
            tunMtu
        }
    }

    private fun tunInbound(settings: Settings, mtu: Int): JsonObject = buildJsonObject {
        put("type", "tun")
        put("tag", "tun-in")
        putJsonArray("address") {
            add(TUN_INET4)
            if (settings.ipv6) add(TUN_INET6)
        }
        put("mtu", mtu)
        put("auto_route", true)
        put("strict_route", true)
        put("endpoint_independent_nat", true)
        put(
            "stack",
            settings.tunStack.trim().lowercase().takeIf { it in SUPPORTED_TUN_STACKS } ?: TUN_STACK,
        )
        if (settings.sniffEnabled) put("sniff", true)
        if (settings.sniffEnabled && settings.sniffOverrideDestination) {
            put("sniff_override_destination", true)
        }
        if (settings.sniffResolveDestination) put("domain_strategy", answerStrategy(settings))
    }

    internal fun usesTun(settings: Settings): Boolean =
        settings.serviceMode != SettingsDefaults.SERVICE_MODE_PROXY && !settings.rootRedirect

    internal fun usesRootRedirect(settings: Settings): Boolean =
        settings.serviceMode != SettingsDefaults.SERVICE_MODE_PROXY && settings.rootRedirect

    data class RootPorts(val tcp: Int, val dns: Int, val probe: Int, val ipv6: Boolean)

    const val TAG_ROOT_TCP = "redir-in"
    const val TAG_ROOT_TCP6 = "redir-in6"
    const val TAG_ROOT_DNS = "dns-in"
    const val TAG_ROOT_DNS6 = "dns-in6"
    const val TAG_ROOT_PROBE = "probe-in"
    private const val LOCALHOST6 = "::1"

    private fun rootDnsTags(ports: RootPorts): List<String> =
        if (ports.ipv6) listOf(TAG_ROOT_DNS, TAG_ROOT_DNS6) else listOf(TAG_ROOT_DNS)

    private fun rootInbounds(settings: Settings, ports: RootPorts): List<JsonObject> = buildList {
        fun redirect(tag: String, listen: String) = buildJsonObject {
            put("type", "redirect")
            put("tag", tag)
            put("listen", listen)
            put("listen_port", ports.tcp)
            if (settings.sniffEnabled) put("sniff", true)
            if (settings.sniffEnabled && settings.sniffOverrideDestination) {
                put("sniff_override_destination", true)
            }
            if (settings.sniffResolveDestination) put("domain_strategy", answerStrategy(settings))
        }
        fun dns(tag: String, listen: String) = buildJsonObject {
            put("type", "direct")
            put("tag", tag)
            put("listen", listen)
            put("listen_port", ports.dns)
        }
        add(redirect(TAG_ROOT_TCP, LOCALHOST))
        if (ports.ipv6) add(redirect(TAG_ROOT_TCP6, LOCALHOST6))
        add(dns(TAG_ROOT_DNS, LOCALHOST))
        if (ports.ipv6) add(dns(TAG_ROOT_DNS6, LOCALHOST6))
        add(buildJsonObject {
            put("type", "mixed")
            put("tag", TAG_ROOT_PROBE)
            put("listen", LOCALHOST)
            put("listen_port", ports.probe)
            sessionUsers()
        })
    }

    internal fun usesProxy(settings: Settings): Boolean =
        settings.serviceMode == SettingsDefaults.SERVICE_MODE_PROXY ||
            settings.serviceMode == SettingsDefaults.SERVICE_MODE_VPN_PROXY

    private fun proxyInbound(settings: Settings): JsonObject = buildJsonObject {
        put("type", "mixed")
        put("tag", TAG_PROXY_IN)
        put("listen", if (settings.proxyAllowLan) "0.0.0.0" else LOCALHOST)
        put("listen_port", settings.proxyPort)
        if (settings.proxyAuth) {
            users(
                settings.proxyUser.ifBlank { LocalProxyAuth.USER },
                settings.proxyPassword.ifBlank { LocalProxyAuth.password },
            )
        }
    }

    private fun JsonObjectBuilder.sessionUsers() = users(LocalProxyAuth.USER, LocalProxyAuth.password)

    private fun JsonObjectBuilder.users(user: String, password: String) {
        putJsonArray("users") {
            add(
                buildJsonObject {
                    put("username", user)
                    put("password", password)
                },
            )
        }
    }

    private fun smokeInbound(): JsonObject = buildJsonObject {
        put("type", "mixed")
        put("tag", "smoke-in")
        put("listen", "127.0.0.1")
        put("listen_port", 12345)
    }

    data class PluginPorts(val socksPort: Int, val mappingPort: Int)

    private fun pluginOrDirect(
        profile: Profile,
        settings: Settings,
        tag: String,
        plugins: Map<String, PluginPorts>,
    ): JsonObject {
        val ports = plugins[profile.id]
        return if (ports != null && PluginSession.isPluginOutbound(profile.outbound)) {
            buildJsonObject {
                put("type", "socks")
                put("tag", tag)
                put("server", LOCALHOST)
                put("server_port", ports.socksPort)
                put("version", "5")
                if (pluginGuardsLoopback(profile.outbound)) {
                    put("username", LocalProxyAuth.USER)
                    put("password", LocalProxyAuth.password)
                }
            }
        } else {
            outbound(profile.outbound, settings, tag)
        }
    }

    private fun pluginMappingInbound(profile: Profile, ports: PluginPorts): JsonObject =
        buildJsonObject {
            if (needsSocksMapping(profile.outbound)) {
                put("type", "mixed")
                put("tag", pluginMappingTag(profile.id))
                put("listen", LOCALHOST)
                put("listen_port", ports.mappingPort)
                if (pluginGuardsLoopback(profile.outbound)) sessionUsers()
            } else {
                put("type", "direct")
                put("tag", pluginMappingTag(profile.id))
                put("listen", LOCALHOST)
                put("listen_port", ports.mappingPort)
                put("override_address", profile.outbound.server)
                put("override_port", profile.outbound.serverPort)
            }
        }

    private fun pluginMappingTag(profileId: String): String = "plugin-map-$profileId"

    private fun needsSocksMapping(outbound: Outbound): Boolean = when (outbound) {
        is Outbound.Olcrtc -> true
        is Outbound.Vless -> PluginSession.needsXray(outbound)
        else -> false
    }

    internal fun pluginGuardsLoopback(outbound: Outbound): Boolean = outbound !is Outbound.Olcrtc

    private fun outbound(o: Outbound, settings: Settings, tag: String): JsonObject = buildJsonObject {
        put("tag", tag)
        put("server", o.server)
        put("server_port", o.serverPort)
        when (o) {
            is Outbound.Vless -> {
                if (PluginSession.needsXray(o)) {
                    error("VLESS ${o.transport?.type ?: o.encryption} требует внешний процесс — используйте pluginOrDirect")
                }
                put("type", "vless")
                put("uuid", o.uuid)
                val vlessTransport = transport(o.transport)
                if (o.flow.isNotEmpty() && vlessTransport == null) put("flow", o.flow)
                put("packet_encoding", "xudp")
                tls(o.tls, settings, o.server, defaultUtls = true)?.let { put("tls", it) }
                vlessTransport?.let { put("transport", it) }
                if (settings.tcpFastOpen) tcpFastOpen()
                if (settings.mux && o.flow.isEmpty()) put("multiplex", multiplex())
            }
            is Outbound.Vmess -> {
                put("type", "vmess")
                put("uuid", o.uuid)
                put("security", o.security)
                put("alter_id", o.alterId)
                tls(o.tls, settings, o.server, defaultUtls = true)?.let { put("tls", it) }
                transport(o.transport)?.let { put("transport", it) }
                if (settings.tcpFastOpen) tcpFastOpen()
                if (settings.mux) put("multiplex", multiplex())
            }
            is Outbound.Trojan -> {
                put("type", "trojan")
                put("password", o.password)
                tls(o.tls, settings, o.server, defaultUtls = true)?.let { put("tls", it) }
                transport(o.transport)?.let { put("transport", it) }
                if (settings.tcpFastOpen) tcpFastOpen()
                if (settings.mux) put("multiplex", multiplex())
            }
            is Outbound.Shadowsocks -> {
                put("type", "shadowsocks")
                put("method", o.method)
                put("password", o.password)
                if (o.plugin.isNotEmpty()) {
                    put("plugin", o.plugin)
                    if (o.pluginOpts.isNotEmpty()) put("plugin_opts", o.pluginOpts)
                }
                if (settings.mux && o.method.startsWith("2022-blake3-")) put("multiplex", multiplex())
            }
            is Outbound.Hysteria2 -> {
                put("type", "hysteria2")
                put("password", o.password)
                if (o.obfsType.isNotEmpty() && o.obfsPassword.isNotEmpty()) {
                    putJsonObject("obfs") {
                        put("type", o.obfsType)
                        put("password", o.obfsPassword)
                    }
                }
                tls(o.tls, settings, o.server, defaultEnabled = true, quic = true)?.let { put("tls", it) }
                udpFragment()
            }
            is Outbound.Hysteria -> {
                put("type", "hysteria")
                put("up_mbps", if (o.upMbps > 0) o.upMbps else 10)
                put("down_mbps", if (o.downMbps > 0) o.downMbps else 50)
                if (o.authStr.isNotEmpty()) put("auth_str", o.authStr)
                if (o.obfs.isNotEmpty()) put("obfs", o.obfs)
                tls(o.tls, settings, o.server, defaultEnabled = true, quic = true)?.let { put("tls", it) }
                udpFragment()
            }
            is Outbound.Tuic -> {
                put("type", "tuic")
                put("uuid", o.uuid)
                put("password", o.password)
                put("congestion_control", o.congestionControl)
                put("udp_relay_mode", o.udpRelayMode)
                tls(o.tls, settings, o.server, defaultEnabled = true, quic = true)?.let { put("tls", it) }
                udpFragment()
            }
            is Outbound.WireGuard -> put("type", "wireguard")
            is Outbound.Naive, is Outbound.Mieru, is Outbound.Olcrtc ->
                error("${o.protocol} требует внешний процесс — используйте pluginOrDirect")
            is Outbound.Auto ->
                error("Auto-группа должна быть развёрнута до сборки конфига")
        }
    }

    private fun wireguardEndpoint(o: Outbound.WireGuard, tag: String, mtu: Int): JsonObject {
        require(o.awg == null) { "AmneziaWG должен запускаться отдельным движком Amnezia Go" }
        require(o.localAddresses.isNotEmpty()) {
            "WireGuard localAddresses не должен быть пустым"
        }
        return buildJsonObject {
            put("type", "wireguard")
            put("tag", tag)
            put("system", false)
            put("mtu", mtu)
            putJsonArray("address") { o.localAddresses.forEach { add(it) } }
            put("private_key", o.privateKey)
            putJsonArray("peers") {
                add(buildJsonObject {
                    put("address", o.server)
                    put("port", o.serverPort)
                    put("public_key", o.peerPublicKey)
                    if (o.preSharedKey.isNotEmpty()) put("pre_shared_key", o.preSharedKey)
                    putJsonArray("allowed_ips") {
                        o.allowedIps.ifEmpty { listOf("0.0.0.0/0", "::/0") }.forEach { add(it) }
                    }
                    if (o.persistentKeepalive > 0) put("persistent_keepalive_interval", o.persistentKeepalive)
                    if (o.reserved.size == 3) putJsonArray("reserved") { o.reserved.forEach { add(it) } }
                })
            }
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.tcpFastOpen() {
        put("tcp_fast_open", true)
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.udpFragment() {
        put("udp_fragment", true)
    }

    private fun tls(
        t: TlsSettings?,
        settings: Settings,
        serverHost: String,
        defaultEnabled: Boolean = false,
        defaultUtls: Boolean = false,
        quic: Boolean = false,
    ): JsonObject? {
        if (t == null) {
            return if (defaultEnabled) buildJsonObject {
                put("enabled", true)
                if (serverHost.isNotEmpty()) put("server_name", serverHost)
                if (settings.allowInsecure) put("insecure", true)
            } else null
        }
        if (!t.enabled) return null
        return buildJsonObject {
            put("enabled", true)
            val reality = t.reality
            val sni = settings.sniOverride.takeIf { it.isNotEmpty() && reality == null }
                ?: t.serverName.ifEmpty { serverHost }
            if (sni.isNotEmpty()) put("server_name", sni)
            if (t.insecure || settings.allowInsecure) put("insecure", true)
            if (defaultUtls && settings.fragment && reality == null) put("fragment", true)
            if (t.alpn.isNotEmpty()) putJsonArray("alpn") { t.alpn.forEach { add(it) } }
            val forced = settings.utlsFingerprint
            val fp = if (quic) {
                ""
            } else {
                t.utlsFingerprint.ifEmpty {
                    when {
                        reality != null -> forced.takeIf { it.isNotEmpty() && it != UTLS_OFF } ?: "chrome"
                        defaultUtls && forced != UTLS_OFF -> forced.ifEmpty { "chrome" }
                        else -> ""
                    }
                }
            }
            if (fp.isNotEmpty()) {
                putJsonObject("utls") { put("enabled", true); put("fingerprint", fp) }
            }
            if (reality != null && !quic) {
                putJsonObject("reality") {
                    put("enabled", true)
                    put("public_key", reality.publicKey)
                    if (reality.shortId.isNotEmpty()) put("short_id", reality.shortId)
                }
            }
        }
    }

    private fun transport(t: TransportSettings?): JsonObject? {
        if (t == null) return null
        return when (t.type.lowercase()) {
            "ws" -> buildJsonObject {
                put("type", "ws")
                if (t.path.isNotEmpty()) put("path", t.path)
                if (t.host.isNotEmpty()) putJsonObject("headers") { put("Host", t.host) }
            }
            "httpupgrade" -> buildJsonObject {
                put("type", "httpupgrade")
                if (t.host.isNotEmpty()) put("host", t.host)
                if (t.path.isNotEmpty()) put("path", t.path)
            }
            "grpc" -> buildJsonObject {
                put("type", "grpc")
                if (t.serviceName.isNotEmpty()) put("service_name", t.serviceName)
            }
            "http", "h2" -> buildJsonObject {
                put("type", "http")
                if (t.host.isNotEmpty()) putJsonArray("host") { add(t.host) }
                if (t.path.isNotEmpty()) put("path", t.path)
            }
            else -> null
        }
    }

    private fun multiplex(): JsonObject = buildJsonObject {
        put("enabled", true)
        put("protocol", "h2mux")
        put("max_connections", 4)
        put("padding", true)
    }

    private fun urltest(nodeTags: List<String>, url: String, interval: String = ""): JsonObject = buildJsonObject {
        put("type", "urltest")
        put("tag", TAG_AUTO)
        putJsonArray("outbounds") { nodeTags.forEach { add(it) } }
        put("url", url.ifBlank { "https://www.gstatic.com/generate_204" })
        put("interval", normalizeUrlTestInterval(interval))
        put("tolerance", 150)
        put("idle_timeout", "30m")
        put("interrupt_exist_connections", false)
    }

    internal fun normalizeUrlTestInterval(raw: String): String {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return "3m"
        val seconds = when {
            t.endsWith("ms") -> t.dropLast(2).toLongOrNull()?.div(1000L)
            t.endsWith("s") -> t.dropLast(1).toLongOrNull()
            t.endsWith("m") -> t.dropLast(1).toLongOrNull()?.times(60L)
            t.endsWith("h") -> t.dropLast(1).toLongOrNull()?.times(3600L)
            else -> t.toLongOrNull()
        } ?: return "3m"
        val clamped = seconds.coerceIn(60L, 1800L)
        return if (clamped % 60L == 0L) "${clamped / 60L}m" else "${clamped}s"
    }

    private fun selector(nodeTags: List<String>): JsonObject = buildJsonObject {
        put("type", "selector")
        put("tag", TAG_PROXY)
        putJsonArray("outbounds") {
            add(TAG_AUTO)
            nodeTags.forEach { add(it) }
        }
        put("default", TAG_AUTO)
        put("interrupt_exist_connections", true)
    }

    private fun route(
        settings: Settings,
        pluginMappingTags: List<String> = emptyList(),
        rootDnsTags: List<String> = emptyList(),
    ): JsonObject = buildJsonObject {
        val customUrls = settings.customRuleSets.map { it.trim() }.filter { it.startsWith("http") }
        val customTags = customUrls.indices.map { "custom-$it" }
        val globalMode = settings.routingMode == RoutingMode.GLOBAL
        val selectiveMode = settings.routingMode == RoutingMode.SELECTIVE
        val ruDirectActive = settings.ruDirect && !globalMode && !selectiveMode
        val customDirectActive = customUrls.isNotEmpty() && !globalMode && !selectiveMode
        val customProxyActive = customUrls.isNotEmpty() && selectiveMode
        val hasRuleSets = ruDirectActive || customDirectActive || customProxyActive
        putJsonObject("default_domain_resolver") {
            put("server", TAG_DNS_DIRECT)
            put("strategy", serverDialStrategy(settings))
        }
        putJsonArray("rules") {
            if (pluginMappingTags.isNotEmpty()) {
                add(buildJsonObject {
                    putJsonArray("inbound") { pluginMappingTags.forEach { add(it) } }
                    put("outbound", TAG_DIRECT)
                })
            }
            if (rootDnsTags.isNotEmpty()) {
                add(buildJsonObject {
                    putJsonArray("inbound") { rootDnsTags.forEach { add(it) } }
                    put("action", "hijack-dns")
                })
            }
            if (settings.dnsRouting) {
                add(buildJsonObject {
                    put("port", 53)
                    put("action", "hijack-dns")
                })
                add(buildJsonObject {
                    put("protocol", "dns")
                    put("action", "hijack-dns")
                })
            }
            add(buildJsonObject {
                putJsonArray("ip_cidr") { add("224.0.0.0/3"); add("ff00::/8") }
                putJsonArray("source_ip_cidr") { add("224.0.0.0/3"); add("ff00::/8") }
                put("action", "reject")
            })
            add(buildJsonObject {
                putJsonArray("ip_cidr") { add("192.0.2.0/24") }
                put("action", "reject")
            })
            val proxyAddresses = ProxyAddressRoutes.hostRoutes(settings.proxyIpAddresses)
            if (proxyAddresses.isNotEmpty()) {
                add(buildJsonObject {
                    putJsonArray("ip_cidr") {
                        proxyAddresses.forEach { add("${it.address}/${it.prefixLength}") }
                    }
                    put("outbound", TAG_PROXY)
                })
            }
            if (settings.bypassLan && settings.routingMode != RoutingMode.GLOBAL) {
                add(buildJsonObject {
                    put("ip_is_private", true)
                    put("outbound", TAG_DIRECT)
                })
            }
            if (ruDirectActive) {
                add(buildJsonObject {
                    putJsonArray("domain_suffix") {
                        RU_DIRECT_SUFFIXES.forEach { add(it) }
                    }
                    put("outbound", TAG_DIRECT)
                })
                add(buildJsonObject {
                    putJsonArray("rule_set") { add("geoip-ru"); add("geosite-category-ru") }
                    put("outbound", TAG_DIRECT)
                })
            }
            if (customDirectActive) {
                add(buildJsonObject {
                    putJsonArray("rule_set") { customTags.forEach { add(it) } }
                    put("outbound", TAG_DIRECT)
                })
            }
            if (customProxyActive) {
                add(buildJsonObject {
                    putJsonArray("rule_set") { customTags.forEach { add(it) } }
                    put("outbound", TAG_PROXY)
                })
            }
        }
        if (hasRuleSets) {
            putJsonArray("rule_set") {
                if (ruDirectActive) {
                    add(ruleSet("geoip-ru", "https://raw.githubusercontent.com/SagerNet/sing-geoip/rule-set/geoip-ru.srs"))
                    add(ruleSet("geosite-category-ru", "https://raw.githubusercontent.com/SagerNet/sing-geosite/rule-set/geosite-category-ru.srs"))
                }
                customUrls.forEachIndexed { i, url -> add(ruleSet(customTags[i], url)) }
            }
        }
        put("final", if (selectiveMode) TAG_DIRECT else TAG_PROXY)
        put("auto_detect_interface", true)
    }

    private fun ruleSet(tag: String, url: String): JsonObject = buildJsonObject {
        put("type", "remote")
        put("tag", tag)
        put("format", "binary")
        put("url", url)
        put("download_detour", TAG_PROXY)
        put("update_interval", "30d")
    }

    private fun experimental(): JsonObject =
        buildJsonObject {
            putJsonObject("cache_file") {
                put("enabled", true)
                put("path", "cache.db")
                put("store_rdrc", true)
            }
        }

    private val RU_DIRECT_SUFFIXES = listOf(".ru", ".su", ".xn--p1ai")

    private val SUPPORTED_TUN_STACKS = setOf("gvisor", "system", "mixed")

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private val PrettyJson = kotlinx.serialization.json.Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        encodeDefaults = true
    }
}
