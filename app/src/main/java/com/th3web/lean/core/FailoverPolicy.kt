package com.th3web.lean.core

import com.th3web.lean.data.model.Profile

internal object FailoverPolicy {
    const val RETRIES_BEFORE_SWITCH = 2

    class Round {
        private var profileId: String? = null
        private val tried = mutableSetOf<String>()
        var attempts: Int = 0
            private set

        @Synchronized
        fun next(failed: String, candidates: List<Profile>): Move {
            if (profileId != failed) {
                profileId = failed
                attempts = 0
            }
            attempts++
            tried += failed
            return FailoverPolicy.next(failed, attempts, tried, candidates)
        }

        @Synchronized
        fun reset() {
            profileId = null
            attempts = 0
            tried.clear()
        }
    }

    fun delayMs(attempt: Int): Long = when {
        attempt <= 1 -> 1_500L
        attempt == 2 -> 4_000L
        else -> 10_000L
    }

    sealed interface Move {
        data class Retry(val profileId: String) : Move
        data class Switch(val from: String, val to: String) : Move
        data object Stop : Move
    }

    fun next(
        failed: String,
        attempts: Int,
        tried: Set<String>,
        candidates: List<Profile>,
    ): Move {
        if (attempts <= RETRIES_BEFORE_SWITCH) return Move.Retry(failed)
        val next = candidates
            .asSequence()
            .filterNot { it.id == failed || it.id in tried }
            .filterNot { it.excludedFromTest }
            .sortedBy { p -> p.latencyMs?.takeIf { it >= 0 } ?: Int.MAX_VALUE }
            .firstOrNull()
            ?: return Move.Stop
        return Move.Switch(from = failed, to = next.id)
    }
}
