package com.th3web.lean.core

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.th3web.lean.data.AutoPick
import com.th3web.lean.data.Settings
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.net.LoadCheck
import com.th3web.lean.data.net.LoadReading
import com.th3web.lean.data.net.Pinger
import com.th3web.lean.data.net.ProbeRoute
import com.th3web.lean.ui.tr

internal object ServerPing {
    private const val MAX_AUTO_PROBE_NODES = 8
    private const val MAX_AUTO_CONCURRENCY = 4

    suspend fun measure(
        context: Context,
        outbound: Outbound,
        settings: Settings,
        id: String? = null,
        manual: Boolean = false,
        knownByOutbound: Map<Outbound, Int> = emptyMap(),
    ): Int {
        if (outbound is Outbound.Auto) {
            return measureAuto(context, outbound, settings, manual, knownByOutbound)
        }
        val protocol = effectiveProtocol(settings.pingProtocol, manual)
        val needsDirectRoute = Pinger.usesRawSocket(protocol) ||
            (protocol.uppercase() in setOf("GET", "HEAD", Pinger.URL_TEST_PROTOCOL) && !Pinger.supportsUrlTest(outbound))
        val route = if (needsDirectRoute) {
            ProbeRoute.current(context) ?: return Pinger.NOT_MEASURED
        } else {
            null
        }
        var reading: LoadReading? = null
        val ms = Pinger.measure(
            outbound.server, outbound.serverPort, protocol, settings.pingTimeoutMs, settings.pingUrl,
            udpService = Pinger.isUdpService(outbound),
            protect = route?.protect, resolve = route?.resolve,
            outbound = outbound, urlTestProbe = UrlTestPinger::measure,
            loadProbe = { probed -> UrlTestPinger.load(probed, settings.pingTimeoutMs).also { reading = it } },
        )
        val measured = reading
        if (id != null && measured != null) LoadCheck.publish(mapOf(id to measured))
        return ms
    }

    private suspend fun measureAuto(
        context: Context,
        auto: Outbound.Auto,
        settings: Settings,
        manual: Boolean,
        knownByOutbound: Map<Outbound, Int>,
    ): Int {
        val candidates = auto.nodes.map { it.outbound }.filter(AutoPick::isLeafCompatible).distinct()
        if (candidates.isEmpty()) return -1
        var best = Int.MAX_VALUE
        var sawKnown = false
        val unknown = ArrayList<Outbound>()
        for (node in candidates) {
            val cached = knownByOutbound[node]
            if (cached != null) {
                sawKnown = true
                if (cached in 0 until best) best = cached
            } else {
                unknown += node
            }
        }
        if (unknown.isEmpty() || (sawKnown && best < Int.MAX_VALUE)) {
            return if (best < Int.MAX_VALUE) best else -1
        }
        val effectiveSettings = if (auto.probeUrl.isNotBlank()) {
            settings.copy(pingUrl = auto.probeUrl)
        } else {
            settings
        }
        val toProbe = unknown.take(MAX_AUTO_PROBE_NODES)
        val gate = Semaphore(MAX_AUTO_CONCURRENCY)
        val results = coroutineScope {
            toProbe.map { node ->
                async {
                    gate.withPermit {
                        measure(context, node, effectiveSettings, manual = manual)
                    }
                }
            }.awaitAll()
        }
        results.forEach { ms ->
            if (ms in 0 until best) best = ms
        }
        return if (best < Int.MAX_VALUE) best else -1
    }

    internal fun effectiveProtocol(protocol: String, manual: Boolean): String =
        if (!manual && protocol.equals(Pinger.LOAD_PROTOCOL, ignoreCase = true)) {
            Pinger.URL_TEST_PROTOCOL
        } else {
            protocol
        }

    fun unavailableReason(context: Context, protocol: String): String? {
        if (!Pinger.usesRawSocket(protocol) || ProbeRoute.current(context) != null) return null
        return if (CoreManager.isActive) {
            tr("Пинг будет доступен, когда VPN подключится")
        } else {
            tr("Пинг напрямую недоступен: другой VPN не пускает трафик в обход себя")
        }
    }
}
