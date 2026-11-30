package com.th3web.lean.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalResolverTest {
    @Test
    fun cancelInterruptsLookupAndSuppressesALateNativeCallback() {
        var interrupts = 0
        var reports = 0
        val completion = DnsLookupCompletion { interrupts++ }

        completion.cancel()
        val reported = completion.report { reports++ }
        completion.cancel()

        assertEquals(1, interrupts)
        assertEquals(0, reports)
        assertFalse(reported)
    }

    @Test
    fun completedLookupSuppressesALateCancellation() {
        var interrupts = 0
        var reports = 0
        val completion = DnsLookupCompletion { interrupts++ }

        assertTrue(completion.report { reports++ })
        completion.cancel()

        assertEquals(1, reports)
        assertEquals(0, interrupts)
    }

    @Test
    fun aLastresortFailureCannotAnswerAnAlreadyAnsweredLookup() {
        var answers = 0
        var failures = 0
        val completion = DnsLookupCompletion { }

        completion.report { answers++ }
        val late = completion.report { failures++ }

        assertEquals(1, answers)
        assertEquals(0, failures)
        assertFalse("the second report must be refused outright", late)
    }
}
