package com.th3web.lean.core.awg

import java.io.ByteArrayInputStream
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AwgNativeLogTest {
    private fun log(
        output: String = "",
        exec: ((List<String>) -> Process)? = null,
    ) = AwgNativeLog(exec = exec ?: { FakeProcess(output) })

    @Test
    fun itDumpsTheCoresTagsAndExitsInsteadOfFollowingTheStream() {
        var command: List<String> = emptyList()
        log(exec = { argv -> command = argv; FakeProcess("") }).tail()

        assertEquals("logcat", command.first())
        assertTrue("must dump and exit: $command", "-d" in command)
        assertTrue("must silence everything else: $command", "*:S" in command)
        assertTrue("must re-enable the core's tag: $command", "AmneziaWG/*:V" in command)
    }

    @Test
    fun theCoresLinesComeBackTrimmedAndFramingIsDropped() {
        val lines = log(
            """
            --------- beginning of main
            E/AmneziaWG/lean-awg-3( 1234): IpcSet: invalid UAPI device key: i1
            D/AmneziaWG/lean-awg-3( 1234): Device started

            """.trimIndent() + "\n",
        ).tail()

        assertEquals(
            listOf(
                "E/AmneziaWG/lean-awg-3( 1234): IpcSet: invalid UAPI device key: i1",
                "D/AmneziaWG/lean-awg-3( 1234): Device started",
            ),
            lines,
        )
    }

    @Test
    fun aPlatformThatRefusesLogcatYieldsNothingRatherThanThrowing() {
        assertEquals(emptyList<String>(), log(exec = { error("no logcat here") }).tail())
    }

    private class FakeProcess(output: String) : Process() {
        private val stream: InputStream = ByteArrayInputStream(output.toByteArray())
        override fun getInputStream(): InputStream = stream
        override fun getOutputStream() = java.io.ByteArrayOutputStream()
        override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))
        override fun waitFor(): Int = 0
        override fun exitValue(): Int = 0
        override fun destroy() = Unit
    }
}
