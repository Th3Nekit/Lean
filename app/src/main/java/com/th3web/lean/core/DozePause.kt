package com.th3web.lean.core

import com.th3web.lean.core.engine.NekoBox

internal class DozePause(
    private val box: () -> NekoBox?,
    private val enabled: () -> Boolean,
    private val onWake: () -> Unit = {},
) {
    @Volatile
    var paused: Boolean = false
        private set

    private var idle = false

    fun idleChanged(deviceIdle: Boolean) {
        idle = deviceIdle
        apply()
    }

    fun settingChanged() = apply()

    fun coreStarted(deviceIdle: Boolean) {
        idle = deviceIdle
        paused = false
        apply()
    }

    fun coreStopped() {
        paused = false
    }

    private fun apply() {
        val wanted = idle && enabled()
        if (wanted == paused) return
        paused = wanted
        val current = box() ?: return
        runCatching { if (wanted) current.sleep() else current.wake() }
        if (!wanted) runCatching { onWake() }
    }
}
