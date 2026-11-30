package com.th3web.lean.core

import com.th3web.lean.core.tun.TunRuntimePolicy
import com.th3web.lean.data.RoutingMode
import com.th3web.lean.data.Settings

internal fun Settings.toTunRuntimePolicy() = TunRuntimePolicy(
    ipv6Enabled = ipv6,
    bypassPrivateNetworks = bypassLan && routingMode != RoutingMode.GLOBAL,
    killSwitch = killSwitch,
    perAppMode = perAppMode,
    perAppPackages = perAppPackages,
    wgMtu = wgMtu,
    proxyIpAddresses = proxyIpAddresses,
)
