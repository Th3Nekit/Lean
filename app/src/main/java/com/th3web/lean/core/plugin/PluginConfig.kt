package com.th3web.lean.core.plugin

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import com.th3web.lean.core.LocalProxyAuth
import com.th3web.lean.core.SingBoxConfig
import com.th3web.lean.data.Settings
import com.th3web.lean.data.model.Outbound

internal object PluginConfig {
    private val json = kotlinx.serialization.json.Json { prettyPrint = true }

    fun forMieru(
        outbound: Outbound.Mieru,
        localPort: Int,
        mappedHost: String,
        mappedPort: Int,
    ): String {
        val config = buildJsonObject {
            put("activeProfile", "default")
            put("socks5Port", localPort)
            put("loggingLevel", "WARN")
            putJsonArray("socks5Authentication") {
                add(
                    buildJsonObject {
                        put("user", LocalProxyAuth.USER)
                        put("password", LocalProxyAuth.password)
                    },
                )
            }
            putJsonArray("profiles") {
                add(
                    buildJsonObject {
                        put("profileName", "default")
                        putJsonObject("user") {
                            put("name", outbound.username)
                            put("password", outbound.password)
                        }
                        putJsonArray("servers") {
                            add(
                                buildJsonObject {
                                    put("ipAddress", mappedHost)
                                    putJsonArray("portBindings") {
                                        add(
                                            buildJsonObject {
                                                put("port", mappedPort)
                                                put("protocol", transportOf(outbound))
                                            },
                                        )
                                    }
                                },
                            )
                        }
                        if (transportOf(outbound) == "UDP") put("mtu", outbound.mtu)
                    },
                )
            }
        }
        return json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), config)
    }

    private fun transportOf(outbound: Outbound.Mieru): String =
        if (outbound.transport.equals("UDP", ignoreCase = true)) "UDP" else "TCP"

    fun forNaive(
        outbound: Outbound.Naive,
        localPort: Int,
        mappedHost: String,
        mappedPort: Int,
    ): String {
        val sniName = outbound.sni.ifBlank { outbound.server }
        val useName = outbound.sni.isNotBlank() || !isIpLiteral(outbound.server)
        val uriHost = if (useName) wrapIpv6(sniName) else wrapIpv6(mappedHost)

        val config = buildJsonObject {
            if (useName) put("host-resolver-rules", "MAP $sniName ${wrapIpv6(mappedHost)}")
            put("listen", "socks://${LocalProxyAuth.USER}:${LocalProxyAuth.password}@$LOCALHOST:$localPort")
            put("proxy", proxyUri(outbound, uriHost, mappedPort))
            if (outbound.extraHeaders.isNotBlank()) {
                put("extra-headers", outbound.extraHeaders.split("\n").joinToString("\r\n"))
            }
            if (outbound.insecureConcurrency > 0) {
                put("insecure-concurrency", outbound.insecureConcurrency)
            }
        }
        return json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), config)
    }

    fun forOlcrtc(
        outbound: Outbound.Olcrtc,
        localPort: Int,
        mappedHost: String,
        mappedPort: Int,
        dataDir: String,
    ): String = buildString {
        appendLine("mode: cnc")
        appendLine("auth:")
        appendLine("  provider: ${yaml(outbound.provider)}")
        appendLine("room:")
        appendLine("  id: ${yaml(outbound.roomId)}")
        appendLine("crypto:")
        appendLine("  key: ${yaml(outbound.key)}")
        appendLine("net:")
        appendLine("  transport: ${yaml(outbound.transport)}")
        appendLine("  dns: ${yaml(OLCRTC_DNS)}")
        appendLine("socks:")
        appendLine("  host: ${yaml(LOCALHOST)}")
        appendLine("  port: $localPort")
        appendLine("  proxy_addr: ${yaml(mappedHost)}")
        appendLine("  proxy_port: $mappedPort")
        olcrtcTuning(outbound).forEach { (block, entries) ->
            appendLine("$block:")
            entries.forEach { (key, value) -> appendLine("  $key: ${yaml(value)}") }
        }
        appendLine("data: ${yaml(dataDir)}")
        append("debug: false")
    }

    private fun olcrtcTuning(outbound: Outbound.Olcrtc): Map<String, Map<String, String>> {
        val grouped = linkedMapOf<String, MutableMap<String, String>>()
        outbound.options.forEach { (rawKey, value) ->
            val target = OLCRTC_OPTION_FIELDS[rawKey.lowercase()] ?: return@forEach
            val block = target.substringBefore('.')
            val field = target.substringAfter('.')
            grouped.getOrPut(block) { linkedMapOf() }[field] = value
        }
        return grouped
    }

    private val OLCRTC_OPTION_FIELDS = mapOf(
        "vp8-fps" to "vp8.fps",
        "vp8-batch" to "vp8.batch_size",
        "fps" to "sei.fps",
        "batch" to "sei.batch_size",
        "frag" to "sei.fragment_size",
        "ack-ms" to "sei.ack_timeout_ms",
        "video-w" to "video.width",
        "video-h" to "video.height",
        "video-fps" to "video.fps",
        "video-bitrate" to "video.bitrate",
        "video-hw" to "video.hw",
        "video-codec" to "video.codec",
        "video-qr-size" to "video.qr_size",
        "video-qr-recovery" to "video.qr_recovery",
        "video-tile-module" to "video.tile_module",
        "video-tile-rs" to "video.tile_rs",
    )

    fun forXray(
        outbound: Outbound.Vless,
        localPort: Int,
        mappedHost: String,
        mappedPort: Int,
        settings: Settings = Settings(),
    ): String {
        val config = buildJsonObject {
            putJsonObject("log") { put("loglevel", "warning") }
            xrayPolicy()
            putJsonArray("inbounds") {
                add(
                    buildJsonObject {
                        put("tag", "in")
                        put("listen", LOCALHOST)
                        put("port", localPort)
                        put("protocol", "socks")
                        putJsonObject("settings") {
                            xraySocksAuth()
                            put("udp", true)
                            put("ip", LOCALHOST)
                        }
                        putJsonObject("sniffing") { put("enabled", false) }
                    },
                )
            }
            putJsonArray("outbounds") {
                add(xrayVlessOutbound(outbound, XRAY_EGRESS_TAG, settings = settings))
                add(xrayEgressOutbound(XRAY_EGRESS_TAG, mappedHost, mappedPort))
            }
        }
        return json.encodeToString(JsonObject.serializer(), config)
    }

    internal data class XrayEntry(
        val outbound: Outbound.Vless,
        val localPort: Int,
        val mappedPort: Int,
    )

    fun forXrayGroup(
        entries: List<XrayEntry>,
        mappedHost: String,
        settings: Settings = Settings(),
    ): String {
        val config = buildJsonObject {
            putJsonObject("log") { put("loglevel", "warning") }
            xrayPolicy()
            putJsonArray("inbounds") {
                entries.forEachIndexed { index, entry ->
                    add(
                        buildJsonObject {
                            put("tag", "in-$index")
                            put("listen", LOCALHOST)
                            put("port", entry.localPort)
                            put("protocol", "socks")
                            putJsonObject("settings") {
                                xraySocksAuth()
                                put("udp", true)
                                put("ip", LOCALHOST)
                            }
                            putJsonObject("sniffing") { put("enabled", false) }
                        },
                    )
                }
            }
            putJsonArray("outbounds") {
                entries.forEachIndexed { index, entry ->
                    add(
                        xrayVlessOutbound(
                            entry.outbound,
                            "$XRAY_EGRESS_TAG-$index",
                            tag = "proxy-$index",
                            settings = settings,
                        ),
                    )
                    add(xrayEgressOutbound("$XRAY_EGRESS_TAG-$index", mappedHost, entry.mappedPort))
                }
            }
            putJsonObject("routing") {
                putJsonArray("rules") {
                    entries.indices.forEach { index ->
                        add(
                            buildJsonObject {
                                put("type", "field")
                                putJsonArray("inboundTag") { add("in-$index") }
                                put("outboundTag", "proxy-$index")
                            },
                        )
                    }
                }
            }
        }
        return json.encodeToString(JsonObject.serializer(), config)
    }

    fun forXrayProbe(
        outbound: Outbound.Vless,
        localPort: Int,
        settings: Settings = Settings(),
    ): String {
        val config = buildJsonObject {
            putJsonObject("log") { put("loglevel", "warning") }
            putJsonArray("inbounds") {
                add(
                    buildJsonObject {
                        put("tag", "in")
                        put("listen", LOCALHOST)
                        put("port", localPort)
                        put("protocol", "socks")
                        putJsonObject("settings") {
                            xraySocksAuth()
                            put("udp", false)
                            put("ip", LOCALHOST)
                        }
                        putJsonObject("sniffing") { put("enabled", false) }
                    },
                )
            }
            putJsonArray("outbounds") { add(xrayVlessOutbound(outbound, egressTag = null, settings = settings)) }
        }
        return json.encodeToString(JsonObject.serializer(), config)
    }

    private fun JsonObjectBuilder.xrayPolicy() {
        putJsonObject("policy") {
            putJsonObject("levels") {
                putJsonObject("0") {
                    put("handshake", XRAY_HANDSHAKE_SEC)
                    put("connIdle", XRAY_CONN_IDLE_SEC)
                    put("uplinkOnly", XRAY_UPLINK_ONLY_SEC)
                    put("downlinkOnly", XRAY_DOWNLINK_ONLY_SEC)
                }
            }
        }
    }

    private fun xrayEgressOutbound(tag: String, mappedHost: String, mappedPort: Int): JsonObject =
        buildJsonObject {
            put("tag", tag)
            put("protocol", "socks")
            putJsonObject("settings") {
                putJsonArray("servers") {
                    add(
                        buildJsonObject {
                            put("address", mappedHost)
                            put("port", mappedPort)
                            xraySocksUsers()
                        },
                    )
                }
            }
            putJsonObject("streamSettings") {
                putJsonObject("sockopt") {
                    xrayKeepAliveSockopt()
                }
            }
        }

    private fun JsonObjectBuilder.xrayKeepAliveSockopt() {
        put("tcpKeepAliveIdle", XRAY_TCP_KEEPALIVE_IDLE_SEC)
        put("tcpKeepAliveInterval", XRAY_TCP_KEEPALIVE_INTERVAL_SEC)
        put("tcpNoDelay", true)
    }

    private fun JsonObjectBuilder.xraySocksAuth() {
        put("auth", "password")
        putJsonArray("accounts") {
            add(
                buildJsonObject {
                    put("user", LocalProxyAuth.USER)
                    put("pass", LocalProxyAuth.password)
                },
            )
        }
    }

    private fun JsonObjectBuilder.xraySocksUsers() {
        putJsonArray("users") {
            add(
                buildJsonObject {
                    put("user", LocalProxyAuth.USER)
                    put("pass", LocalProxyAuth.password)
                },
            )
        }
    }

    private fun xrayVlessOutbound(
        o: Outbound.Vless,
        egressTag: String?,
        tag: String = "proxy",
        settings: Settings = Settings(),
    ): JsonObject =
        buildJsonObject {
            put("tag", tag)
            put("protocol", "vless")
            putJsonObject("settings") {
                putJsonArray("vnext") {
                    add(
                        buildJsonObject {
                            put("address", o.server)
                            put("port", o.serverPort)
                            putJsonArray("users") {
                                add(
                                    buildJsonObject {
                                        put("id", o.uuid)
                                        put("encryption", o.encryption.ifBlank { "none" })
                                        if (o.flow.isNotBlank() && xrayNetwork(o) == "tcp") {
                                            put("flow", o.flow)
                                        }
                                    },
                                )
                            }
                        },
                    )
                }
            }
            put("streamSettings", xrayStreamSettings(o, egressTag, settings))
        }

    private fun xrayStreamSettings(
        o: Outbound.Vless,
        egressTag: String?,
        settings: Settings = Settings(),
    ): JsonObject {
        val network = xrayNetwork(o)
        val tls = o.tls
        val security = when {
            tls == null || !tls.enabled -> "none"
            tls.reality != null -> "reality"
            else -> "tls"
        }
        val realServerName = tls?.serverName?.ifBlank { o.server }.orEmpty()
        val sniOverride = settings.sniOverride.trim().takeIf { it.isNotEmpty() && security == "tls" }
        val serverName = sniOverride ?: realServerName
        val forcedFp = settings.utlsFingerprint.trim()
        return buildJsonObject {
            put("network", network)
            put("security", security)
            when (security) {
                "tls" -> putJsonObject("tlsSettings") {
                    put("serverName", serverName)
                    if (sniOverride != null && realServerName.isNotBlank() &&
                        !realServerName.equals(sniOverride, ignoreCase = true)
                    ) {
                        put("verifyPeerCertByName", realServerName)
                    }
                    val fp = tls?.utlsFingerprint?.takeIf { it.isNotBlank() }
                        ?: when {
                            forcedFp == SingBoxConfig.UTLS_OFF -> ""
                            forcedFp.isNotBlank() -> forcedFp
                            else -> "chrome"
                        }
                    if (fp.isNotBlank()) put("fingerprint", fp)
                    val alpn = resolveXrayAlpn(tls?.alpn.orEmpty(), network, egressTag != null)
                    if (alpn.isNotEmpty()) {
                        putJsonArray("alpn") { alpn.forEach { add(it) } }
                    }
                }
                "reality" -> putJsonObject("realitySettings") {
                    put("serverName", serverName)
                    put("publicKey", tls?.reality?.publicKey.orEmpty())
                    put("shortId", tls?.reality?.shortId.orEmpty())
                    put("spiderX", tls?.reality?.spiderX.orEmpty())
                    val fp = tls?.utlsFingerprint?.takeIf { it.isNotBlank() }
                        ?: forcedFp.takeIf { it.isNotBlank() && it != SingBoxConfig.UTLS_OFF }
                        ?: "chrome"
                    put("fingerprint", fp)
                }
            }
            when (network) {
                "xhttp" -> put("xhttpSettings", xhttpSettings(o, egressTag))
                "ws" -> putJsonObject("wsSettings") {
                    put("path", o.transport?.path.orEmpty().ifEmpty { "/" })
                    o.transport?.host?.takeIf { it.isNotBlank() }?.let { put("host", it) }
                }
                "httpupgrade" -> putJsonObject("httpupgradeSettings") {
                    put("path", o.transport?.path.orEmpty().ifEmpty { "/" })
                    o.transport?.host?.takeIf { it.isNotBlank() }?.let { put("host", it) }
                }
                "grpc" -> putJsonObject("grpcSettings") {
                    put("serviceName", o.transport?.serviceName.orEmpty())
                }
                "h2" -> putJsonObject("httpSettings") {
                    put("path", o.transport?.path.orEmpty().ifEmpty { "/" })
                    o.transport?.host?.takeIf { it.isNotBlank() }?.let {
                        putJsonArray("host") { add(it) }
                    }
                }
            }
            putJsonObject("sockopt") {
                if (egressTag != null) put("dialerProxy", egressTag)
                xrayKeepAliveSockopt()
            }
        }
    }

    private fun resolveXrayAlpn(
        configured: List<String>,
        network: String,
        viaTcpEgress: Boolean,
    ): List<String> {
        val filtered = if (viaTcpEgress) {
            configured.filterNot { it.equals("h3", ignoreCase = true) }
        } else {
            configured
        }
        return if (filtered.isEmpty() && network == "xhttp") XHTTP_DEFAULT_ALPN else filtered
    }

    private fun xhttpSettings(
        o: Outbound.Vless,
        egressTag: String?,
    ): JsonObject {
        val t = o.transport
        val parsedExtra = t?.extra?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        }
        val flatExtra = parsedExtra?.let(::flattenNestedExtra)
        val host = t?.host?.takeIf { it.isNotBlank() }
            ?: flatExtra?.stringValue("host")?.takeIf { it.isNotBlank() }
            ?: o.tls?.serverName?.takeIf { it.isNotBlank() }
            ?: o.server
        val path = t?.path.orEmpty().ifEmpty { flatExtra?.stringValue("path").orEmpty() }.ifEmpty { "/" }
        val mode = t?.mode?.takeIf { it.isNotBlank() }
            ?: flatExtra?.stringValue("mode")?.takeIf { it.isNotBlank() }
        val existingXmux = flatExtra?.get("xmux") as? JsonObject
        return buildJsonObject {
            put("path", path)
            put("host", host)
            if (mode != null) put("mode", mode)
            flatExtra?.forEach { (key, value) ->
                when {
                    key == "path" || key == "host" || key == "mode" || key == "xmux" -> Unit
                    key == "downloadSettings" && value is JsonObject -> {
                        put(key, patchDownloadSettings(value, egressTag))
                    }
                    else -> put(key, value)
                }
            }
            put("xmux", enrichXmux(existingXmux, isPacketUp = mode.equals("packet-up", ignoreCase = true)))
        }
    }

    private fun flattenNestedExtra(raw: JsonObject): JsonObject {
        val nested = raw["extra"] as? JsonObject ?: return raw
        val merged = linkedMapOf<String, JsonElement>()
        nested.forEach { (key, value) -> if (key != "extra") merged[key] = value }
        raw.forEach { (key, value) -> if (key != "extra") merged[key] = value }
        return JsonObject(merged)
    }

    private fun enrichXmux(existing: JsonObject?, isPacketUp: Boolean): JsonObject = buildJsonObject {
        val singleClamp = isPacketUp && isSingleConnectionClamp(existing?.stringValue("maxConnections"))
        existing?.forEach { (key, value) ->
            if (!(singleClamp && key == "maxConnections")) put(key, value)
        }
        val hasMaxConnections = !singleClamp && existing?.hasPositiveXmuxValue("maxConnections") == true
        val hasMaxConcurrency = existing?.hasPositiveXmuxValue("maxConcurrency") == true
        if (!hasMaxConnections && !hasMaxConcurrency) {
            put(
                "maxConcurrency",
                if (isPacketUp) XHTTP_PACKET_UP_MAX_CONCURRENCY else XHTTP_DEFAULT_MAX_CONCURRENCY,
            )
        }
        if (existing?.hasPositiveXmuxValue("hMaxRequestTimes") != true) {
            put("hMaxRequestTimes", XHTTP_DEFAULT_H_MAX_REQUESTS)
        }
        if (existing?.hasPositiveXmuxValue("hMaxReusableSecs") != true) {
            put("hMaxReusableSecs", XHTTP_DEFAULT_H_MAX_REUSABLE_SECS)
        }
        if (existing?.hasPositiveIntValue("hKeepAlivePeriod") != true) {
            put("hKeepAlivePeriod", XHTTP_DEFAULT_H_KEEPALIVE_SEC)
        }
    }

    private fun isSingleConnectionClamp(raw: String?): Boolean {
        val value = raw?.trim() ?: return false
        if (value.isEmpty()) return false
        val parts = value.split('-')
        return when (parts.size) {
            1 -> parts[0].trim().toIntOrNull() == 1
            2 -> (parts[1].trim().toIntOrNull() ?: Int.MAX_VALUE) <= 1
            else -> false
        }
    }

    private fun JsonObject.stringValue(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.hasPositiveXmuxValue(key: String): Boolean {
        val raw = stringValue(key)?.trim() ?: return false
        if (raw.isEmpty() || raw == "0" || raw == "0-0") return false
        return true
    }

    private fun JsonObject.hasPositiveIntValue(key: String): Boolean {
        val raw = stringValue(key)?.trim() ?: return false
        return (raw.toIntOrNull() ?: 0) > 0
    }

    private fun patchDownloadSettings(
        settings: JsonObject,
        egressTag: String?,
    ): JsonObject = buildJsonObject {
        settings.forEach { (key, value) ->
            when {
                key == "sockopt" -> Unit
                key == "tlsSettings" && value is JsonObject ->
                    put(key, sanitizeDownloadTlsSettings(value, stripH3 = egressTag != null))
                else -> put(key, value)
            }
        }
        putJsonObject("sockopt") {
            (settings["sockopt"] as? JsonObject)
                ?.forEach { (key, value) ->
                    if (key != "dialerProxy" && key != "tcpKeepAliveIdle" &&
                        key != "tcpKeepAliveInterval" && key != "tcpNoDelay"
                    ) {
                        put(key, value)
                    }
                }
            if (egressTag != null) put("dialerProxy", egressTag)
            xrayKeepAliveSockopt()
        }
    }

    private fun sanitizeDownloadTlsSettings(tls: JsonObject, stripH3: Boolean): JsonObject {
        val alpn = tls["alpn"] as? JsonArray
        val effectiveAlpn = if (stripH3 && alpn != null) {
            alpn.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                .filterNot { it.equals("h3", ignoreCase = true) }
                .ifEmpty { XHTTP_DEFAULT_ALPN }
        } else {
            null
        }
        return buildJsonObject {
            tls.forEach { (key, value) ->
                when (key) {
                    "allowInsecure" -> Unit
                    "alpn" -> if (effectiveAlpn == null) put(key, value)
                    else -> put(key, value)
                }
            }
            if (effectiveAlpn != null) {
                putJsonArray("alpn") { effectiveAlpn.forEach { add(it) } }
            }
        }
    }

    private fun xrayNetwork(o: Outbound.Vless): String = when (o.transport?.type?.lowercase()) {
        "xhttp", "splithttp" -> "xhttp"
        "ws" -> "ws"
        "httpupgrade" -> "httpupgrade"
        "grpc" -> "grpc"
        "http", "h2" -> "h2"
        else -> "tcp"
    }

    private fun yaml(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun proxyUri(outbound: Outbound.Naive, host: String, port: Int): String {
        val scheme = if (outbound.proto.equals("quic", ignoreCase = true)) "quic" else "https"
        val credentials = buildString {
            if (outbound.username.isNotBlank()) {
                append(encode(outbound.username))
                if (outbound.password.isNotBlank()) append(':').append(encode(outbound.password))
                append('@')
            }
        }
        return "$scheme://$credentials$host:$port"
    }

    private fun wrapIpv6(host: String): String =
        if (host.contains(':') && !host.startsWith("[")) "[$host]" else host

    private fun isIpLiteral(host: String): Boolean {
        if (host.isBlank()) return false
        if (host.contains(':')) return true
        val parts = host.split('.')
        return parts.size == 4 && parts.all { part ->
            part.isNotEmpty() && part.all(Char::isDigit) && part.toIntOrNull()?.let { it in 0..255 } == true
        }
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    const val LOCALHOST = "127.0.0.1"

    private const val OLCRTC_DNS = "8.8.8.8:53"

    private const val XRAY_EGRESS_TAG = "core-egress"

    private const val XRAY_HANDSHAKE_SEC = 10
    private const val XRAY_CONN_IDLE_SEC = 180
    private const val XRAY_UPLINK_ONLY_SEC = 2
    private const val XRAY_DOWNLINK_ONLY_SEC = 5

    private const val XRAY_TCP_KEEPALIVE_IDLE_SEC = 20
    private const val XRAY_TCP_KEEPALIVE_INTERVAL_SEC = 10

    private val XHTTP_DEFAULT_ALPN = listOf("h2", "http/1.1")
    private const val XHTTP_DEFAULT_MAX_CONCURRENCY = "16-32"
    private const val XHTTP_PACKET_UP_MAX_CONCURRENCY = "8-16"
    private const val XHTTP_DEFAULT_H_MAX_REQUESTS = "400-700"
    private const val XHTTP_DEFAULT_H_MAX_REUSABLE_SECS = "180-360"
    private const val XHTTP_DEFAULT_H_KEEPALIVE_SEC = 15
}
