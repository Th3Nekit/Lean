package com.th3web.lean.data.net

import com.th3web.lean.core.LocalProxyAuth

internal object CrashRedactor {
    const val MAX_MESSAGE_CHARS = 1_000
    const val MAX_STACK_TRACE_CHARS = 12_000
    const val MAX_LOG_LINES = 50
    const val MAX_LOG_LINE_CHARS = 512

    const val MAX_LOG_TOTAL_CHARS = 14_000

    private const val LOG_TAIL_CHARS = 80
    const val FAULT_CONTEXT_LINES = 8
    const val REDACTED = "[REDACTED]"
    const val TRUNCATED = "…[TRUNCATED]"

    private const val MAX_SCAN_CHARS = 64 * 1024

    private val unsafeControls = Regex(
        "[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F-\\u009F" +
            "\\u200B\\u200C\\u200D\\u2060\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]",
    )
    private val pemPrivateKey = Regex(
        "-----BEGIN(?: [A-Z0-9]+)* PRIVATE KEY-----[\\s\\S]*?" +
            "(?:-----END(?: [A-Z0-9]+)* PRIVATE KEY-----|\\z)",
        RegexOption.IGNORE_CASE,
    )
    private val shareLine = Regex(
        "\\b(?:vless|vmess|trojan|ss|hysteria2?|hy2|tuic|wireguard|wg|awg)://" +
            "[^\\s\\r\\n]+",
        RegexOption.IGNORE_CASE,
    )
    private val uriUserInfo = Regex(
        "\\b([a-z][a-z0-9+.-]*://)[^\\s/@]+@",
        RegexOption.IGNORE_CASE,
    )
    private val authorizationHeader = Regex(
        "\\b(authorization\\s*:\\s*)(?:bearer\\s+)?[^\\s,;]+",
        RegexOption.IGNORE_CASE,
    )
    private val bearerToken = Regex(
        "\\bbearer\\s+[A-Za-z0-9._~+/=-]+",
        RegexOption.IGNORE_CASE,
    )
    private val sensitiveAssignment = Regex(
        "\\b([\"']?)(" +
            "private[ _-]?key|" +
            "preshared[ _-]?key|" +
            "pass(?:word|wd)?|pwd|" +
            "auth(?:[ _-]?(?:str|entication|token))?|" +
            "authorization|cookie|" +
            "access[ _-]?token|refresh[ _-]?token|" +
            "api[ _-]?key|client[ _-]?secret|" +
            "subscription(?:[ _-]?(?:url|link))?|sub(?:[ _-]?(?:url|link))?|" +
            "token|secret" +
            ")\\b([\"']?)(\\s*[:=]\\s*)" +
            "(?:\"[^\"]*\"|'[^']*'|[^\\s,;}]+)",
        RegexOption.IGNORE_CASE,
    )
    private val uuid = Regex(
        "\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b",
        RegexOption.IGNORE_CASE,
    )

    fun message(value: String?): String = redact(value.orEmpty(), MAX_MESSAGE_CHARS)

    fun stackTrace(value: String?): String = redact(value.orEmpty(), MAX_STACK_TRACE_CHARS)

    fun logLine(value: String?): String {
        val oneLine = value.orEmpty().replace('\r', ' ').replace('\n', ' ')
        return redact(oneLine, MAX_LOG_LINE_CHARS, keepTail = true)
    }

    private val goFatalMarker = Regex(
        """^\s*(fatal error:|panic:|\[signal |runtime: |unexpected signal)""",
        RegexOption.IGNORE_CASE,
    )

    private val coreLinePrefix = Regex("""^[A-Za-z]+\[\d+]\s+\[\d+\s+[\d.]+m?s]\s*""")

    private fun collapseRepeats(values: List<String>): List<String> {
        val out = ArrayList<String>(values.size)
        var index = 0
        while (index < values.size) {
            val key = coreLinePrefix.replace(values[index], "")
            var end = index + 1
            while (end < values.size && coreLinePrefix.replace(values[end], "") == key) end++
            val repeats = end - index
            out += if (repeats > 1) "${values[index]}  ×$repeats" else values[index]
            index = end
        }
        return out
    }

    fun logLines(rawValues: List<String>): List<String> {
        if (rawValues.isEmpty()) return emptyList()
        val values = collapseRepeats(rawValues)
        val fault = values.indexOfFirst { goFatalMarker.containsMatchIn(it) }
        val selected = if (fault >= 0) {
            values.drop((fault - FAULT_CONTEXT_LINES).coerceAtLeast(0)).take(MAX_LOG_LINES)
        } else {
            values.takeLast(MAX_LOG_LINES)
        }
        val perLineLimit = minOf(
            MAX_LOG_LINE_CHARS,
            MAX_LOG_TOTAL_CHARS / selected.size,
        )
        val result = ArrayList<String>(selected.size)
        var retainedChars = 0
        for (raw in selected) {
            val remaining = MAX_LOG_TOTAL_CHARS - retainedChars
            val limit = minOf(perLineLimit, remaining)
            val line = bound(logLine(raw), limit, raw.length > limit, keepTail = true)
            result += line
            retainedChars += line.length
        }
        return result
    }

    private fun redact(value: String, maxChars: Int, keepTail: Boolean = false): String {
        if (maxChars <= 0 || value.isEmpty()) return ""
        val scanLimit = minOf(
            MAX_SCAN_CHARS,
            maxOf(8_192, maxChars * 4 + TRUNCATED.length),
        )
        val inputWasTruncated = value.length > scanLimit
        var safe = value.take(scanLimit)
        safe = unsafeControls.replace(safe, "")
        safe = pemPrivateKey.replace(safe, REDACTED)
        safe = shareLine.replace(safe, REDACTED)
        safe = uriUserInfo.replace(safe) { match -> "${match.groupValues[1]}$REDACTED@" }
        safe = authorizationHeader.replace(safe) { match ->
            "${match.groupValues[1]}$REDACTED"
        }
        safe = bearerToken.replace(safe, REDACTED)
        safe = sensitiveAssignment.replace(safe) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}" +
                "${match.groupValues[3]}${match.groupValues[4]}$REDACTED"
        }
        safe = uuid.replace(safe, REDACTED)
        if (LocalProxyAuth.password.isNotEmpty() && safe.contains(LocalProxyAuth.password)) {
            safe = safe.replace(LocalProxyAuth.password, REDACTED)
        }
        return bound(safe, maxChars, inputWasTruncated || safe.length > maxChars, keepTail)
    }

    private fun bound(
        value: String,
        maxChars: Int,
        truncated: Boolean,
        keepTail: Boolean = false,
    ): String {
        if (maxChars <= 0) return ""
        if (!truncated && value.length <= maxChars) return value
        if (maxChars <= TRUNCATED.length) return TRUNCATED.take(maxChars)
        val budget = maxChars - TRUNCATED.length
        if (!keepTail || value.length <= budget) {
            return value.take(minOf(value.length, budget)).trimEnd() + TRUNCATED
        }
        val tailLength = minOf(budget / 2, LOG_TAIL_CHARS)
        val headLength = budget - tailLength
        return value.take(headLength).trimEnd() + TRUNCATED +
            value.takeLast(tailLength).trimStart()
    }
}
