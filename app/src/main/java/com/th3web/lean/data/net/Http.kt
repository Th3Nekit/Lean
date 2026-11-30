package com.th3web.lean.data.net

import android.os.Build
import android.util.Log
import com.th3web.lean.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Locale

object Http {
    private const val TAG = "Http"
    private const val MAX_REDIRECTS = 5
    private const val TOTAL_DEADLINE_MS = 45_000L

    data class Response(val body: String, val headers: Map<String, String>)

    @Volatile var hwid: String = ""
    @Volatile var userAgent: String = "Lean/${BuildConfig.VERSION_NAME}"
    @Volatile var deviceLabel: String = ""

    @Volatile var sendHwid: Boolean = false

    @Volatile var appVersion: String = ""

    @Volatile var extraHeaders: Map<String, String> = emptyMap()

    suspend fun get(url: String): Result<String> = getFull(url).map { it.body }

    private fun HttpURLConnection.applyHeaders(ua: String, hwidSent: Boolean) {
        connectTimeout = 15_000
        readTimeout = 15_000
        instanceFollowRedirects = false
        setRequestProperty("User-Agent", ua)
        setRequestProperty("Accept", "*/*")
        setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag())
        setRequestProperty("x-client", "LEAN")
        setRequestProperty("x-device-locale", Locale.getDefault().toString())
        if (appVersion.isNotBlank()) setRequestProperty("x-app-version", appVersion)
        if (hwidSent) {
            setRequestProperty("x-hwid", hwid)
            setRequestProperty("x-device-os", "Android")
            setRequestProperty("x-ver-os", Build.VERSION.RELEASE ?: "")
            if (deviceLabel.isNotBlank()) setRequestProperty("x-device-model", deviceLabel)
        }
        extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
    }

    suspend fun getFull(url: String, userAgentOverride: String? = null): Result<Response> =
        withContext(Dispatchers.IO) { runCatching { fetch(url, userAgentOverride) } }

    private fun fetch(url: String, userAgentOverride: String?): Response {
        val ua = userAgentOverride ?: userAgent
        val identitySent = sendHwid && hwid.isNotBlank()
        var currentUrl = url.substringBefore('#').replace("{hwid}", hwid).replace("{HWID}", hwid)
        val originHost = runCatching { URL(currentUrl).host }.getOrNull().orEmpty()
        val deadline = System.currentTimeMillis() + TOTAL_DEADLINE_MS
        var hops = 0
        while (true) {
            if (System.currentTimeMillis() >= deadline) error("redirect timeout")
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1L).toInt()
            val onOriginHost = originHost.isNotEmpty() &&
                runCatching { URL(currentUrl).host }.getOrNull().equals(originHost, ignoreCase = true)
            val sendIdentity = identitySent && onOriginHost
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                applyHeaders(ua, sendIdentity)
                connectTimeout = minOf(connectTimeout, remaining)
                readTimeout = minOf(readTimeout, remaining)
            }
            try {
                val code = conn.responseCode
                if (code in 300..399 && code != 304) {
                    val location = conn.getHeaderField("Location") ?: error("HTTP $code (no Location)")
                    if (++hops > MAX_REDIRECTS) error("too many redirects")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    continue
                }
                if (code !in 200..299) {
                    val errorBody = conn.errorStream?.use { input ->
                        val bytes = ByteArray(4096)
                        var total = 0
                        while (total < bytes.size) {
                            val count = input.read(bytes, total, bytes.size - total)
                            if (count <= 0) break
                            total += count
                        }
                        String(bytes, 0, total, Charsets.UTF_8)
                    }.orEmpty()
                    if (SubscriptionHwidRequired.isRejectionBody(errorBody)) throw SubscriptionHwidRequired()
                    error("HTTP $code")
                }
                val bytes = conn.inputStream.use { it.readBytes() }
                val body = runCatching {
                    Charsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes)).toString()
                }.getOrElse { String(bytes, Charsets.ISO_8859_1) }
                val headers = buildMap {
                    conn.headerFields.forEach { (k, v) ->
                        if (k != null && v.isNotEmpty()) put(k.lowercase(), v.first())
                    }
                }
                val sniffed = body.removePrefix("\uFEFF").trimStart().firstOrNull()
                val format = when (sniffed) {
                    '[', '{' -> "json"
                    null -> "empty"
                    else -> "base64/text"
                }
                Log.i(
                    TAG,
                    "subscription fetch: ua='$ua' hwid=${if (sendIdentity) "sent" else "off"} " +
                        "code=$code bodyLen=${body.length} format=$format hops=$hops",
                )
                return Response(body, headers)
            } finally {
                conn.disconnect()
            }
        }
    }
}
