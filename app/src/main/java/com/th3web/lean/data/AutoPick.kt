package com.th3web.lean.data

import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile

object AutoPick {
    val fastestFirst: Comparator<Profile> = compareBy(
        { (it.latencyMs ?: -1) < 0 },
        { it.latencyMs ?: Int.MAX_VALUE },
    )

    fun hasMeasuredLatency(profile: Profile): Boolean = (profile.latencyMs ?: -1) >= 0

    fun isLeafCompatible(outbound: Outbound): Boolean =
        outbound !is Outbound.Auto && (outbound as? Outbound.WireGuard)?.awg == null

    fun isAutoCompatible(profile: Profile): Boolean = isLeafCompatible(profile.outbound)

    fun expandAutoProfile(
        profile: Profile,
        knownByOutbound: Map<Outbound, Profile> = emptyMap(),
    ): List<Profile> {
        val auto = profile.outbound as? Outbound.Auto ?: return listOf(profile)
        return auto.nodes.mapIndexedNotNull { index, node ->
            if (!isLeafCompatible(node.outbound)) return@mapIndexedNotNull null
            val known = knownByOutbound[node.outbound]
            Profile(
                id = "${profile.id}::$index",
                name = known?.name ?: node.name.ifBlank { node.outbound.server },
                outbound = node.outbound,
                subscriptionId = profile.subscriptionId,
                latencyMs = known?.latencyMs,
                latencyAtMs = known?.latencyAtMs ?: 0L,
            )
        }
    }

    fun candidates(profiles: List<Profile>): List<Profile> {
        val compatible = profiles.filter(::isAutoCompatible)
        val eligible = compatible.filterNot { it.excludedFromTest }
        return (if (eligible.isEmpty()) compatible else eligible).sortedWith(fastestFirst)
    }

    fun predicted(profiles: List<Profile>): Profile? = candidates(profiles).firstOrNull()

    fun predictedFor(profile: Profile, allProfiles: List<Profile>): Profile? {
        if (profile.outbound !is Outbound.Auto) return null
        val known = allProfiles.filter(::isAutoCompatible).associateBy { it.outbound }
        return candidates(expandAutoProfile(profile, known)).firstOrNull()
    }
}
