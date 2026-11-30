package com.th3web.lean.core

internal class TunnelStallWatch(
    private val stallAfterMs: Long = STALL_AFTER_MS,
    private val minUplinkBytes: Long = MIN_UPLINK_BYTES,
    private val minFailures: Long = MIN_FAILURES,
    private val rearmAfterMs: Long = REARM_AFTER_MS,
) {
    private var lastUplink = -1L
    private var lastDownlink = -1L
    private var lastFailures = 0L
    private var downlinkMovedAt = 0L
    private var uplinkSinceDownlink = 0L
    private var failuresSinceDownlink = 0L
    private var firedAt = 0L
    private var armed = true

    fun sample(
        uplinkTotal: Long,
        downlinkTotal: Long,
        failureTotal: Long,
        nowNanos: Long,
    ): Boolean {
        if (lastUplink < 0 ||
            uplinkTotal < lastUplink ||
            downlinkTotal < lastDownlink ||
            failureTotal < lastFailures
        ) {
            reset(uplinkTotal, downlinkTotal, failureTotal, nowNanos)
            return false
        }
        if (downlinkTotal > lastDownlink) {
            lastDownlink = downlinkTotal
            downlinkMovedAt = nowNanos
            uplinkSinceDownlink = 0
            failuresSinceDownlink = 0
            lastUplink = uplinkTotal
            lastFailures = failureTotal
            armed = true
            return false
        }
        uplinkSinceDownlink += uplinkTotal - lastUplink
        failuresSinceDownlink += failureTotal - lastFailures
        lastUplink = uplinkTotal
        lastFailures = failureTotal
        if (!armed) {
            if (nowNanos - firedAt < rearmAfterMs * 1_000_000L) return false
            armed = true
            downlinkMovedAt = nowNanos
            uplinkSinceDownlink = 0
            failuresSinceDownlink = 0
            return false
        }
        if (uplinkSinceDownlink < minUplinkBytes && failuresSinceDownlink < minFailures) {
            return false
        }
        if (nowNanos - downlinkMovedAt < stallAfterMs * 1_000_000L) return false
        armed = false
        firedAt = nowNanos
        return true
    }

    fun reset(
        uplinkTotal: Long = 0,
        downlinkTotal: Long = 0,
        failureTotal: Long = 0,
        nowNanos: Long = 0,
    ) {
        lastUplink = uplinkTotal
        lastDownlink = downlinkTotal
        lastFailures = failureTotal
        downlinkMovedAt = nowNanos
        uplinkSinceDownlink = 0
        failuresSinceDownlink = 0
        firedAt = nowNanos
        armed = true
    }

    companion object {
        const val STALL_AFTER_MS = 45_000L

        const val MIN_UPLINK_BYTES = 16 * 1024L

        const val MIN_FAILURES = 4L

        const val REARM_AFTER_MS = 4L * 60 * 1_000
    }
}
