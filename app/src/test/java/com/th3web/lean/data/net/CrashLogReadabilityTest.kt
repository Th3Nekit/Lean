package com.th3web.lean.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogReadabilityTest {
    private fun coreLine(host: String, reason: String) =
        "ERROR[0015] [3928976230 14.29s] connection: open connection to $host:443 " +
            "using outbound/hysteria2[proxy]: dial udp 198.51.100.7:8444: $reason"

    @Test
    fun theReasonAtTheEndOfACoreLineSurvivesTheCut() {
        val lines = (1..CrashRedactor.MAX_LOG_LINES).map {
            val host = "webcast$it-normal-" + "y".repeat(250) + ".tiktokv.com"
            coreLine(host, "operation was canceled")
        }

        val kept = CrashRedactor.logLines(lines)

        assertTrue("the lines must actually have been cut", kept.all { it.length < 400 })
        assertTrue(
            "the failure reason is the only part that diagnoses anything:\n" +
                kept.joinToString("\n"),
            kept.all { it.endsWith("operation was canceled") },
        )
    }

    @Test
    fun anOrdinaryCoreLineFitsWhole() {
        val lines = (1..CrashRedactor.MAX_LOG_LINES).map {
            coreLine("webcast$it-normal-ycru.tiktokv.com", "no recent network activity")
        }

        val kept = CrashRedactor.logLines(lines)

        assertFalse(
            "a plain core line must arrive intact:\n" + kept.first(),
            kept.any { it.contains(CrashRedactor.TRUNCATED) },
        )
    }

    @Test
    fun theHeadOfACutLineStillNamesTheConnection() {
        val kept = CrashRedactor.logLines(
            List(CrashRedactor.MAX_LOG_LINES) { index ->
                coreLine("a".repeat(300) + "$index.example.com", "no recent network activity")
            },
        )

        assertTrue(kept.first().startsWith("ERROR[0015]"))
        assertTrue(kept.first().contains(CrashRedactor.TRUNCATED))
    }

    @Test
    fun aRetryLoopIsCollapsedInsteadOfFloodingTheReport() {
        val loop = (0 until 40).map {
            "ERROR[0044] [174647803 ${32 + it * 0.05}s] router: process DNS packet: " +
                "unpack request: bad question name: dns: buffer size too small"
        }
        val wanted = (1..20).map { coreLine("host$it.example.com", "connection refused") }

        val kept = CrashRedactor.logLines(loop + wanted)

        assertTrue(
            "the repeat must be reported once, with its count",
            kept.any { it.contains("bad question name") && it.contains("×40") },
        )
        assertEquals(
            "collapsing exists to make room — every distinct line must fit",
            20,
            kept.count { it.contains("host") },
        )
    }

    @Test
    fun linesThatOnlyLookAlikeAreAllKept() {
        val lines = (1..30).map { coreLine("host$it.example.com", "i/o timeout") }

        val kept = CrashRedactor.logLines(lines)

        assertEquals(30, kept.size)
        assertFalse(kept.any { it.contains("×") })
    }

    @Test
    fun aReportTooLargeInBytesIsTrimmedInsteadOfLost() {
        val russian = "⚠ туннель не отвечает — сбрасываю соединения и DNS, ".repeat(6)
        val payload = CrashPayload(
            appVersion = "1.1.0",
            exceptionType = "ManualDiagnostics",
            message = "У".repeat(CrashRedactor.MAX_MESSAGE_CHARS),
            stackTrace = "at com.th3web.lean.Ошибка".repeat(400),
            logTail = CrashRedactor.logLines(
                List(CrashRedactor.MAX_LOG_LINES) { "$it $russian" },
            ),
        )

        val encoded = CrashCodec.encodePayload(payload)

        assertTrue(encoded.size < CrashCodec.MAX_REQUEST_BYTES)
        val text = encoded.toString(Charsets.UTF_8)
        assertTrue("the newest lines must survive the trim", text.contains("49 ⚠"))
        assertTrue("the oldest lines must survive the trim", text.contains("0 ⚠"))
    }
}
