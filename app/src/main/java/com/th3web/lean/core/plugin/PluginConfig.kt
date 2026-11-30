package com.th3web.lean.core.plugin

import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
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
            put("listen", "socks://$LOCALHOST:$localPort")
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
                            put("auth", "noauth")
                            put("udp", true)
                            put("ip", LOCALHOST)
                        }
                        putJsonObject("sniffing") { put("enabled", false) }
                    },
                )
            }
            putJsonArray("outbounds") {
                add(xrayVlessOutbound(outbound, XRAY_EGRESS_TAG))
                add(
                    buildJsonObject {
                        put("tag", XRAY_EGRESS_TAG)
                        put("protocol", "socks")
                        putJsonObject("settings") {
                            putJsonArray("servers") {
                                add(
                                    buildJsonObject {
                                        put("address", mappedHost)
                                        put("port", mappedPort)
                                    },
                                )
                            }
                        }
                    },
                )
            }
        }
        return json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), config)
    }

    internal data class XrayEntry(
        val outbound: Outbound.Vless,
        val localPort: Int,
        val mappedPort: Int,
    )

    fun forXrayGroup(entries: List<XrayEntry>, mappedHost: String): String {
        val config = buildJsonObject {
            putJsonObject("log") { put("loglevel", "warning") }
            putJsonArray("inbounds") {
                entries.forEachIndexed { index, entry ->
                    add(
                        buildJsonObject {
                            put("tag", "in-$index")
                            put("listen", LOCALHOST)
                            put("port", entry.localPort)
                            put("protocol", "socks")
                            putJsonObject("settings") {
                                put("auth", "noauth")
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
                    add(xrayVlessOutbound(entry.outbound, "$XRAY_EGRESS_TAG-$index", tag = "proxy-$index"))
                    add(
                        buildJsonObject {
                            put("tag", "$XRAY_EGRESS_TAG-$index")
                            put("protocol", "socks")
                            putJsonObject("settings") {
                                putJsonArray("servers") {
                                    add(
                                        buildJsonObject {
                                            put("address", mappedHost)
                                            put("port", entry.mappedPort)
                                        },
                                    )
                                }
                            }
                        },
                    )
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
        return json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), config)
    }

    fun forXrayProbe(outbound: Outbound.Vless, localPort: Int): String {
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
                            put("auth", "noauth")
                            put("udp", false)
                            put("ip", LOCALHOST)
                        }
                        putJsonObject("sniffing") { put("enabled", false) }
                    },
                )
            }
            putJsonArray("outbounds") { add(xrayVlessOutbound(outbound, egressTag = null)) }
        }
        return json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), config)
    }

    private fun xrayVlessOutbound(
        o: Outbound.Vless,
        egressTag: String?,
        tag: String = "proxy",
    ): kotlinx.serialization.json.JsonObject =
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
            put("streamSettings", xrayStreamSettings(o, egressTag))
        }

    private fun xrayStreamSettings(
        o: Outbound.Vless,
        egressTag: String?,
    ): kotlinx.serialization.json.JsonObject {
        val network = xrayNetwork(o)
        val tls = o.tls
        val security = when {
            tls == null || !tls.enabled -> "none"
            tls.reality != null -> "reality"
            else -> "tls"
        }
        val serverName = tls?.serverName?.ifBlank { o.server }.orEmpty()
        return buildJsonObject {
            put("network", network)
            put("security", security)
            when (security) {
                "tls" -> putJsonObject("tlsSettings") {
                    put("serverName", serverName)
                    put("allowInsecure", tls?.insecure == true)
                    tls?.utlsFingerprint?.takeIf { it.isNotBlank() }?.let { put("fingerprint", it) }
                    tls?.alpn?.takeIf { it.isNotEmpty() }?.let { list ->
                        putJsonArray("alpn") { list.forEach { add(it) } }
                    }
                }
                "reality" -> putJsonObject("realitySettings") {
                    put("serverName", serverName)
                    put("publicKey", tls?.reality?.publicKey.orEmpty())
                    put("shortId", tls?.reality?.shortId.orEmpty())
                    put("spiderX", tls?.reality?.spiderX.orEmpty())
                    put("fingerprint", tls?.utlsFingerprint?.takeIf { it.isNotBlank() } ?: "chrome")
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
            if (egressTag != null) putJsonObject("sockopt") { put("dialerProxy", egressTag) }
        }
    }

    private fun xhttpSettings(
        o: Outbound.Vless,
        egressTag: String?,
    ): kotlinx.serialization.json.JsonObject {
        val t = o.transport
        val host = t?.host?.takeIf { it.isNotBlank() }
            ?: o.tls?.serverName?.takeIf { it.isNotBlank() }
            ?: o.server
        val base = buildJsonObject {
            put("path", t?.path.orEmpty().ifEmpty { "/" })
            put("host", host)
            t?.mode?.takeIf { it.isNotBlank() }?.let { put("mode", it) }
        }
        val extra = t?.extra?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonObject }
                .getOrNull()
        } ?: return base
        return buildJsonObject {
            base.forEach { (key, value) -> put(key, value) }
            extra.forEach { (key, value) ->
                if (egressTag != null && key == "downloadSettings" &&
                    value is kotlinx.serialization.json.JsonObject
                ) {
                    put(key, withEgressDialer(value, egressTag))
                } else {
                    put(key, value)
                }
            }
        }
    }

    private fun withEgressDialer(
        settings: kotlinx.serialization.json.JsonObject,
        egressTag: String,
    ): kotlinx.serialization.json.JsonObject = buildJsonObject {
        settings.forEach { (key, value) -> if (key != "sockopt") put(key, value) }
        putJsonObject("sockopt") {
            (settings["sockopt"] as? kotlinx.serialization.json.JsonObject)
                ?.forEach { (key, value) -> if (key != "dialerProxy") put(key, value) }
            put("dialerProxy", egressTag)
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
}
