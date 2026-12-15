package com.th3web.lean.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.th3web.lean.core.engine.NekoBox

class DozePauseTest {
    private class FakeBox : NekoBox {
        val calls = mutableListOf<String>()
        override fun sleep() { calls += "sleep" }
        override fun wake() { calls += "wake" }
        override fun setAsMain() = Unit
        override fun setV2rayStats(tags: String) = Unit
        override fun start() = Unit
        override fun close() = Unit
        override fun queryStats(tag: String, direction: String): Long = 0
        override fun selectOutbound(tag: String): Boolean = true
    }

    private var enabled = true
    private var box: FakeBox? = FakeBox()
    private fun pause() = DozePause(box = { box }, enabled = { enabled })

    @Test
    fun withTheSwitchOffDozeChangesNothing() {
        enabled = false
        val doze = pause()

        doze.idleChanged(deviceIdle = true)

        assertFalse(doze.paused)
        assertEquals(emptyList<String>(), box?.calls)
    }

    @Test
    fun withTheSwitchOnItFollowsDozeInAndOut() {
        val doze = pause()

        doze.idleChanged(deviceIdle = true)
        assertTrue(doze.paused)
        doze.idleChanged(deviceIdle = false)
        assertFalse(doze.paused)

        assertEquals(listOf("sleep", "wake"), box?.calls)
    }

    @Test
    fun turningTheSwitchOffWakesACoreThatIsAlreadyAsleep() {
        val doze = pause()
        doze.idleChanged(deviceIdle = true)
        assertTrue(doze.paused)

        enabled = false
        doze.settingChanged()

        assertFalse(doze.paused)
        assertEquals(listOf("sleep", "wake"), box?.calls)
    }

    @Test
    fun turningTheSwitchOnWhileAlreadyDozingTakesEffect() {
        enabled = false
        val doze = pause()
        doze.idleChanged(deviceIdle = true)
        assertEquals(emptyList<String>(), box?.calls)

        enabled = true
        doze.settingChanged()

        assertTrue(doze.paused)
        assertEquals(listOf("sleep"), box?.calls)
    }

    @Test
    fun aCoreThatStartsDuringDozeIsToldAboutIt() {
        val doze = pause()

        doze.coreStarted(deviceIdle = true)

        assertTrue(doze.paused)
        assertEquals(listOf("sleep"), box?.calls)
    }

    @Test
    fun aNewCoreDoesNotInheritTheOldOnesPause() {
        val doze = pause()
        doze.coreStarted(deviceIdle = true)
        doze.coreStopped()
        assertFalse(doze.paused)

        box = FakeBox()
        doze.coreStarted(deviceIdle = false)

        assertFalse(doze.paused)
        assertEquals(emptyList<String>(), box?.calls)
    }

    @Test
    fun itSurvivesHavingNoCoreToTalkTo() {
        box = null
        val doze = pause()

        doze.idleChanged(deviceIdle = true)

        assertTrue("state still tracks, it just cannot deliver", doze.paused)
    }

    @Test
    fun wakingFromDozeInvokesOnWakeCallback() {
        var wakes = 0
        val doze = DozePause(box = { box }, enabled = { enabled }, onWake = { wakes++ })

        doze.idleChanged(deviceIdle = true)
        assertEquals(0, wakes)
        doze.idleChanged(deviceIdle = false)
        assertEquals(1, wakes)
        doze.idleChanged(deviceIdle = false)
        assertEquals(1, wakes)
    }
}
