package com.th3web.lean.data

import android.content.Context

object ClientSpoof {
    private val HAPP_PLATFORMS = mapOf(
        "Android" to HappShape(version = "4.1.0", idDigits = 20),
        "ios" to HappShape(version = "5.2.0", idDigits = 13),
        "Windows" to HappShape(version = "3.3.6", idDigits = 13),
    )

    private val HAPP_LEGACY_PLATFORMS = mapOf(
        "chrome-android" to "Android",
        "chrome-win" to "Windows",
        "chrome-linux" to "Windows",
    )

    private const val HAPP_DEFAULT_PLATFORM = "Android"

    private data class HappShape(val version: String, val idDigits: Int)

    private const val V2RAYTUN_UA = "v2raytun/android"

    data class Resolved(
        val userAgent: String,
        val hwid: String,
        val extraHeaders: Map<String, String>,
    )

    fun resolveUa(token: String, defaultUa: String, context: Context): String = when {
        token.startsWith("happ:") -> {
            val stored = token.substringAfter("happ:")
            val platform = HAPP_LEGACY_PLATFORMS[stored]
                ?: stored.takeIf { it in HAPP_PLATFORMS }
                ?: HAPP_DEFAULT_PLATFORM
            val shape = requireNotNull(HAPP_PLATFORMS[platform])
            "Happ/${shape.version}/$platform/${HwId.happUaId(context, shape.idDigits)}"
        }
        token == "v2raytun" -> V2RAYTUN_UA
        token.isEmpty() -> defaultUa
        else -> token
    }

    fun resolve(token: String, defaultUa: String, context: Context): Resolved = when {
        token.startsWith("happ:") -> Resolved(
            userAgent = resolveUa(token, defaultUa, context),
            hwid = HwId.happHwid(context),
            extraHeaders = mapOf(
                "X-Bundle-ID" to "su.happ.proxyutility",
                "X-API-Version" to "1.0",
            ),
        )
        token.startsWith("INCY/", ignoreCase = true) -> Resolved(
            userAgent = token,
            hwid = HwId.get(context),
            extraHeaders = mapOf(
                "x-client" to "INCY",
                "X-Device-ID" to HwId.get(context),
            ),
        )
        token == "v2raytun" -> Resolved(V2RAYTUN_UA, HwId.get(context), emptyMap())
        else -> Resolved(resolveUa(token, defaultUa, context), HwId.get(context), emptyMap())
    }
}
