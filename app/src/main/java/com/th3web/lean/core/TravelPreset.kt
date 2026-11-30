package com.th3web.lean.core

import com.th3web.lean.data.Settings

internal object TravelPreset {
    const val PING_TIMEOUT_MS = 1_500

    const val PING_PROTOCOL = "TCP"

    val FIELDS = setOf(
        "pingProtocol",
        "pingTimeoutMs",
        "auto_failover",
        "autoRecover",
        "wakeLock",
        "reset_connections_on_network_change",
        "dozePause",
    )

    fun apply(current: Settings): Settings = current.copy(
        pingProtocol = PING_PROTOCOL,
        pingTimeoutMs = PING_TIMEOUT_MS,
        autoFailover = true,
        autoRecover = true,
        resetConnectionsOnNetworkChange = true,
        wakeLock = true,
        dozePause = false,
    )

    fun holds(settings: Settings): Boolean = apply(settings) == settings
}
