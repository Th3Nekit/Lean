package com.th3web.lean.core.network

data class DefaultNetworkKey(
    val handle: Long,
    val interfaceName: String,
    val addresses: Set<String> = emptySet(),
)

sealed interface DefaultNetworkTransition {
    data class Initial(val current: DefaultNetworkKey) : DefaultNetworkTransition

    data class Handover(
        val previous: DefaultNetworkKey,
        val current: DefaultNetworkKey,
    ) : DefaultNetworkTransition

    data object Duplicate : DefaultNetworkTransition
}

enum class DefaultNetworkRegistration {
    DEFAULT,
    DEFAULT_WITH_HANDLER,
    REQUEST,
    BEST_MATCHING,
}

fun defaultNetworkRegistration(sdk: Int): DefaultNetworkRegistration = when {
    sdk >= 31 -> DefaultNetworkRegistration.BEST_MATCHING
    sdk >= 28 -> DefaultNetworkRegistration.REQUEST
    sdk >= 26 -> DefaultNetworkRegistration.DEFAULT_WITH_HANDLER
    else -> DefaultNetworkRegistration.DEFAULT
}

class DefaultNetworkCallbackGate {
    private var sequence = 0L
    private var current = 0L

    @Synchronized
    fun open(): Long = (++sequence).also { current = it }

    @Synchronized
    fun accepts(registration: Long): Boolean =
        registration != 0L && registration == current

    @Synchronized
    fun close(registration: Long) {
        if (current == registration) current = 0L
    }
}

class DefaultNetworkState {
    var current: DefaultNetworkKey? = null
        private set

    private var lastLost: DefaultNetworkKey? = null

    fun available(
        handle: Long,
        interfaceName: String,
        addresses: Set<String> = emptySet(),
    ): Boolean {
        return update(handle, interfaceName, addresses) != DefaultNetworkTransition.Duplicate
    }

    fun update(
        handle: Long,
        interfaceName: String,
        addresses: Set<String> = emptySet(),
    ): DefaultNetworkTransition {
        val next = DefaultNetworkKey(handle, interfaceName, addresses)
        val live = current
        if (live != null && live.handle == handle && live.interfaceName == interfaceName) {
            val lostAddress = addresses.isNotEmpty() && live.addresses.any { it !in addresses }
            if (addresses.isNotEmpty()) current = next
            if (!lostAddress) return DefaultNetworkTransition.Duplicate
            lastLost = null
            return DefaultNetworkTransition.Handover(previous = live, current = next)
        }

        val previous = live ?: lastLost
        current = next
        lastLost = null
        return if (previous == null) {
            DefaultNetworkTransition.Initial(next)
        } else {
            DefaultNetworkTransition.Handover(previous, next)
        }
    }

    fun lost(handle: Long): Boolean {
        if (current?.handle != handle) return false
        lastLost = current
        current = null
        return true
    }

    fun clear() {
        current = null
        lastLost = null
    }
}
