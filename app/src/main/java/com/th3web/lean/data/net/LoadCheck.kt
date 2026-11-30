package com.th3web.lean.data.net

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class LoadReading(
    val idleMs: Int,
    val loadedMs: Int,
    val mbps: Double,
    val bytes: Long,
    val starved: Boolean = false,
) {
    val deltaMs: Int get() = (loadedMs - idleMs).coerceAtLeast(0)

    val hold: Hold
        get() = when {
            starved -> Hold.Collapses
            deltaMs <= STEADY_MS -> Hold.Steady
            deltaMs <= SLIPS_MS -> Hold.Slips
            else -> Hold.Collapses
        }

    enum class Hold { Steady, Slips, Collapses }

    companion object {
        const val STEADY_MS = 60

        const val SLIPS_MS = 200
    }
}

object LoadCheck {
    const val STREAMS = 3

    const val WINDOW_MS = 3_000

    const val MAX_BYTES = 16L * 1024 * 1024

    const val RAMP_MS = 900

    private val _results = MutableStateFlow<Map<String, LoadReading>>(emptyMap())
    val results: StateFlow<Map<String, LoadReading>> = _results.asStateFlow()

    private val _inFlight = MutableStateFlow<Set<String>>(emptySet())
    val inFlight: StateFlow<Set<String>> = _inFlight.asStateFlow()

    fun publish(batch: Map<String, LoadReading>) {
        if (batch.isNotEmpty()) _results.update { it + batch }
    }

    suspend fun <T> checking(id: String, block: suspend () -> T): T {
        _inFlight.update { it + id }
        return try {
            block()
        } finally {
            _inFlight.update { it - id }
        }
    }

    fun begin(ids: Collection<String>) {
        _results.update { it - ids.toSet() }
        _inFlight.value = emptySet()
    }

    fun clearInFlight() {
        _inFlight.value = emptySet()
    }

    fun clear() {
        _results.value = emptyMap()
        _inFlight.value = emptySet()
    }
}
