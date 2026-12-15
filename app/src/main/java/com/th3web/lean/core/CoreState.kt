package com.th3web.lean.core

sealed interface VpnState {
    data object Disconnected : VpnState
    data object Connecting : VpnState
    data class Connected(val profileId: String) : VpnState
    data object Stopping : VpnState
    data class Error(val message: String) : VpnState
}

data class TrafficStats(
    val uplink: Long = 0,
    val downlink: Long = 0,
    val uplinkTotal: Long = 0,
    val downlinkTotal: Long = 0,
)

data class OutboundNode(
    val tag: String,
    val type: String,
    val delayMs: Int?,
    val name: String = "",
)

data class OutboundGroupState(
    val tag: String,
    val selected: String,
    val items: List<OutboundNode>,
    val confirmed: Boolean = true,
)
