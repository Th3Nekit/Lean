package com.th3web.lean.core

import android.content.Context
import android.os.PowerManager

internal class TunnelWakeLock(
    context: Context,
    private val enabled: () -> Boolean,
) {
    private val power = runCatching { context.getSystemService(PowerManager::class.java) }.getOrNull()

    private val lock: PowerManager.WakeLock? = runCatching {
        power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, TAG)?.apply { setReferenceCounted(false) }
    }.getOrNull()

    private var wanted = false

    @Synchronized
    fun sessionStarted() {
        wanted = true
        apply()
    }

    @Synchronized
    fun sessionStopped() {
        wanted = false
        apply()
    }

    @Synchronized
    fun settingChanged() = apply()

    @Synchronized
    fun ensureHeld() = apply()

    val held: Boolean get() = runCatching { lock?.isHeld == true }.getOrDefault(false)

    private fun apply() {
        val current = lock ?: return
        val shouldHold = wanted && enabled()
        runCatching {
            if (shouldHold) {
                if (!current.isHeld) current.acquire()
            } else {
                if (current.isHeld) current.release()
            }
        }
    }

    private companion object {
        const val TAG = "lean:tunnel"
    }
}
