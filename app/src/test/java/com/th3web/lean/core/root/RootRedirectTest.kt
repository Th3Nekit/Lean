package com.th3web.lean.core.root

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RootRedirectTest {
    private val outDir = File("build/root-scripts").apply { mkdirs() }

    private fun plan(
        selection: RootRedirect.Selection = RootRedirect.Selection.All,
        ipv6: Boolean = true,
    ) = RootRedirect.Plan(
        ownUid = 10123,
        tcpPort = 41001,
        dnsPort = 41002,
        guardedPorts = listOf(41001, 41002, 41003),
        selection = selection,
        ipv6Loopback = ipv6,
    )

    private fun lines(script: String) = script.lines().map { it.trim() }

    @Test
    fun ownUidIsNeverRedirected() {
        val script = RootRedirect.applyScript(plan())
        File(outDir, "apply-all.sh").writeText(script)
        val l = lines(script)
        val own = l.indexOfFirst { it.startsWith("iptables -w -t nat -A LEAN_NAT -m owner --uid-owner 10123 -j RETURN") }
        val jump = l.indexOfFirst { it.startsWith("iptables -w -t nat -A LEAN_NAT -m owner --uid-owner 10000-99999 -j LEAN_NAT_GO") }
        assertTrue("own uid RETURN present", own >= 0)
        assertTrue("app range jump present", jump >= 0)
        assertTrue("own uid RETURN comes before the jump", own < jump)
        assertTrue("loopback is never redirected", l.any { it.startsWith("iptables -w -t nat -A LEAN_NAT -d 127.0.0.0/8 -j RETURN") })
    }

    @Test
    fun redirectsTcpAndDnsToTheCorePorts() {
        val l = lines(RootRedirect.applyScript(plan()))
        assertTrue(l.any { it.startsWith("iptables -w -t nat -A LEAN_NAT_GO -p udp --dport 53 -j REDIRECT --to-ports 41002") })
        assertTrue(l.any { it.startsWith("iptables -w -t nat -A LEAN_NAT_GO -p tcp --dport 53 -j REDIRECT --to-ports 41002") })
        assertTrue(l.any { it.startsWith("iptables -w -t nat -A LEAN_NAT_GO -p tcp -j REDIRECT --to-ports 41001") })
        assertTrue("hooked once into nat OUTPUT", l.any { it.startsWith("iptables -w -t nat -I OUTPUT 1 -j LEAN_NAT || fail hook") })
    }

    @Test
    fun includeModeJumpsOnlyForListedApps() {
        val script = RootRedirect.applyScript(plan(RootRedirect.Selection.Only(setOf(10200, 10201))))
        File(outDir, "apply-only.sh").writeText(script)
        val l = lines(script)
        assertTrue(l.any { it.startsWith("iptables -w -t nat -A LEAN_NAT -m owner --uid-owner 10200 -j LEAN_NAT_GO") })
        assertTrue(l.any { it.startsWith("iptables -w -t nat -A LEAN_NAT -m owner --uid-owner 10201 -j LEAN_NAT_GO") })
        assertFalse("no app-range jump in include mode", l.any { it.contains("10000-99999 -j LEAN_NAT_GO") })
    }

    @Test
    fun excludeModeReturnsListedAppsBeforeTheRange() {
        val l = lines(RootRedirect.applyScript(plan(RootRedirect.Selection.AllExcept(setOf(10300)))))
        val out = l.indexOfFirst { it.startsWith("iptables -w -t nat -A LEAN_NAT -m owner --uid-owner 10300 -j RETURN") }
        val jump = l.indexOfFirst { it.startsWith("iptables -w -t nat -A LEAN_NAT -m owner --uid-owner 10000-99999 -j LEAN_NAT_GO") }
        assertTrue(out in 0 until jump)
    }

    @Test
    fun corePortsAreClosedToOtherApps() {
        val l = lines(RootRedirect.applyScript(plan()))
        listOf(41001, 41002, 41003).forEach { port ->
            assertTrue(
                "guard for $port",
                l.any {
                    it.startsWith("iptables -w -t filter -A LEAN_FLT -o lo -p tcp --dport $port") &&
                        it.contains("! --uid-owner 10123") && it.contains("! --ctstate DNAT")
                },
            )
        }
        assertTrue("QUIC refused for redirected apps", l.any { it.startsWith("iptables -w -t filter -A LEAN_FLT_GO -p udp --dport 443 -j REJECT") })
    }

    @Test
    fun staleDirectTcpOfSelectedAppsIsReset() {
        val l = lines(RootRedirect.applyScript(plan(RootRedirect.Selection.AllExcept(setOf(10300)))))
        val reset = "-t filter -A LEAN_FLT_GO -p tcp -m conntrack ! --ctstate DNAT -j REJECT --reject-with tcp-reset"
        assertTrue("v4 stale reset", l.any { it.startsWith("iptables -w $reset") })
        assertTrue("v6 stale reset when v6 is redirected", l.any { it.startsWith("ip6tables -w $reset") })
        val ownReturn = l.indexOfFirst { it.startsWith("iptables -w -t filter -A LEAN_FLT -m owner --uid-owner 10123 -j RETURN") }
        val excluded = l.indexOfFirst { it.startsWith("iptables -w -t filter -A LEAN_FLT -m owner --uid-owner 10300 -j RETURN") }
        val jump = l.indexOfFirst { it.startsWith("iptables -w -t filter -A LEAN_FLT -m owner --uid-owner 10000-99999 -j LEAN_FLT_GO") }
        assertTrue("own uid and excluded apps leave before the reset chain", ownReturn in 0 until jump && excluded in 0 until jump)
        val lan = l.indexOfFirst { it.startsWith("iptables -w -t filter -A LEAN_FLT -d 192.168.0.0/16 -j RETURN") }
        assertTrue("LAN connections are never reset", lan in 0 until jump)

        val off = RootRedirect.applyScript(plan().copy(resetStale = false, blockQuic = false))
        assertFalse("switch off means no reset rule", off.contains("LEAN_FLT_GO -p tcp -m conntrack"))
    }

    @Test
    fun withoutV6LoopbackIpv6IsRefusedInsteadOfRedirected() {
        val script = RootRedirect.applyScript(plan(ipv6 = false))
        File(outDir, "apply-nov6.sh").writeText(script)
        assertFalse("no v6 nat chain without ::1", script.contains("ip6tables -w -t nat -N"))
        assertTrue(script.contains("ip6tables -w -t filter -A LEAN_FLT_GO -p tcp -j REJECT --reject-with tcp-reset"))
    }

    @Test
    fun clearRemovesEverythingFromBothFamilies() {
        val script = RootRedirect.clearScript()
        File(outDir, "clear.sh").writeText(script)
        for (bin in listOf("iptables -w", "ip6tables -w")) {
            assertTrue(script.contains("while $bin -t nat -D OUTPUT -j LEAN_NAT"))
            assertTrue(script.contains("while $bin -t filter -D OUTPUT -j LEAN_FLT"))
            listOf("LEAN_NAT", "LEAN_NAT_GO").forEach { assertTrue(script.contains("$bin -t nat -X $it")) }
            listOf("LEAN_FLT", "LEAN_FLT_GO").forEach { assertTrue(script.contains("$bin -t filter -X $it")) }
        }
        assertTrue(script.indexOf("-t nat -F LEAN_NAT_GO") < script.indexOf("-t nat -X LEAN_NAT"))
    }

    @Test
    fun watchdogBodySurvivesSingleQuoting() {
        assertFalse("a single quote would end the sh -c argument", RootRedirect.watchdogBody().contains('\''))
        val script = RootRedirect.watchdogScript(4242, "abc123", "/data/user/0/com.th3web.lean/files/root-capture.token")
        File(outDir, "watchdog.sh").writeText(script)
        assertTrue(script.contains("lean-watchdog 4242 abc123 \"/data/user/0/com.th3web.lean/files/root-capture.token\""))
        assertTrue("detached from su's stdio", script.contains("</dev/null >/dev/null 2>&1 &"))
        assertEquals(2, Regex("sh -c '").findAll(script).count())
    }
}
