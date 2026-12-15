package com.th3web.lean.data.parse

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import com.th3web.lean.data.Serialization
import com.th3web.lean.data.model.AutoNode
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.RealitySettings
import com.th3web.lean.data.model.TlsSettings
import com.th3web.lean.data.model.TransportSettings

object XrayConfig {
    private val PROXY_PROTOCOLS = setOf("vless", "vmess", "trojan", "shadowsocks", "hysteria")

    private val UNSUPPORTED_NETWORKS = setOf("splithttp", "xhttp", "kcp", "quic")

    private val XHTTP_NETWORKS = setOf("xhttp", "splithttp")

    fun parse(body: String): List<Profile> {
        val root = runCatching {
            Serialization.json.parseToJsonElement(body.trim())
        }.getOrNull() ?: return emptyList()
        val configs: List<JsonObject> = when (root) {
            is JsonArray -> root.filterIsInstance<JsonObject>()
            is JsonObject -> listOf(root)
            else -> emptyList()
        }
        val entries = ArrayList<ParsedEntry>()
        val byOutbound = LinkedHashMap<Outbound, Named>()
        for (config in configs) {
            if (config.string("type").equals("amneziawg", ignoreCase = true)) {
                parseAmneziaContainer(config).forEach { profile ->
                    if (byOutbound[profile.outbound] == null) {
                        byOutbound[profile.outbound] = Named(profile, true)
                        entries += ParsedEntry.Solo(profile.outbound)
                    }
                }
                continue
            }
            val outbounds = config.arr("outbounds")?.filterIsInstance<JsonObject>()
                ?: if (config.string("protocol") != null) listOf(config) else emptyList()
            val proxies = outbounds.filter { it.string("protocol")?.lowercase() in PROXY_PROTOCOLS }
            val mapped = proxies.mapNotNull { p ->
                val outbound = mapOutbound(p) ?: return@mapNotNull null
                TaggedOutbound(p.string("tag")?.trim().orEmpty(), outbound)
            }
            val remarks = config.string("remarks")?.trim()?.takeIf { it.isNotEmpty() }
            val balancers = config.obj("routing")?.arr("balancers")?.filterIsInstance<JsonObject>().orEmpty()
            val hasObservatory = config.obj("burstObservatory") != null || config.obj("observatory") != null
            val isFullConfig = config.containsKey("inbounds") && config.containsKey("outbounds")
            if (mapped.size >= 2 && (balancers.isNotEmpty() || hasObservatory || (isFullConfig && remarks != null))) {
                val autoEntry = buildAutoEntry(config, mapped, balancers, remarks)
                if (autoEntry != null) {
                    entries += autoEntry
                    continue
                }
            }
            val solo = mapped.size == 1
            for ((tag, outbound) in mapped) {
                val name = remarks
                    ?: tag.takeIf { it.isNotEmpty() }
                    ?: "${outbound.server}:${outbound.serverPort}"
                val existing = byOutbound[outbound]
                if (existing == null) {
                    byOutbound[outbound] = Named(Profile(name = name, outbound = outbound), solo)
                    entries += ParsedEntry.Solo(outbound)
                } else if (solo && !existing.fromSoloConfig) {
                    byOutbound[outbound] = Named(Profile(name = name, outbound = outbound), true)
                }
            }
        }
        val soloNames = byOutbound.mapValues { it.value.profile.name }
        val emittedAutos = HashSet<Outbound.Auto>()
        val result = ArrayList<Profile>(entries.size)
        for (entry in entries) {
            when (entry) {
                is ParsedEntry.Auto -> {
                    val resolvedNodes = entry.nodes.map { node ->
                        node.copy(name = soloNames[node.outbound] ?: node.name)
                    }
                    val outbound = Outbound.Auto(
                        nodes = resolvedNodes,
                        strategy = entry.strategy,
                        probeUrl = entry.probeUrl,
                        probeInterval = entry.probeInterval,
                    )
                    if (emittedAutos.add(outbound)) {
                        result += Profile(name = entry.name, outbound = outbound)
                    }
                }
                is ParsedEntry.Solo -> {
                    byOutbound[entry.outbound]?.let { result += it.profile }
                }
            }
        }
        return result
    }

    private data class TaggedOutbound(val tag: String, val outbound: Outbound)

    private sealed interface ParsedEntry {
        data class Solo(val outbound: Outbound) : ParsedEntry
        data class Auto(
            val name: String,
            val nodes: List<AutoNode>,
            val strategy: String,
            val probeUrl: String,
            val probeInterval: String,
        ) : ParsedEntry
    }

    private fun buildAutoEntry(
        config: JsonObject,
        mapped: List<TaggedOutbound>,
        balancers: List<JsonObject>,
        remarks: String?,
    ): ParsedEntry.Auto? {
        val rules = config.obj("routing")?.arr("rules")?.filterIsInstance<JsonObject>().orEmpty()
        val activeTag = rules.lastOrNull { !it.string("balancerTag").isNullOrBlank() }?.string("balancerTag")
        val balancer = activeTag?.let { tag -> balancers.firstOrNull { it.string("tag") == tag } }
            ?: balancers.firstOrNull()
        val selectors = balancer?.stringList("selector").orEmpty()
        val fallbackTag = balancer?.string("fallbackTag")?.trim().orEmpty()
        val matched = if (selectors.isNotEmpty()) {
            mapped.filter { candidate -> selectors.any { prefix -> candidate.tag.startsWith(prefix) } }
                .ifEmpty { mapped }
        } else {
            mapped
        }
        val unique = LinkedHashMap<Outbound, String>()
        matched.forEach { item ->
            if (item.outbound !in unique) {
                unique[item.outbound] = item.tag.ifBlank { "${item.outbound.server}:${item.outbound.serverPort}" }
            }
        }
        if (fallbackTag.isNotEmpty()) {
            mapped.firstOrNull { it.tag == fallbackTag }?.let { fb ->
                if (fb.outbound !in unique) {
                    unique[fb.outbound] = fb.tag.ifBlank { "${fb.outbound.server}:${fb.outbound.serverPort}" }
                }
            }
        }
        if (unique.size < 2) return null
        val strategy = balancer?.obj("strategy")?.string("type")?.trim()?.takeIf { it.isNotEmpty() } ?: "leastPing"
        val burst = config.obj("burstObservatory")?.obj("pingConfig")
        val obs = config.obj("observatory")
        val probeUrl = (burst?.string("destination") ?: obs?.string("probeUrl") ?: obs?.string("probeURL")).orEmpty().trim()
        val probeInterval = (burst?.string("interval") ?: obs?.string("probeInterval")).orEmpty().trim()
        val name = remarks ?: balancer?.string("tag")?.trim()?.takeIf { it.isNotEmpty() } ?: "Auto"
        return ParsedEntry.Auto(
            name = name,
            nodes = unique.map { (outbound, tag) -> AutoNode(name = tag, outbound = outbound) },
            strategy = strategy,
            probeUrl = probeUrl,
            probeInterval = probeInterval,
        )
    }

    private fun parseAmneziaContainer(config: JsonObject): List<Profile> {
        val servers = config.arr("servers")?.filterIsInstance<JsonObject>().orEmpty()
        return servers.mapNotNull { entry ->
            val rawConf = entry.string("config")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val decoded = decodeBase64Tolerant(rawConf) ?: rawConf
            val fallbackName = entry.string("name")?.trim().orEmpty()
            WgConfig.parseProfile(decoded, fallbackName = fallbackName)
        }
    }

    private data class Named(val profile: Profile, val fromSoloConfig: Boolean)

    private fun mapOutbound(o: JsonObject): Outbound? = runCatching {
        val stream = o.obj("streamSettings")
        when (o.string("protocol")?.lowercase()) {
            "vless" -> mapVless(o, stream)
            "vmess" -> mapVmess(o, stream)
            "trojan" -> mapTrojan(o, stream)
            "shadowsocks" -> mapShadowsocks(o)
            "hysteria" -> mapHysteria(o, stream)
            else -> null
        }
    }.getOrNull()

    private fun mapVless(o: JsonObject, stream: JsonObject?): Outbound? {
        val vnext = o.obj("settings")?.arr("vnext")?.firstObj() ?: return null
        val user = vnext.arr("users")?.firstObj() ?: return null
        val network = (stream?.string("network") ?: "tcp").lowercase()
        if (network in UNSUPPORTED_NETWORKS && network !in XHTTP_NETWORKS) return null
        val encryption = user.string("encryption").orEmpty().ifBlank { "none" }
        return Outbound.Vless(
            server = vnext.string("address") ?: return null,
            serverPort = vnext.port("port") ?: return null,
            uuid = user.string("id") ?: return null,
            flow = user.string("flow").orEmpty(),
            network = network,
            encryption = encryption,
            tls = tlsFrom(stream),
            transport = transportFrom(network, stream),
        )
    }

    private fun mapVmess(o: JsonObject, stream: JsonObject?): Outbound? {
        val vnext = o.obj("settings")?.arr("vnext")?.firstObj() ?: return null
        val user = vnext.arr("users")?.firstObj() ?: return null
        val network = (stream?.string("network") ?: "tcp").lowercase()
        if (network in UNSUPPORTED_NETWORKS) return null
        return Outbound.Vmess(
            server = vnext.string("address") ?: return null,
            serverPort = vnext.port("port") ?: return null,
            uuid = user.string("id") ?: return null,
            alterId = user.int("alterId") ?: 0,
            security = user.string("security") ?: "auto",
            network = network,
            tls = tlsFrom(stream),
            transport = transportFrom(network, stream),
        )
    }

    private fun mapTrojan(o: JsonObject, stream: JsonObject?): Outbound? {
        val server = o.obj("settings")?.arr("servers")?.firstObj() ?: return null
        val network = (stream?.string("network") ?: "tcp").lowercase()
        if (network in UNSUPPORTED_NETWORKS) return null
        return Outbound.Trojan(
            server = server.string("address") ?: return null,
            serverPort = server.port("port") ?: return null,
            password = server.string("password") ?: return null,
            network = network,
            tls = tlsFrom(stream),
            transport = transportFrom(network, stream),
        )
    }

    private fun mapShadowsocks(o: JsonObject): Outbound? {
        val server = o.obj("settings")?.arr("servers")?.firstObj() ?: return null
        val method = server.string("method") ?: return null
        val password = server.string("password").orEmpty()
        method.lowercase().let { m ->
            if (m.startsWith("2022-blake3-") && "aes" !in m) {
                val parts = password.split(':')
                val isEih = parts.size >= 2 && parts.all {
                    decodeBase64TolerantBytes(it)?.size.let { n -> n == 16 || n == 32 }
                }
                if (isEih) return null
            }
        }
        return Outbound.Shadowsocks(
            server = server.string("address") ?: return null,
            serverPort = server.port("port") ?: return null,
            method = method,
            password = password,
        )
    }

    private fun mapHysteria(o: JsonObject, stream: JsonObject?): Outbound? {
        val settings = o.obj("settings") ?: return null
        val hy = stream?.obj("hysteriaSettings")
        val address = settings.string("address") ?: return null
        val port = settings.port("port") ?: return null
        val version = hy?.int("version") ?: settings.int("version") ?: 2
        val tlsObj = stream?.obj("tlsSettings") ?: stream?.obj("realitySettings")
        val sni = (tlsObj?.string("serverName")
            ?: settings.string("sni")
            ?: hy?.string("sni")).orEmpty()
        val tls = TlsSettings(
            enabled = true,
            serverName = sni,
            insecure = tlsObj?.bool("allowInsecure") == true || settings.bool("allowInsecure"),
            alpn = (tlsObj?.stringList("alpn") ?: stream?.stringList("alpn")).orEmpty()
                .ifEmpty { if (version == 1) emptyList() else listOf("h3") },
            utlsFingerprint = "",
        )
        if (version == 1) {
            return Outbound.Hysteria(
                server = address,
                serverPort = port,
                authStr = hy?.string("auth").orEmpty(),
                upMbps = hy?.int("upMbps") ?: hy?.int("up") ?: 0,
                downMbps = hy?.int("downMbps") ?: hy?.int("down") ?: 0,
                obfs = hy?.string("obfs").orEmpty(),
                tls = tls,
            )
        }
        val obfs = hy?.obj("obfs")
        val obfsPassword = obfs?.string("password") ?: hy?.string("obfsParam") ?: ""
        return Outbound.Hysteria2(
            server = address,
            serverPort = port,
            password = hy?.string("auth").orEmpty(),
            obfsType = if (obfsPassword.isEmpty()) "" else (obfs?.string("type") ?: "salamander"),
            obfsPassword = obfsPassword,
            tls = tls,
        )
    }

    private fun tlsFrom(stream: JsonObject?): TlsSettings? {
        stream ?: return null
        return when (stream.string("security")?.lowercase()) {
            "reality" -> {
                val r = stream.obj("realitySettings")
                val pbk = (r?.string("publicKey") ?: r?.string("password")).orEmpty()
                TlsSettings(
                    enabled = true,
                    serverName = r?.string("serverName").orEmpty(),
                    alpn = r?.stringList("alpn").orEmpty(),
                    utlsFingerprint = r?.string("fingerprint").orEmpty(),
                    reality = pbk.takeIf { it.isNotEmpty() }?.let {
                        RealitySettings(
                            it,
                            r?.string("shortId").orEmpty(),
                            r?.string("spiderX").orEmpty(),
                        )
                    },
                )
            }
            "tls", "xtls" -> {
                val t = stream.obj("tlsSettings") ?: stream.obj("xtlsSettings")
                TlsSettings(
                    enabled = true,
                    serverName = t?.string("serverName").orEmpty(),
                    insecure = t?.bool("allowInsecure") == true,
                    alpn = t?.stringList("alpn").orEmpty(),
                    utlsFingerprint = t?.string("fingerprint").orEmpty(),
                )
            }
            else -> null
        }
    }

    private fun transportFrom(network: String, stream: JsonObject?): TransportSettings? {
        stream ?: return null
        return when (network) {
            "ws" -> {
                val ws = stream.obj("wsSettings")
                val host = ws?.obj("headers")?.string("Host")
                    ?: ws?.obj("headers")?.string("host")
                    ?: ws?.string("host")
                TransportSettings(
                    "ws",
                    path = ws?.string("path").orEmpty().ifEmpty { "/" },
                    host = host.orEmpty(),
                )
            }
            "httpupgrade" -> {
                val hu = stream.obj("httpupgradeSettings")
                TransportSettings(
                    "httpupgrade",
                    path = hu?.string("path").orEmpty().ifEmpty { "/" },
                    host = hu?.string("host").orEmpty(),
                )
            }
            "grpc" -> TransportSettings(
                "grpc",
                serviceName = stream.obj("grpcSettings")?.string("serviceName").orEmpty(),
            )
            "http", "h2" -> {
                val h = stream.obj("httpSettings")
                TransportSettings(
                    "http",
                    path = h?.string("path").orEmpty().ifEmpty { "/" },
                    host = (h?.stringList("host")?.firstOrNull() ?: h?.string("host")).orEmpty(),
                )
            }
            "xhttp", "splithttp" -> {
                val x = stream.obj("xhttpSettings") ?: stream.obj("splithttpSettings")
                val nested = x?.obj("extra")
                val extraObj = x?.let(::flattenXhttpExtra)
                TransportSettings(
                    ShareLinks.XHTTP,
                    path = x?.string("path").orEmpty().ifEmpty { nested?.string("path").orEmpty() }.ifEmpty { "/" },
                    host = x?.string("host").orEmpty().ifEmpty { nested?.string("host").orEmpty() },
                    mode = x?.string("mode").orEmpty().ifEmpty { nested?.string("mode").orEmpty() },
                    extra = extraObj?.takeIf { it.isNotEmpty() }?.toString().orEmpty(),
                )
            }
            else -> null
        }
    }

    private fun flattenXhttpExtra(block: JsonObject): JsonObject {
        val merged = linkedMapOf<String, JsonElement>()
        block.obj("extra")?.forEach { (key, value) ->
            if (key !in XHTTP_MODELLED_KEYS && key != "extra") merged[key] = value
        }
        block.forEach { (key, value) ->
            if (key !in XHTTP_MODELLED_KEYS && key != "extra") merged[key] = value
        }
        return JsonObject(merged)
    }

    private val XHTTP_MODELLED_KEYS = setOf("path", "host", "mode")

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? = string(key)?.toIntOrNull()

    private fun JsonObject.port(key: String): Int? = int(key)?.takeIf { it in 1..65535 }

    private fun JsonObject.bool(key: String): Boolean =
        string(key)?.let { it == "1" || it.equals("true", ignoreCase = true) } ?: false

    private fun JsonObject.stringList(key: String): List<String> = when (val e = this[key]) {
        is JsonArray -> e.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
            .filter { it.isNotEmpty() }
        is JsonPrimitive -> e.contentOrNull?.split(',')
            ?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        else -> emptyList()
    }

    private fun JsonArray.firstObj(): JsonObject? = firstOrNull() as? JsonObject
}
