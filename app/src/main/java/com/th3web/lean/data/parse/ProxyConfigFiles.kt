package com.th3web.lean.data.parse

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import com.th3web.lean.data.model.AutoNode
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.RealitySettings
import com.th3web.lean.data.model.TlsSettings
import com.th3web.lean.data.model.TransportSettings

object ProxyConfigFiles {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(text: String, fallbackName: String = ""): List<Profile> {
        val trimmed = text.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) return emptyList()
        return when {
            looksLikeJson(trimmed) -> parseJson(trimmed, fallbackName)
            else -> parseClashYaml(trimmed)
        }
    }

    private fun looksLikeJson(text: String): Boolean = text.startsWith("{") || text.startsWith("[")

    private fun parseJson(text: String, fallbackName: String): List<Profile> {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject
            ?: return emptyList()
        return when {
            root.containsKey("outbounds") -> parseSingBoxOutbounds(root)
            root.containsKey("profiles") -> parseMieruJson(root)
            root.containsKey("proxy") || root.containsKey("listen") -> parseNaiveJson(root, fallbackName)
            else -> emptyList()
        }
    }

    private fun parseSingBoxOutbounds(root: JsonObject): List<Profile> {
        val outbounds = root["outbounds"] as? JsonArray ?: return emptyList()
        val objects = outbounds.filterIsInstance<JsonObject>()
        val byTag = LinkedHashMap<String, Profile>()
        val soloList = ArrayList<Profile>()
        for (o in objects) {
            val type = o.str("type")?.lowercase() ?: continue
            if (type == "urltest" || type == "selector" || type == "direct" || type == "block" || type == "dns") {
                continue
            }
            val profile = singBoxLeaf(o, type) ?: continue
            soloList += profile
            val tag = o.str("tag")?.trim().orEmpty()
            if (tag.isNotEmpty() && tag !in byTag) byTag[tag] = profile
        }
        val autoList = ArrayList<Profile>()
        for (o in objects) {
            if (!o.str("type").equals("urltest", ignoreCase = true)) continue
            val tag = o.str("tag")?.trim()?.takeIf { it.isNotEmpty() } ?: "Auto"
            val refs = (o["outbounds"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                .orEmpty()
            val seen = HashSet<Outbound>()
            val nodes = refs.mapNotNull { ref ->
                val target = byTag[ref] ?: return@mapNotNull null
                if (!seen.add(target.outbound)) return@mapNotNull null
                AutoNode(name = target.name, outbound = target.outbound)
            }
            if (nodes.size >= 2) {
                autoList += Profile(
                    name = tag,
                    outbound = Outbound.Auto(
                        nodes = nodes,
                        strategy = "leastPing",
                        probeUrl = o.str("url").orEmpty().trim(),
                        probeInterval = o.str("interval").orEmpty().trim(),
                    ),
                )
            }
        }
        return autoList + soloList
    }

    private fun singBoxLeaf(o: JsonObject, type: String): Profile? {
        val server = o.str("server")?.takeIf { it.isNotBlank() } ?: return null
        val port = o.int("server_port")?.takeIf { it in 1..65535 } ?: return null
        val name = o.str("tag")?.takeIf { it.isNotBlank() } ?: server
        val outbound = when (type) {
            "vless" -> {
                val transport = singBoxTransport(o["transport"] as? JsonObject)
                Outbound.Vless(
                    server = server,
                    serverPort = port,
                    uuid = o.str("uuid")?.takeIf { it.isNotBlank() } ?: return null,
                    flow = o.str("flow").orEmpty(),
                    network = transport?.type ?: "tcp",
                    tls = singBoxTls(o["tls"] as? JsonObject),
                    transport = transport,
                )
            }
            "vmess" -> {
                val transport = singBoxTransport(o["transport"] as? JsonObject)
                Outbound.Vmess(
                    server = server,
                    serverPort = port,
                    uuid = o.str("uuid")?.takeIf { it.isNotBlank() } ?: return null,
                    alterId = o.int("alter_id") ?: 0,
                    security = o.str("security").orEmpty().ifBlank { "auto" },
                    network = transport?.type ?: "tcp",
                    tls = singBoxTls(o["tls"] as? JsonObject),
                    transport = transport,
                )
            }
            "trojan" -> {
                val transport = singBoxTransport(o["transport"] as? JsonObject)
                Outbound.Trojan(
                    server = server,
                    serverPort = port,
                    password = o.str("password")?.takeIf { it.isNotBlank() } ?: return null,
                    network = transport?.type ?: "tcp",
                    tls = singBoxTls(o["tls"] as? JsonObject),
                    transport = transport,
                )
            }
            "shadowsocks" -> Outbound.Shadowsocks(
                server = server,
                serverPort = port,
                method = o.str("method")?.takeIf { it.isNotBlank() } ?: return null,
                password = o.str("password").orEmpty(),
                plugin = o.str("plugin").orEmpty(),
                pluginOpts = o.str("plugin_opts").orEmpty(),
            )
            "hysteria2" -> {
                val obfs = o["obfs"] as? JsonObject
                val obfsPass = obfs?.str("password").orEmpty()
                Outbound.Hysteria2(
                    server = server,
                    serverPort = port,
                    password = o.str("password").orEmpty(),
                    obfsType = if (obfsPass.isNotEmpty()) obfs?.str("type").orEmpty().ifBlank { "salamander" } else "",
                    obfsPassword = obfsPass,
                    tls = singBoxTls(o["tls"] as? JsonObject) ?: TlsSettings(enabled = true),
                )
            }
            "hysteria" -> Outbound.Hysteria(
                server = server,
                serverPort = port,
                authStr = o.str("auth_str").orEmpty(),
                upMbps = o.int("up_mbps") ?: 0,
                downMbps = o.int("down_mbps") ?: 0,
                obfs = o.str("obfs").orEmpty(),
                tls = singBoxTls(o["tls"] as? JsonObject) ?: TlsSettings(enabled = true),
            )
            "tuic" -> Outbound.Tuic(
                server = server,
                serverPort = port,
                uuid = o.str("uuid").orEmpty(),
                password = o.str("password").orEmpty(),
                congestionControl = o.str("congestion_control").orEmpty().ifBlank { "bbr" },
                udpRelayMode = o.str("udp_relay_mode").orEmpty().ifBlank { "native" },
                tls = singBoxTls(o["tls"] as? JsonObject) ?: TlsSettings(enabled = true),
            )
            "mieru" -> Outbound.Mieru(
                server = server,
                serverPort = port,
                transport = if (o.str("transport").equals("UDP", ignoreCase = true)) "UDP" else "TCP",
                username = o.str("username").orEmpty(),
                password = o.str("password").orEmpty(),
                mtu = o.int("mtu")?.takeIf { it in ShareLinks.MIERU_MTU_RANGE }
                    ?: ShareLinks.DEFAULT_MIERU_MTU,
            )
            "naive" -> {
                val tls = o["tls"] as? JsonObject
                Outbound.Naive(
                    server = server,
                    serverPort = port,
                    proto = if (o.str("proto").equals("quic", ignoreCase = true)) "quic" else "https",
                    username = o.str("username").orEmpty(),
                    password = o.str("password").orEmpty(),
                    sni = tls?.str("server_name")?.takeIf { it != server }.orEmpty(),
                )
            }
            else -> return null
        }
        return Profile(name = name, outbound = outbound)
    }

    private fun singBoxTls(tls: JsonObject?): TlsSettings? {
        tls ?: return null
        val enabled = tls.str("enabled")?.let { it.equals("true", ignoreCase = true) || it == "1" } ?: true
        if (!enabled) return null
        val realityObj = tls["reality"] as? JsonObject
        val reality = realityObj?.takeIf {
            it.str("enabled")?.let { e -> e.equals("true", ignoreCase = true) || e == "1" } != false
        }?.str("public_key")?.takeIf { it.isNotBlank() }?.let { pub ->
            RealitySettings(publicKey = pub, shortId = realityObj.str("short_id").orEmpty())
        }
        val utls = tls["utls"] as? JsonObject
        val fp = utls?.takeIf {
            it.str("enabled")?.let { e -> e.equals("true", ignoreCase = true) || e == "1" } != false
        }?.str("fingerprint").orEmpty()
        val alpn = (tls["alpn"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        return TlsSettings(
            enabled = true,
            serverName = tls.str("server_name").orEmpty(),
            insecure = tls.str("insecure")?.equals("true", ignoreCase = true) == true,
            alpn = alpn,
            utlsFingerprint = fp,
            reality = reality,
        )
    }

    private fun singBoxTransport(tr: JsonObject?): TransportSettings? {
        tr ?: return null
        val type = tr.str("type")?.lowercase() ?: return null
        val headers = tr["headers"] as? JsonObject
        val host = headers?.str("Host")
            ?: headers?.str("host")
            ?: (tr["host"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull }
            ?: tr.str("host").orEmpty()
        return when (type) {
            "ws", "httpupgrade", "http" -> TransportSettings(
                type = type,
                path = tr.str("path").orEmpty().ifEmpty { "/" },
                host = host,
            )
            "grpc" -> TransportSettings(
                type = "grpc",
                serviceName = tr.str("service_name").orEmpty(),
            )
            else -> null
        }
    }

    private fun parseMieruJson(root: JsonObject): List<Profile> {
        val profiles = root["profiles"] as? JsonArray ?: return emptyList()
        return profiles.filterIsInstance<JsonObject>().flatMap { profile ->
            val name = profile.str("profileName").orEmpty()
            val user = profile["user"] as? JsonObject
            val username = user?.str("name").orEmpty()
            val password = user?.str("password").orEmpty()
            val mtu = profile.int("mtu")?.takeIf { it in ShareLinks.MIERU_MTU_RANGE }
                ?: ShareLinks.DEFAULT_MIERU_MTU
            val servers = profile["servers"] as? JsonArray ?: JsonArray(emptyList())
            val endpoints = servers.filterIsInstance<JsonObject>().flatMap { server ->
                val host = server.str("domainName")?.takeIf { it.isNotBlank() }
                    ?: server.str("ipAddress").orEmpty()
                if (host.isBlank()) return@flatMap emptyList()
                val bindings = server["portBindings"] as? JsonArray ?: JsonArray(emptyList())
                bindings.filterIsInstance<JsonObject>().mapNotNull { binding ->
                    val port = binding.int("port")?.takeIf { it != 0 }
                        ?: binding.str("portRange")?.substringBefore('-')?.trim()?.toIntOrNull()
                    port?.takeIf { it in 1..65535 }?.let { it to binding.str("protocol").orEmpty() }
                }.map { (port, protocol) ->
                    Outbound.Mieru(
                        server = host,
                        serverPort = port,
                        transport = if (protocol.equals("UDP", ignoreCase = true)) "UDP" else "TCP",
                        username = username,
                        password = password,
                        mtu = mtu,
                    )
                }
            }
            label(endpoints, name.ifBlank { endpoints.firstOrNull()?.server.orEmpty() })
        }
    }

    private fun parseNaiveJson(root: JsonObject, fallbackName: String): List<Profile> {
        val proxy = root.str("proxy")?.trim().orEmpty()
        if (proxy.isBlank()) return emptyList()
        val uri = runCatching { android.net.Uri.parse(proxy) }.getOrNull() ?: return emptyList()
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "quic") return emptyList()
        val uriHost = uri.host?.removeSurrounding("[", "]").orEmpty()
        if (uriHost.isBlank()) return emptyList()
        val port = uri.port.takeIf { it in 1..65535 } ?: 443
        val userInfo = uri.userInfo.orEmpty()

        val mapped = root.str("host-resolver-rules")
            ?.split(',')
            ?.map { it.trim() }
            ?.firstNotNullOfOrNull { rule ->
                val parts = rule.split(Regex("\\s+"))
                if (parts.size >= 3 && parts[0].equals("MAP", ignoreCase = true) && parts[1] == uriHost) {
                    parts[2]
                } else {
                    null
                }
            }

        val outbound = Outbound.Naive(
            server = mapped ?: uriHost,
            serverPort = port,
            proto = if (scheme == "quic") "quic" else "https",
            username = android.net.Uri.decode(userInfo.substringBefore(':')),
            password = if (':' in userInfo) android.net.Uri.decode(userInfo.substringAfter(':')) else "",
            sni = if (mapped != null) uriHost else "",
            extraHeaders = root.str("extra-headers")?.replace("\r\n", "\n").orEmpty(),
            insecureConcurrency = root.int("insecure-concurrency") ?: 0,
        )
        return listOf(Profile(name = fallbackName.ifBlank { uriHost }, outbound = outbound))
    }

    private fun parseClashYaml(text: String): List<Profile> {
        val lines = text.split('\n').map { it.removeSuffix("\r") }
        val start = lines.indexOfFirst { it.trimEnd().let { l -> l == "proxies:" || l.startsWith("proxies:") } }
        if (start < 0) return emptyList()

        val entries = mutableListOf<MutableMap<String, String>>()
        var current: MutableMap<String, String>? = null
        for (raw in lines.drop(start + 1)) {
            val line = raw.substringBefore(" #").trimEnd()
            if (line.isBlank()) continue
            val indent = line.indexOfFirst { !it.isWhitespace() }
            val body = line.trim()
            if (indent == 0 && !body.startsWith("-")) break
            if (body.startsWith("-")) {
                current = mutableMapOf()
                entries += current
                val inline = body.removePrefix("-").trim()
                if (inline.startsWith("{")) {
                    current.putAll(parseFlowMap(inline))
                } else if (inline.isNotEmpty()) {
                    putPair(current, inline)
                }
            } else if (current != null) {
                putPair(current, body)
            }
        }

        val soloProfiles = entries.mapNotNull(::proxyFromClash)
        val autoProfiles = parseClashAutoGroups(lines, soloProfiles)
        return autoProfiles + soloProfiles
    }

    private fun parseClashAutoGroups(lines: List<String>, soloProfiles: List<Profile>): List<Profile> {
        if (soloProfiles.size < 2) return emptyList()
        val start = lines.indexOfFirst { it.trimEnd().let { l -> l == "proxy-groups:" || l.startsWith("proxy-groups:") } }
        if (start < 0) return emptyList()
        val byName = soloProfiles.associateBy { it.name }
        val groups = ArrayList<Pair<MutableMap<String, String>, MutableList<String>>>()
        var current: Pair<MutableMap<String, String>, MutableList<String>>? = null
        var inProxiesList = false
        var groupIndent = -1
        for (raw in lines.drop(start + 1)) {
            val line = raw.substringBefore(" #").trimEnd()
            if (line.isBlank()) continue
            val indent = line.indexOfFirst { !it.isWhitespace() }
            val body = line.trim()
            if (indent == 0 && !body.startsWith("-")) break
            if (body.startsWith("-") && (groupIndent < 0 || indent <= groupIndent)) {
                groupIndent = indent
                inProxiesList = false
                val fields = mutableMapOf<String, String>()
                val members = mutableListOf<String>()
                current = fields to members
                groups += current
                val inline = body.removePrefix("-").trim()
                if (inline.startsWith("{")) {
                    fields.putAll(parseFlowMap(inline))
                    fields["proxies"]?.trim()?.removeSurrounding("[", "]")?.split(',')
                        ?.map { it.trim().removeSurrounding("\"").removeSurrounding("'") }
                        ?.filter { it.isNotEmpty() }
                        ?.let { members += it }
                } else if (inline.isNotEmpty()) {
                    putPair(fields, inline)
                }
            } else if (current != null) {
                val (fields, members) = current
                if (inProxiesList && body.startsWith("-")) {
                    val member = body.removePrefix("-").trim().removeSurrounding("\"").removeSurrounding("'")
                    if (member.isNotEmpty()) members += member
                } else {
                    inProxiesList = false
                    val idx = body.indexOf(':')
                    if (idx > 0) {
                        val key = body.substring(0, idx).trim().lowercase().replace('_', '-')
                        val value = body.substring(idx + 1).trim()
                        if (key == "proxies") {
                            if (value.startsWith("[")) {
                                value.removeSurrounding("[", "]").split(',')
                                    .map { it.trim().removeSurrounding("\"").removeSurrounding("'") }
                                    .filter { it.isNotEmpty() }
                                    .let { members += it }
                            } else if (value.isEmpty()) {
                                inProxiesList = true
                            }
                        } else {
                            putPair(fields, body)
                        }
                    }
                }
            }
        }
        return groups.mapNotNull { (fields, members) ->
            val type = fields["type"]?.lowercase() ?: return@mapNotNull null
            val strategy = when (type) {
                "url-test" -> "leastPing"
                "fallback" -> "fallback"
                "load-balance" -> "roundRobin"
                else -> return@mapNotNull null
            }
            val name = fields["name"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val seen = HashSet<Outbound>()
            val nodes = members.mapNotNull { member ->
                val target = byName[member] ?: return@mapNotNull null
                if (!seen.add(target.outbound)) return@mapNotNull null
                AutoNode(name = target.name, outbound = target.outbound)
            }
            if (nodes.size < 2) return@mapNotNull null
            val interval = fields["interval"]?.toIntOrNull()?.takeIf { it > 0 }?.let { "${it}s" }.orEmpty()
            Profile(
                name = name,
                outbound = Outbound.Auto(
                    nodes = nodes,
                    strategy = strategy,
                    probeUrl = fields["url"].orEmpty(),
                    probeInterval = interval,
                ),
            )
        }
    }

    private fun proxyFromClash(entry: Map<String, String>): Profile? {
        val type = entry["type"]?.lowercase() ?: return null
        if (type == "mieru") return mieruFromClash(entry)

        val server = entry["server"]?.takeIf { it.isNotBlank() } ?: return null
        val port = entry["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val name = entry["name"].orEmpty().ifBlank { server }
        val outbound = when (type) {
            "vless" -> Outbound.Vless(
                server = server,
                serverPort = port,
                uuid = entry["uuid"].orEmpty().ifBlank { return null },
                flow = entry["flow"].orEmpty(),
                network = clashNetwork(entry),
                tls = clashTls(entry, defaultEnabled = true),
                transport = clashTransport(entry),
            )
            "vmess" -> Outbound.Vmess(
                server = server,
                serverPort = port,
                uuid = entry["uuid"].orEmpty().ifBlank { return null },
                alterId = entry["alterid"]?.toIntOrNull() ?: 0,
                security = entry["cipher"].orEmpty().ifBlank { "auto" },
                network = clashNetwork(entry),
                tls = clashTls(entry, defaultEnabled = false),
                transport = clashTransport(entry),
            )
            "trojan" -> Outbound.Trojan(
                server = server,
                serverPort = port,
                password = entry["password"].orEmpty().ifBlank { return null },
                network = clashNetwork(entry),
                tls = clashTls(entry, defaultEnabled = true),
                transport = clashTransport(entry),
            )
            "ss", "shadowsocks" -> Outbound.Shadowsocks(
                server = server,
                serverPort = port,
                method = entry["cipher"].orEmpty().ifBlank { return null },
                password = entry["password"].orEmpty(),
            )
            "hysteria2", "hy2" -> Outbound.Hysteria2(
                server = server,
                serverPort = port,
                password = (entry["password"] ?: entry["auth"]).orEmpty(),
                obfsType = entry["obfs"].orEmpty(),
                obfsPassword = entry["obfs-password"].orEmpty(),
                tls = clashTls(entry, defaultEnabled = true),
            )
            "tuic" -> Outbound.Tuic(
                server = server,
                serverPort = port,
                uuid = entry["uuid"].orEmpty(),
                password = entry["password"].orEmpty(),
                congestionControl = entry["congestion-controller"].orEmpty().ifBlank { "bbr" },
                udpRelayMode = entry["udp-relay-mode"].orEmpty().ifBlank { "native" },
                tls = clashTls(entry, defaultEnabled = true),
            )
            else -> null
        } ?: return null
        return Profile(name = name, outbound = outbound)
    }

    private fun clashNetwork(entry: Map<String, String>): String =
        entry["network"].orEmpty().lowercase().ifBlank { "tcp" }

    private fun clashTransport(entry: Map<String, String>): TransportSettings? =
        when (val network = clashNetwork(entry)) {
            "ws", "httpupgrade" -> TransportSettings(
                type = network,
                path = entry["path"].orEmpty(),
                host = entry["host"].orEmpty(),
            )
            "grpc" -> TransportSettings(
                type = "grpc",
                serviceName = entry["grpc-service-name"].orEmpty(),
            )
            "http", "h2" -> TransportSettings(
                type = "http",
                path = entry["path"].orEmpty(),
                host = entry["host"].orEmpty(),
            )
            else -> null
        }

    private fun clashTls(entry: Map<String, String>, defaultEnabled: Boolean): TlsSettings? {
        val enabled = entry["tls"]?.let { it.equals("true", ignoreCase = true) } ?: defaultEnabled
        val reality = entry["public-key"]?.takeIf { it.isNotBlank() }?.let {
            RealitySettings(publicKey = it, shortId = entry["short-id"].orEmpty())
        }
        if (!enabled && reality == null) return null
        return TlsSettings(
            enabled = true,
            serverName = (entry["servername"] ?: entry["sni"] ?: entry["peer"]).orEmpty(),
            insecure = entry["skip-cert-verify"].equals("true", ignoreCase = true),
            alpn = entry["alpn"].orEmpty()
                .trim()
                .removeSurrounding("[", "]")
                .split(',')
                .map { it.trim().removeSurrounding("\"").removeSurrounding("'") }
                .filter { it.isNotEmpty() },
            utlsFingerprint = entry["client-fingerprint"].orEmpty(),
            reality = reality,
        )
    }

    private fun parseFlowMap(text: String): Map<String, String> {
        val inner = text.trim().removePrefix("{").removeSuffix("}")
        val map = mutableMapOf<String, String>()
        var depth = 0
        var quote: Char? = null
        val field = StringBuilder()
        fun flush() {
            if (field.isNotBlank()) putPair(map, field.toString())
            field.setLength(0)
        }
        for (ch in inner) {
            when {
                quote != null -> {
                    if (ch == quote) quote = null
                    field.append(ch)
                }
                ch == '"' || ch == '\'' -> { quote = ch; field.append(ch) }
                ch == '{' || ch == '[' -> { depth++; field.append(ch) }
                ch == '}' || ch == ']' -> { depth--; field.append(ch) }
                ch == ',' && depth == 0 -> flush()
                else -> field.append(ch)
            }
        }
        flush()
        return map
    }

    private fun putPair(map: MutableMap<String, String>, text: String) {
        val idx = text.indexOf(':')
        if (idx <= 0) return
        val key = text.substring(0, idx).trim().lowercase().replace('_', '-')
        val value = text.substring(idx + 1).trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
        map[key] = value
    }

    private fun mieruFromClash(entry: Map<String, String>): Profile? {
        if (!entry["type"].equals("mieru", ignoreCase = true)) return null
        val server = entry["server"].orEmpty()
        if (server.isBlank()) return null
        val port = entry["port"]?.toIntOrNull()
            ?: entry["port-range"]?.substringBefore('-')?.trim()?.toIntOrNull()
            ?: return null
        if (port !in 1..65535) return null
        return Profile(
            name = entry["name"].orEmpty().ifBlank { server },
            outbound = Outbound.Mieru(
                server = server,
                serverPort = port,
                transport = if (entry["transport"].equals("UDP", ignoreCase = true)) "UDP" else "TCP",
                username = entry["username"].orEmpty(),
                password = entry["password"].orEmpty(),
                mtu = ShareLinks.DEFAULT_MIERU_MTU,
            ),
        )
    }

    private fun label(outbounds: List<Outbound>, base: String): List<Profile> =
        outbounds.mapIndexed { index, outbound ->
            Profile(
                name = if (outbounds.size > 1) "$base #${index + 1}" else base,
                outbound = outbound,
            )
        }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? = when (val v = this[key]) {
        is JsonPrimitive -> v.intOrNull ?: v.contentOrNull?.toIntOrNull()
        else -> null
    }
}
