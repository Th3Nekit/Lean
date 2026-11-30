package com.th3web.lean.core

import android.content.Context
import com.th3web.lean.data.Settings
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.net.LoadCheck
import com.th3web.lean.data.net.LoadReading
import com.th3web.lean.data.net.Pinger
import com.th3web.lean.data.net.ProbeRoute
import com.th3web.lean.ui.tr

internal object ServerPing {
    suspend fun measure(
        context: Context,
        outbound: Outbound,
        settings: Settings,
        id: String? = null,
        manual: Boolean = false,
    ): Int {
        val protocol = effectiveProtocol(settings.pingProtocol, manual)
        val route = if (Pinger.usesRawSocket(protocol)) {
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
