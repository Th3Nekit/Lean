package com.th3web.lean.core.tun

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunLeaseTest {
    @Test
    fun borrowKeepsJavaOwnershipAndCloseIsIdempotent() {
        val handle = FakeHandle(42)
        val lease = TunLease(handle)

        assertEquals(42, lease.borrowFd())
        assertEquals(42, lease.borrowFd())
        assertFalse(handle.detached)

        lease.close()
        lease.close()
        assertEquals(1, handle.closeCalls)
    }

    @Test
    fun detachTransfersOwnershipExactlyOnce() {
        val handle = FakeHandle(73)
        val lease = TunLease(handle)

        assertEquals(73, lease.detachFd())
        assertTrue(handle.detached)
        assertFails { lease.detachFd() }

        lease.close()
        assertEquals(0, handle.closeCalls)
    }

    @Test
    fun borrowAfterCloseFails() {
        val lease = TunLease(FakeHandle(9))
        lease.close()
        assertFails { lease.borrowFd() }
    }

    @Test
    fun closeLeaseBoundedReturnsPromptlyWhenHandleCloseStalls() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val handle = object : TunHandle {
            override val fd: Int = 55
            override fun detachFd(): Int = 55
            override fun close() {
                entered.countDown()
                release.await(5, TimeUnit.SECONDS)
                finished.countDown()
            }
        }
        val lease = TunLease(handle)
        val started = System.nanoTime()
        val completedWithinBudget = closeLeaseBounded(lease, waitMs = 80L)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000L

        assertFalse(completedWithinBudget)
        assertTrue("closeLeaseBounded stalled for ${elapsedMs}ms", elapsedMs < 500L)
        assertTrue(entered.await(1, TimeUnit.SECONDS))
        release.countDown()
        assertTrue(finished.await(1, TimeUnit.SECONDS))
    }

    @Test
    fun closeLeaseBoundedReturnsTrueWhenHandleClosesFast() {
        val handle = FakeHandle(19)
        val lease = TunLease(handle)

        assertTrue(closeLeaseBounded(lease, waitMs = 200L))
        assertEquals(1, handle.closeCalls)
    }

    private fun assertFails(block: () -> Unit) {
        checkNotNull(runCatching(block).exceptionOrNull())
    }

    private class FakeHandle(override val fd: Int) : TunHandle {
        var detached = false
        var closeCalls = 0

        override fun detachFd(): Int {
            check(!detached)
            detached = true
            return fd
        }

        override fun close() {
            closeCalls++
        }
    }
}
