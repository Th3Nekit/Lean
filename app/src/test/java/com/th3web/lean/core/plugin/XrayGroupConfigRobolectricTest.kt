package com.th3web.lean.core.plugin

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.parse.ShareLinks

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class XrayGroupConfigRobolectricTest {

    private fun node(host: String, path: String): Outbound.Vless =
        ShareLinks.parse(
            "vless://b831381d-6324-4d53-ad4f-8cda48b30811@$host:443" +
                "?security=tls&sni=$host&type=xhttp&mode=packet-up&path=$path&fp=chrome#$host",
        )!!.outbound as Outbound.Vless

    private val entries = listOf(
        PluginConfig.XrayEntry(node("a.example.com", "%2Fa"), localPort = 20001, mappedPort = 30001),
        PluginConfig.XrayEntry(node("b.example.com", "%2Fb"), localPort = 20002, mappedPort = 30002),
        PluginConfig.XrayEntry(node("c.example.com", "%2Fc"), localPort = 20003, mappedPort = 30003),
    )

    private val config = Json.parseToJsonElement(
        PluginConfig.forXrayGroup(entries, PluginConfig.LOCALHOST),
    ).jsonObject

    private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content

    @Test
    fun eachNodeGetsItsOwnSocksPort() {
        val inbounds = config.getValue("inbounds").jsonArray.map { it.jsonObject }
        assertEquals(listOf("in-0", "in-1", "in-2"), inbounds.map { it.str("tag") })
        assertEquals(listOf("20001", "20002", "20003"), inbounds.map { it.str("port") })
    }

    @Test
    fun trafficFromAPortLeavesThroughThatNodeAndItsOwnEgress() {
        val outbounds = config.getValue("outbounds").jsonArray.map { it.jsonObject }.associateBy { it.str("tag") }
        val rules = config.getValue("routing").jsonObject.getValue("rules").jsonArray.map { it.jsonObject }
        entries.forEachIndexed { index, entry ->
            val rule = rules[index]
            assertEquals("in-$index", rule.getValue("inboundTag").jsonArray.single().jsonPrimitive.content)
            val proxy = outbounds.getValue(rule.str("outboundTag"))
            val server = proxy.getValue("settings").jsonObject.getValue("vnext").jsonArray.single().jsonObject
            assertEquals(entry.outbound.server, server.str("address"))
            val stream = proxy.getValue("streamSettings").jsonObject
            assertEquals("xhttp", stream.str("network"))
            val egressTag = stream.getValue("sockopt").jsonObject.str("dialerProxy")
            val egress = outbounds.getValue(egressTag)
            val mapped = egress.getValue("settings").jsonObject.getValue("servers").jsonArray.single().jsonObject
            assertEquals(entry.mappedPort.toString(), mapped.str("port"))
            val xhttp = stream.getValue("xhttpSettings").jsonObject
            assertEquals(entry.outbound.transport?.path, xhttp.str("path"))
        }
        assertEquals(entries.size * 2, outbounds.size)
    }
}
