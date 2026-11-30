package com.th3web.lean.data.parse

import android.util.Base64

fun decodeBase64Tolerant(input: String): String? =
    decodeBase64TolerantBytes(input)?.toString(Charsets.UTF_8)

fun looksLikeBase64(s: String): Boolean {
    val t = s.trim()
    if (t.isEmpty() || t.contains("://")) return false
    return t.all { it.isLetterOrDigit() || it in "+/-_=\n\r " }
}

fun decodeBase64TolerantBytes(input: String): ByteArray? {
    val cleaned = input.filterNot(Char::isWhitespace)
    if (cleaned.isEmpty()) return null
    val padded = when (cleaned.length % 4) {
        1 -> return null
        2 -> "$cleaned=="
        3 -> "$cleaned="
        else -> cleaned
    }
    val urlSafe = cleaned.any { it == '-' || it == '_' } && cleaned.none { it == '+' || it == '/' }
    val primary = if (urlSafe) Base64.URL_SAFE else 0
    val secondary = if (urlSafe) 0 else Base64.URL_SAFE
    return decodeWhole(padded, primary) ?: decodeWhole(padded, secondary)
}

private fun decodeWhole(padded: String, alphabet: Int): ByteArray? {
    val bytes = runCatching {
        Base64.decode(padded, Base64.NO_WRAP or alphabet)
    }.getOrNull() ?: return null
    return bytes.takeIf { it.size >= expectedDecodedSize(padded) }
}

private fun expectedDecodedSize(padded: String): Int {
    val pad = padded.takeLast(2).count { it == '=' }
    return padded.length / 4 * 3 - pad
}

fun gunzip(bytes: ByteArray): String? = runCatching {
    java.util.zip.GZIPInputStream(bytes.inputStream())
        .bufferedReader(Charsets.UTF_8)
        .use { it.readText() }
}.getOrNull()
