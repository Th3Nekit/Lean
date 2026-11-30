package com.th3web.lean.data.net

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
sealed interface TransferVerdict {
    data class Passed(val ms: Int) : TransferVerdict

    data object Cut : TransferVerdict

    data object Failed : TransferVerdict

    data object Unchecked : TransferVerdict

    companion object {
        fun ofDownload(received: Int, expected: Int): TransferVerdict? = when {
            received >= expected -> null
            received > 0 -> Cut
            else -> Failed
        }
    }
}

object TransferCheck {
    const val DOWNLOAD_BYTES = 64 * 1024
    const val UPLOAD_BYTES = 32 * 1024

    private val _results = MutableStateFlow<Map<String, TransferVerdict>>(emptyMap())
    val results: StateFlow<Map<String, TransferVerdict>> = _results.asStateFlow()

    private val _inFlight = MutableStateFlow<Set<String>>(emptySet())
    val inFlight: StateFlow<Set<String>> = _inFlight.asStateFlow()

    fun publish(batch: Map<String, TransferVerdict>) {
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
}
