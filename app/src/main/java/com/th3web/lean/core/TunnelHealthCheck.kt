package com.th3web.lean.core

internal class TunnelHealthCheck(
    private val failuresBeforeReset: Int = FAILURES_BEFORE_RESET,
    private val failuresBeforeRestart: Int = FAILURES_BEFORE_RESTART,
) {
    sealed interface Action {
        data object None : Action
        data object Reset : Action
        data object Restart : Action
    }

    private var consecutiveFailures = 0

    val failures: Int get() = consecutiveFailures

    fun onProbe(ok: Boolean): Action {
        if (ok) {
            consecutiveFailures = 0
            return Action.None
        }
        consecutiveFailures++
        return when {
            consecutiveFailures >= failuresBeforeRestart -> {
                consecutiveFailures = 0
                Action.Restart
            }
            consecutiveFailures == failuresBeforeReset -> Action.Reset
            else -> Action.None
        }
    }

    fun reset() {
        consecutiveFailures = 0
    }

    companion object {
        const val FAILURES_BEFORE_RESET = 2

        const val FAILURES_BEFORE_RESTART = 4

        const val IDLE_BEFORE_PROBE_MS = 120_000L

        const val IDLE_BEFORE_PROBE_IDLE_MS = 360_000L

        const val RETRY_AFTER_FAILURE_MS = 20_000L

        fun probeDue(
            nowNanos: Long,
            lastDownlinkAtNanos: Long,
            lastProbeAtNanos: Long,
            suspectSinceNanos: Long?,
            idleThresholdMs: Long,
        ): Boolean {
            if (suspectSinceNanos != null) {
                return nowNanos - suspectSinceNanos >= RETRY_AFTER_FAILURE_MS * 1_000_000L
            }
            val idle = idleThresholdMs * 1_000_000L
            return nowNanos - lastDownlinkAtNanos >= idle && nowNanos - lastProbeAtNanos >= idle
        }

        const val PROBE_TIMEOUT_MS = 8_000
    }
}
