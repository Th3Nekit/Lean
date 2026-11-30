package com.th3web.lean.core.connection

import com.th3web.lean.core.VpnState

interface ServiceStateTarget {
    fun setState(state: VpnState)
    fun clearTraffic()
    fun clearGroups()
    fun showConnectingNotification()
    fun showConnectedNotification(profileId: String)
    fun removeForeground()
}

class ServiceStatePublisher(
    private val target: ServiceStateTarget,
) : ConnectionStatePublisher {
    private val lock = Any()
    private var currentGeneration = 0L
    private var destroyed = false
    private var terminalStatePublished = false

    private var lastTerminalWasError = false

    override fun onCommandSubmitted(command: ConnectionCommand) {
        synchronized(lock) {
            if (destroyed || command.generation <= currentGeneration) return
            currentGeneration = command.generation
            when (command.desired) {
                DesiredConnection.Stopped -> {
                    if (lastTerminalWasError) return
                    terminalStatePublished = false
                    target.setState(VpnState.Stopping)
                }
                is DesiredConnection.Running -> {
                    lastTerminalWasError = false
                    terminalStatePublished = false
                    target.setState(VpnState.Connecting)
                    target.showConnectingNotification()
                }
            }
        }
    }

    override fun publish(command: ConnectionCommand, state: ConnectionState) {
        synchronized(lock) {
            if (destroyed || command.generation != currentGeneration) return
            when (state) {
                is ConnectionState.Connected -> {
                    target.setState(VpnState.Connected(state.profileId))
                    target.showConnectedNotification(state.profileId)
                }

                ConnectionState.Disconnected -> finish(VpnState.Disconnected)
                is ConnectionState.Error -> {
                    lastTerminalWasError = true
                    finish(VpnState.Error(state.message))
                }
            }
        }
    }

    fun onDestroyed() {
        synchronized(lock) {
            if (destroyed) return
            destroyed = true
            if (!terminalStatePublished) finish(VpnState.Disconnected)
        }
    }

    private fun finish(state: VpnState) {
        terminalStatePublished = true
        target.clearTraffic()
        target.clearGroups()
        if (!(lastTerminalWasError && state is VpnState.Disconnected)) {
            target.setState(state)
        }
        target.removeForeground()
    }
}
