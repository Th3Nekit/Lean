package com.th3web.lean.data.net

import com.th3web.lean.data.model.Profile

class SubscriptionHwidRequired : IllegalStateException("Subscription requires device identification") {
    companion object {
        fun isRejectionName(name: String): Boolean {
            val text = name.lowercase()
            return NAME_MARKERS.any { it in text }
        }

        fun isPlaceholder(profiles: List<Profile>): Boolean {
            if (profiles.isEmpty() || profiles.size > MAX_PLACEHOLDERS) return false
            if (profiles.none { isRejectionName(it.name) }) return false
            val host = profiles.first { isRejectionName(it.name) }.outbound.server
            return profiles.all { isRejectionName(it.name) || it.outbound.server == host }
        }

        fun isRejectionBody(body: String): Boolean {
            val text = body.removePrefix("\uFEFF").trim()
            if (text.isEmpty() || text.length > MAX_REJECTION_BODY || "://" in text) return false
            val lower = text.lowercase()
            return BODY_MARKERS.any { it in lower }
        }

        fun isRejectionHeaders(headers: Map<String, String>): Boolean =
            REJECTION_HEADERS.any { name ->
                headers[name]?.trim()?.lowercase().let { it == "true" || it == "1" }
            }

        private const val MAX_PLACEHOLDERS = 4
        private const val MAX_REJECTION_BODY = 2_048

        private val BODY_MARKERS = listOf(
            "hwid",
            "device limit",
            "devices limit",
            "max devices",
            "лимит устройств",
            "не поддерживается",
            "not supported",
        )

        private val NAME_MARKERS = BODY_MARKERS + listOf(
            "unsupported",
            "another app",
            "другое приложение",
            "другим приложением",
            "too many devices",
            "превышен лимит",
        )

        private val REJECTION_HEADERS = listOf(
            "x-hwid-not-supported",
            "x-hwid-max-devices-reached",
            "x-hwid-limit",
        )
    }
}
