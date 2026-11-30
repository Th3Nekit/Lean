package com.th3web.lean.data.net

import org.junit.Assert.assertEquals
import org.junit.Test

class PingerTcpWarmProbeTest {
    @Test
    fun secondProbeFasterThanFirstReportsTheWarmNumber() {
        assertEquals(200, Pinger.warmResult(first = 1400, second = 200))
    }

    @Test
    fun secondProbeNotFasterKeepsTheFirstNumber() {
        assertEquals(50, Pinger.warmResult(first = 50, second = 80))
    }

    @Test
    fun secondProbeEqualToFirstKeepsTheFirstNumber() {
        assertEquals(120, Pinger.warmResult(first = 120, second = 120))
    }

    @Test
    fun aMissedSecondProbeKeepsTheFirstSuccessfulNumber() {
        assertEquals(300, Pinger.warmResult(first = 300, second = -1))
    }
}
