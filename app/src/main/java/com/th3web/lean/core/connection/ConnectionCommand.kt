package com.th3web.lean.core.connection

sealed interface DesiredConnection {
    data object Stopped : DesiredConnection

    data class Running(
        val profileId: String,
        val restart: Boolean = false,
    ) : DesiredConnection
}

data class ConnectionCommand(
    val generation: Long,
    val desired: DesiredConnection,
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState

    data class Connected(
        val profileId: String,
    ) : ConnectionState

    data class Error(
        val message: String,
    ) : ConnectionState
}

interface ConnectionSession {
    val profileId: String

    suspend fun close()
}

fun interface ConnectionRuntime {
    suspend fun start(command: ConnectionCommand): ConnectionSession
}

fun interface ConnectionStatePublisher {
    fun onCommandSubmitted(command: ConnectionCommand) {}

    fun publish(command: ConnectionCommand, state: ConnectionState)
}
