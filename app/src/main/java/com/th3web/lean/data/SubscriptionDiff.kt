package com.th3web.lean.data

import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile

data class ServerDiffItem(
    val id: String,
    val name: String,
    val protocol: String,
    val host: String,
)

data class ServerUpdateItem(
    val id: String,
    val name: String,
    val previousName: String?,
    val protocol: String,
    val changes: List<String>,
)

data class SubscriptionDiff(
    val subscriptionId: String,
    val subscriptionName: String,
    val previousCount: Int,
    val currentCount: Int,
    val added: List<ServerDiffItem>,
    val removed: List<ServerDiffItem>,
    val updated: List<ServerUpdateItem>,
) {
    val hasChanges: Boolean
        get() = added.isNotEmpty() || removed.isNotEmpty() || updated.isNotEmpty()

    val addedIds: Set<String>
        get() = added.mapTo(LinkedHashSet()) { it.id }
}

object SubscriptionDiffEngine {
    fun compute(
        subscriptionId: String,
        subscriptionName: String,
        oldProfiles: List<Profile>,
        reconciledProfiles: List<Profile>,
    ): SubscriptionDiff {
        val oldById = oldProfiles.associateBy { it.id }
        val newIds = reconciledProfiles.mapTo(HashSet()) { it.id }
        val added = ArrayList<ServerDiffItem>()
        val updated = ArrayList<ServerUpdateItem>()

        for (fresh in reconciledProfiles) {
            val previous = oldById[fresh.id]
            if (previous == null) {
                added += ServerDiffItem(
                    id = fresh.id,
                    name = fresh.name,
                    protocol = fresh.outbound.protocol,
                    host = fresh.displayHost,
                )
            } else {
                val changes = describeChanges(previous, fresh)
                if (changes.isNotEmpty()) {
                    updated += ServerUpdateItem(
                        id = fresh.id,
                        name = fresh.name,
                        previousName = previous.name.takeIf { it != fresh.name },
                        protocol = fresh.outbound.protocol,
                        changes = changes,
                    )
                }
            }
        }

        val removed = oldProfiles
            .filter { it.id !in newIds }
            .map { old ->
                ServerDiffItem(
                    id = old.id,
                    name = old.name,
                    protocol = old.outbound.protocol,
                    host = old.displayHost,
                )
            }

        return SubscriptionDiff(
            subscriptionId = subscriptionId,
            subscriptionName = subscriptionName,
            previousCount = oldProfiles.size,
            currentCount = reconciledProfiles.size,
            added = added,
            removed = removed,
            updated = updated,
        )
    }

    internal fun describeChanges(old: Profile, fresh: Profile): List<String> {
        val out = ArrayList<String>()
        if (old.name != fresh.name) out += "имя"
        val a = old.outbound
        val b = fresh.outbound
        if (a == b) return out
        if (a is Outbound.Auto && b is Outbound.Auto) {
            if (a.nodes != b.nodes) out += "состав узлов"
            if (!a.strategy.equals(b.strategy, ignoreCase = true)) out += "стратегия"
            if (a.probeUrl != b.probeUrl || a.probeInterval != b.probeInterval) out += "проверка"
            if (out.isEmpty() || (out.size == 1 && out.first() == "имя")) {
                out += "параметры"
            }
            return out
        }
        if (a.protocol != b.protocol) {
            out += "протокол"
            if (a.server != b.server) out += "адрес"
            if (a.serverPort != b.serverPort) out += "порт"
            return out
        }
        if (a.server != b.server) out += "адрес"
        if (a.serverPort != b.serverPort) out += "порт"
        if (transportOf(a) != transportOf(b)) out += "транспорт"
        if (tlsOf(a) != tlsOf(b)) out += "TLS / SNI"
        if (out.isEmpty() || (out.size == 1 && out.first() == "имя")) {
            out += "параметры"
        }
        return out
    }

    private fun transportOf(o: Outbound): Any? = when (o) {
        is Outbound.Vless -> o.network to o.transport
        is Outbound.Vmess -> o.network to o.transport
        is Outbound.Trojan -> o.network to o.transport
        is Outbound.Shadowsocks -> o.plugin to o.pluginOpts
        is Outbound.Naive -> o.proto
        is Outbound.Mieru -> o.transport
        is Outbound.Olcrtc -> o.provider to o.transport
        is Outbound.Hysteria2 -> o.obfsType
        is Outbound.Hysteria -> o.obfs
        is Outbound.Tuic -> o.congestionControl to o.udpRelayMode
        is Outbound.WireGuard -> null
        is Outbound.Auto -> o.strategy to o.nodes.size
    }

    private fun tlsOf(o: Outbound): Any? = when (o) {
        is Outbound.Vless -> o.tls
        is Outbound.Vmess -> o.tls
        is Outbound.Trojan -> o.tls
        is Outbound.Hysteria2 -> o.tls
        is Outbound.Hysteria -> o.tls
        is Outbound.Tuic -> o.tls
        is Outbound.Naive -> o.sni to o.certificates
        is Outbound.Shadowsocks, is Outbound.WireGuard, is Outbound.Mieru, is Outbound.Olcrtc, is Outbound.Auto -> null
    }
}
