package com.th3web.lean.core.awg

import java.io.BufferedReader

class AwgNativeLog(
    private val maxLines: Int = MAX_LINES,
    private val exec: (List<String>) -> Process = { ProcessBuilder(it).redirectErrorStream(true).start() },
) {
    fun tail(): List<String> = runCatching {
        val process = exec(
            listOf(
                "logcat",
                "-d",
                "-v",
                "brief",
                "-t",
                maxLines.toString(),
                "*:S",
                "AmneziaWG:V",
                "AmneziaWG/*:V",
            ),
        )
        val lines = process.inputStream.bufferedReader().use(BufferedReader::readLines)
        runCatching { process.destroy() }
        lines.map(String::trim).filter { it.isNotEmpty() && it !in NOISE }
    }.getOrDefault(emptyList())

    private companion object {
        const val MAX_LINES = 60

        val NOISE = setOf("--------- beginning of main", "--------- beginning of system")
    }
}
