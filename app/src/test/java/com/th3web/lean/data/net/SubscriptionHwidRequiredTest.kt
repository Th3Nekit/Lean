package com.th3web.lean.data.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile

class SubscriptionHwidRequiredTest {
    private fun server(name: String, host: String = "0.0.0.0") =
        Profile(name = name, outbound = Outbound.Vless(server = host, serverPort = 443, uuid = "u"))

    @Test
    fun thePanelsStandinNamesAreRecognised() {
        listOf(
            "→ App not supported",
            "Приложение не поддерживается",
            "⚠️ Отправьте HWID",
            "Превышен лимит устройств",
            "Device limit reached",
        ).forEach { assertTrue(it, SubscriptionHwidRequired.isRejectionName(it)) }
    }

    @Test
    fun ordinaryServerNamesAreNot() {
        listOf("🇩🇪 Germany", "Нидерланды #2", "Финляндия · обход", "LTE whitelist").forEach {
            assertFalse(it, SubscriptionHwidRequired.isRejectionName(it))
        }
    }

    @Test
    fun aLoneStandinAndItsCompanionLinesAreAPlaceholderList() {
        assertTrue(SubscriptionHwidRequired.isPlaceholder(listOf(server("→ App not supported"))))
        assertTrue(
            SubscriptionHwidRequired.isPlaceholder(
                listOf(server("→ Приложение не поддерживается"), server("→ Напишите в поддержку")),
            ),
        )
    }

    @Test
    fun anInfoLineAmongRealServersDoesNotTurnTheListIntoARefusal() {
        val list = listOf(
            server("📱 Лимит устройств: 3", host = "0.0.0.0"),
            server("🇩🇪 Germany", host = "de.example.com"),
            server("🇫🇮 Finland", host = "fi.example.com"),
        )
        assertFalse(SubscriptionHwidRequired.isPlaceholder(list))
        assertFalse(SubscriptionHwidRequired.isPlaceholder(emptyList()))
    }

    @Test
    fun aShortRefusalBodyIsRecognisedAListOfLinksNeverIs() {
        assertTrue(SubscriptionHwidRequired.isRejectionBody("""{"message":"HWID header is required"}"""))
        assertTrue(SubscriptionHwidRequired.isRejectionBody("﻿Приложение не поддерживается"))
        assertFalse(SubscriptionHwidRequired.isRejectionBody(""))
        assertFalse(
            SubscriptionHwidRequired.isRejectionBody(
                "vless://u@de.example.com:443#HWID-free Germany\nvless://u@fi.example.com:443#Finland",
            ),
        )
    }

    @Test
    fun onlyTheRefusalHeadersCountNotThePanelSayingHWIDIsInUse() {
        assertTrue(SubscriptionHwidRequired.isRejectionHeaders(mapOf("x-hwid-not-supported" to "true")))
        assertTrue(SubscriptionHwidRequired.isRejectionHeaders(mapOf("x-hwid-max-devices-reached" to "1")))
        assertFalse(SubscriptionHwidRequired.isRejectionHeaders(mapOf("x-hwid-active" to "true")))
        assertFalse(SubscriptionHwidRequired.isRejectionHeaders(mapOf("x-hwid-not-supported" to "false")))
    }
}
