package com.th3web.lean.data

import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.RealitySettings
import com.th3web.lean.data.model.TlsSettings
import com.th3web.lean.data.model.TransportSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionDiffTest {
    private fun vless(
        id: String,
        name: String,
        host: String = "1.2.3.4",
        port: Int = 443,
        uuid: String = "secret-uuid-value",
        sni: String = "www.oracle.com",
        transport: TransportSettings? = null,
    ) = Profile(
        id = id,
        name = name,
        outbound = Outbound.Vless(
            server = host,
            serverPort = port,
            uuid = uuid,
            tls = TlsSettings(
                enabled = true,
                serverName = sni,
                reality = RealitySettings(publicKey = "pub-key-123"),
            ),
            transport = transport,
        ),
        subscriptionId = "sub-1",
    )

    @Test
    fun detectsChangesWithoutLeakingSecrets() {
        val old = listOf(
            vless(id = "keep", name = "DE-1", host = "10.0.0.1"),
            vless(id = "move", name = "NL-1", host = "10.0.0.2", port = 443, sni = "www.apple.com"),
            vless(id = "rename", name = "JP-Old", host = "10.0.0.3"),
            vless(id = "cred", name = "FI-1", host = "10.0.0.4", uuid = "old-secret-uuid"),
            vless(id = "gone", name = "PL-Gone", host = "10.0.0.5"),
        )
        val reconciled = listOf(
            vless(id = "keep", name = "DE-1", host = "10.0.0.1"),
            vless(
                id = "move",
                name = "NL-1",
                host = "10.0.0.99",
                port = 8443,
                sni = "www.cisco.com",
                transport = TransportSettings(type = "xhttp", path = "/x"),
            ),
            vless(id = "rename", name = "JP-New", host = "10.0.0.3"),
            vless(id = "cred", name = "FI-1", host = "10.0.0.4", uuid = "new-secret-uuid"),
            vless(id = "fresh", name = "US-New", host = "10.0.0.6"),
        )

        val diff = SubscriptionDiffEngine.compute("sub-1", "Lean Sub", old, reconciled)

        assertTrue(diff.hasChanges)
        assertEquals(5, diff.previousCount)
        assertEquals(5, diff.currentCount)
        assertEquals(listOf("US-New"), diff.added.map { it.name })
        assertEquals(setOf("fresh"), diff.addedIds)
        assertEquals(listOf("PL-Gone"), diff.removed.map { it.name })

        val byId = diff.updated.associateBy { it.id }
        assertEquals(setOf("move", "rename", "cred"), byId.keys)
        assertEquals(listOf("адрес", "порт", "транспорт", "TLS / SNI"), byId.getValue("move").changes)
        assertEquals("JP-Old", byId.getValue("rename").previousName)
        assertEquals(listOf("имя"), byId.getValue("rename").changes)
        assertEquals(listOf("параметры"), byId.getValue("cred").changes)
        assertFalse(byId.getValue("cred").changes.joinToString().contains("secret"))
    }

    @Test
    fun emptyDiffWhenListsMatch() {
        val list = listOf(vless(id = "a", name = "DE-1"), vless(id = "b", name = "NL-1"))
        val diff = SubscriptionDiffEngine.compute("sub-1", "Lean Sub", list, list)

        assertFalse(diff.hasChanges)
        assertTrue(diff.added.isEmpty())
        assertTrue(diff.removed.isEmpty())
        assertTrue(diff.updated.isEmpty())
    }
}
