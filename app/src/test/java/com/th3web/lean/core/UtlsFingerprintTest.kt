package com.th3web.lean.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.th3web.lean.data.Settings
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.RealitySettings
import com.th3web.lean.data.model.TlsSettings

class UtlsFingerprintTest {
    private fun json(o: Outbound, s: Settings) =
        SingBoxConfig.buildJson(Profile(name = "n", outbound = o), s)

    private fun vless(tls: TlsSettings) =
        Outbound.Vless(server = "v.example.com", serverPort = 443, uuid = "u", tls = tls)

    private val plainTls = TlsSettings(enabled = true)
    private val realityTls = TlsSettings(
        enabled = true,
        reality = RealitySettings(publicKey = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8", shortId = "0123abcd"),
    )

    @Test
    fun plainTLSGetsAMimickedHelloByDefault() {
        assertTrue(json(vless(plainTls), Settings()).contains("\"utls\""))
    }

    @Test
    fun offSendsTheCoresOwnHelloOnPlainTLS() {
        val out = json(vless(plainTls), Settings(utlsFingerprint = SingBoxConfig.UTLS_OFF))
        assertFalse(
            "«Выключено» must actually drop the uTLS block — it is the only lever a user " +
                "has when a server rejects the mimicked ClientHello:\n$out",
            out.contains("\"utls\""),
        )
    }

    @Test
    fun realityKeepsAFingerprintEvenWhenTheSettingSaysOff() {
        val out = json(vless(realityTls), Settings(utlsFingerprint = SingBoxConfig.UTLS_OFF))
        assertTrue("Reality must still carry a fingerprint:\n$out", out.contains("\"utls\""))
        assertTrue(out.contains("chrome"))
    }

    @Test
    fun aFingerprintNamedByTheLinkWinsOverTheSetting() {
        val out = json(
            vless(plainTls.copy(utlsFingerprint = "firefox")),
            Settings(utlsFingerprint = SingBoxConfig.UTLS_OFF),
        )
        assertTrue("the link's own choice is explicit intent:\n$out", out.contains("firefox"))
    }

    @Test
    fun quicNeverCarriesUtlsRegardlessOfTheSetting() {
        val hy2 = Outbound.Hysteria2(
            server = "h.example.com", serverPort = 443, password = "p",
            tls = TlsSettings(enabled = true),
        )
        assertFalse(json(hy2, Settings(utlsFingerprint = "chrome")).contains("\"utls\""))
    }
}
