package com.th3web.lean.core

import com.th3web.lean.data.Settings
import com.th3web.lean.data.net.PhysicalNetwork

internal object NetworkRule {
    const val OFF = "__off__"

    sealed interface Action {
        data class Switch(val profileId: String) : Action

        data object Disconnect : Action

        data object Stay : Action
    }

    fun target(settings: Settings, link: PhysicalNetwork.Link): String? {
        if (!settings.networkRules) return null
        val raw = when (link) {
            PhysicalNetwork.Link.Cellular -> settings.mobileProfileId
            PhysicalNetwork.Link.Wifi, PhysicalNetwork.Link.Ethernet -> settings.wifiProfileId
            PhysicalNetwork.Link.Other -> ""
        }
        return raw.takeIf { it.isNotBlank() }
    }

    fun decide(settings: Settings, link: PhysicalNetwork.Link, running: String?): Action {
        val target = target(settings, link) ?: return Action.Stay
        if (target == OFF) return if (running == null) Action.Stay else Action.Disconnect
        if (target == running) return Action.Stay
        return Action.Switch(target)
    }

    fun onConnect(settings: Settings, link: PhysicalNetwork.Link, fallback: String?): String? {
        val target = target(settings, link) ?: return fallback
        return if (target == OFF) fallback else target
    }
}
