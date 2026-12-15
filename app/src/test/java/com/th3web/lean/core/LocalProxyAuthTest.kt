package com.th3web.lean.core

import com.th3web.lean.core.plugin.PluginConfig
import com.th3web.lean.data.Settings
import com.th3web.lean.data.SettingsDefaults
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.TransportSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalProxyAuthTest {
    private val vless = Outbound.Vless(
        server = "de.example.com",
        serverPort = 443,
        uuid = "b831381d-6324-4d53-ad4f-8cda48b30811",
    )

    private val xhttp = vless.copy(transport = TransportSettings(type = "xhttp", path = "/a", mode = "packet-up"))

    private fun inbounds(json: String): List<JsonObject> =
        Json.parseToJsonElement(json).jsonObject.getValue("inbounds").jsonArray.map { it.jsonObject }

    private fun outbounds(json: String): List<JsonObject> =
        Json.parseToJsonElement(json).jsonObject.getValue("outbounds").jsonArray.map { it.jsonObject }

    private fun JsonObject.tag(): String = getValue("tag").jsonPrimitive.content

    private fun JsonObject.singleUser(): JsonObject = getValue("users").jsonArray.single().jsonObject

    @Test
    fun eachPasswordIsFresh() {
        val passwords = List(50) { LocalProxyAuth.newPassword() }

        assertEquals(50, passwords.toSet().size)
        passwords.forEach { password ->
            assertEquals(24, password.length)
            assertTrue(password.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' })
        }
    }

    @Test
    fun credentialsOnlyForLoopbackProxy() {
        assertTrue(LocalProxyAuth.answers("SOCKS5", "127.0.0.1", proxyRequest = false))
        assertTrue(LocalProxyAuth.answers("socks5", "localhost", proxyRequest = false))
        assertTrue(LocalProxyAuth.answers("https", "127.0.0.1", proxyRequest = true))
        assertFalse(LocalProxyAuth.answers("SOCKS5", "10.8.0.1", proxyRequest = false))
        assertFalse(LocalProxyAuth.answers("https", "api.example.com", proxyRequest = true))
        assertFalse(LocalProxyAuth.answers("basic", "127.0.0.1", proxyRequest = false))
        assertFalse(LocalProxyAuth.answers(null, null, proxyRequest = false))
    }

    @Test
    fun speedTestListenerRequiresAuth() {
        val user = inbounds(SingBoxConfig.buildUrlTestJson(vless, Settings(), socksPort = 31_337))
            .single()
            .singleUser()

        assertEquals(LocalProxyAuth.USER, user.getValue("username").jsonPrimitive.content)
        assertEquals(LocalProxyAuth.password, user.getValue("password").jsonPrimitive.content)
    }

    @Test
    fun rootProbeListenerRequiresAuth() {
        val json = SingBoxConfig.buildJson(
            listOf(Profile(name = "VLESS", outbound = vless)),
            Settings(rootRedirect = true),
            rootPorts = SingBoxConfig.RootPorts(tcp = 40_001, dns = 40_002, probe = 40_003, ipv6 = false),
        )

        val probe = inbounds(json).single { it.tag() == SingBoxConfig.TAG_ROOT_PROBE }

        assertEquals(LocalProxyAuth.password, probe.singleUser().getValue("password").jsonPrimitive.content)
    }

    @Test
    fun localProxyUsesUserCredentials() {
        val json = SingBoxConfig.buildJson(
            listOf(Profile(name = "VLESS", outbound = vless)),
            Settings(
                serviceMode = SettingsDefaults.SERVICE_MODE_VPN_PROXY,
                proxyPort = 2_080,
                proxyAuth = true,
                proxyUser = "lean",
                proxyPassword = "shown-in-settings",
            ),
        )

        val user = inbounds(json).single { it.tag() == "proxy-in" }.singleUser()

        assertEquals("lean", user.getValue("username").jsonPrimitive.content)
        assertEquals("shown-in-settings", user.getValue("password").jsonPrimitive.content)
    }

    @Test
    fun authOffLeavesProxyOpen() {
        val json = SingBoxConfig.buildJson(
            listOf(Profile(name = "VLESS", outbound = vless)),
            Settings(serviceMode = SettingsDefaults.SERVICE_MODE_PROXY, proxyAuth = false),
        )

        val proxyIn = inbounds(json).single { it.tag() == "proxy-in" }

        assertFalse(proxyIn.containsKey("users"))
    }

    @Test
    fun coreDialsHelperWithCredentials() {
        val profile = Profile(name = "XHTTP", outbound = xhttp)
        val json = SingBoxConfig.buildJson(
            listOf(profile),
            Settings(),
            plugins = mapOf(profile.id to SingBoxConfig.PluginPorts(socksPort = 18_080, mappingPort = 18_081)),
        )

        val helper = outbounds(json).single { it.getValue("type").jsonPrimitive.content == "socks" }
        assertEquals(LocalProxyAuth.USER, helper.getValue("username").jsonPrimitive.content)
        assertEquals(LocalProxyAuth.password, helper.getValue("password").jsonPrimitive.content)

        val mapping = inbounds(json).single { it.tag() == "plugin-map-${profile.id}" }
        assertEquals(LocalProxyAuth.password, mapping.singleUser().getValue("password").jsonPrimitive.content)
    }

    @Test
    fun xrayGuardsSocksAndEgress() {
        val config = Json.parseToJsonElement(
            PluginConfig.forXray(xhttp, localPort = 20_001, mappedHost = PluginConfig.LOCALHOST, mappedPort = 30_001),
        ).jsonObject

        val settings = config.getValue("inbounds").jsonArray.single().jsonObject
            .getValue("settings").jsonObject
        assertEquals("password", settings.getValue("auth").jsonPrimitive.content)
        val account = settings.getValue("accounts").jsonArray.single().jsonObject
        assertEquals(LocalProxyAuth.USER, account.getValue("user").jsonPrimitive.content)
        assertEquals(LocalProxyAuth.password, account.getValue("pass").jsonPrimitive.content)

        val egress = config.getValue("outbounds").jsonArray.map { it.jsonObject }
            .single { it.getValue("protocol").jsonPrimitive.content == "socks" }
        val server = egress.getValue("settings").jsonObject.getValue("servers").jsonArray.single().jsonObject
        assertEquals(LocalProxyAuth.password, server.getValue("users").jsonArray.single().jsonObject.getValue("pass").jsonPrimitive.content)
    }

    @Test
    fun xrayProbeRequiresAuth() {
        val settings = Json.parseToJsonElement(PluginConfig.forXrayProbe(xhttp, localPort = 20_002))
            .jsonObject.getValue("inbounds").jsonArray.single().jsonObject
            .getValue("settings").jsonObject

        assertEquals("password", settings.getValue("auth").jsonPrimitive.content)
    }

    @Test
    fun mieruAndNaiveRequireAuth() {
        val mieru = Json.parseToJsonElement(
            PluginConfig.forMieru(
                Outbound.Mieru(server = "mieru.example.com", serverPort = 2_012, username = "u", password = "p"),
                localPort = 20_003,
                mappedHost = PluginConfig.LOCALHOST,
                mappedPort = 30_003,
            ),
        ).jsonObject
        val mieruAuth = mieru.getValue("socks5Authentication").jsonArray.single().jsonObject
        assertEquals(LocalProxyAuth.USER, mieruAuth.getValue("user").jsonPrimitive.content)
        assertEquals(LocalProxyAuth.password, mieruAuth.getValue("password").jsonPrimitive.content)

        val naive = Json.parseToJsonElement(
            PluginConfig.forNaive(
                Outbound.Naive(server = "naive.example.com", username = "u", password = "p"),
                localPort = 20_004,
                mappedHost = PluginConfig.LOCALHOST,
                mappedPort = 30_004,
            ),
        ).jsonObject
        assertEquals(
            "socks://${LocalProxyAuth.USER}:${LocalProxyAuth.password}@127.0.0.1:20004",
            naive.getValue("listen").jsonPrimitive.content,
        )
    }

    @Test
    fun registeredPortsAuthOnly() {
        val sessionPort = 39_101
        val userPort = 39_102
        val foreignPort = 39_103
        try {
            assertEquals(null, LocalProxyAuth.credentialsFor("SOCKS5", "127.0.0.1", foreignPort, proxyRequest = false))

            LocalProxyAuth.registerPort(sessionPort)
            val sessionAuth = LocalProxyAuth.credentialsFor("SOCKS5", "127.0.0.1", sessionPort, proxyRequest = false)
            assertEquals(LocalProxyAuth.USER, sessionAuth?.userName)
            assertEquals(LocalProxyAuth.password, sessionAuth?.password?.concatToString())

            LocalProxyAuth.registerPort(userPort, user = "custom", secret = "user-secret")
            val userAuth = LocalProxyAuth.credentialsFor("https", "127.0.0.1", userPort, proxyRequest = true)
            assertEquals("custom", userAuth?.userName)
            assertEquals("user-secret", userAuth?.password?.concatToString())

            assertEquals(null, LocalProxyAuth.credentialsFor("https", "example.com", userPort, proxyRequest = true))
            assertEquals(null, LocalProxyAuth.credentialsFor("basic", "127.0.0.1", userPort, proxyRequest = false))
        } finally {
            LocalProxyAuth.unregisterPort(sessionPort)
            LocalProxyAuth.unregisterPort(userPort)
        }
        assertEquals(null, LocalProxyAuth.credentialsFor("SOCKS5", "127.0.0.1", sessionPort, proxyRequest = false))
        assertEquals(null, LocalProxyAuth.credentialsFor("https", "127.0.0.1", userPort, proxyRequest = true))
    }
}
