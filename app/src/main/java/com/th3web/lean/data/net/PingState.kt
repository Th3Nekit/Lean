package com.th3web.lean.data.net

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object PingState {
    private val _inFlight = MutableStateFlow<Set<String>>(emptySet())

    val inFlight: StateFlow<Set<String>> = _inFlight.asStateFlow()

    suspend fun <T> probing(id: String, block: suspend () -> T): T {
        _inFlight.update { it + id }
        return try {
            block()
        } finally {
            _inFlight.update { it - id }
        }
    }

    private val _substituted = MutableStateFlow(0)

    val substituted: StateFlow<Int> = _substituted.asStateFlow()

    fun countSubstitution() {
        _substituted.update { it + 1 }
    }

    fun clear() {
        _inFlight.value = emptySet()
    }

    fun beginSweep() {
        _inFlight.value = emptySet()
        _substituted.value = 0
    }
}
