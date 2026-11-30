package com.th3web.lean.core.root

object RootRedirect {
    sealed interface Selection {
        data object All : Selection

        data class Only(val uids: Set<Int>) : Selection

        data class AllExcept(val uids: Set<Int>) : Selection
    }

    data class Plan(
        val ownUid: Int,
        val tcpPort: Int,
        val dnsPort: Int,
        val guardedPorts: List<Int>,
        val selection: Selection,
        val ipv6Loopback: Boolean,
        val blockQuic: Boolean = true,
        val resetStale: Boolean = true,
    )

    const val CHAIN_NAT = "LEAN_NAT"
    const val CHAIN_NAT_GO = "LEAN_NAT_GO"
    const val CHAIN_FILTER = "LEAN_FLT"
    const val CHAIN_FILTER_GO = "LEAN_FLT_GO"

    const val APP_UID_RANGE = "10000-99999"

    private val LOCAL_V4 = listOf(
        "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8", "169.254.0.0/16",
        "172.16.0.0/12", "192.168.0.0/16", "224.0.0.0/4", "240.0.0.0/4",
    )
    private val LOCAL_V6 = listOf("::1/128", "fe80::/10", "fc00::/7", "ff00::/8")

    private const val V4 = "iptables -w"
    private const val V6 = "ip6tables -w"

    fun clearScript(): String = buildString {
        for (bin in listOf(V4, V6)) {
            appendLine("while $bin -t nat -D OUTPUT -j $CHAIN_NAT 2>/dev/null; do :; done")
            appendLine("while $bin -t filter -D OUTPUT -j $CHAIN_FILTER 2>/dev/null; do :; done")
            for (chain in listOf(CHAIN_NAT, CHAIN_NAT_GO)) appendLine("$bin -t nat -F $chain 2>/dev/null")
            for (chain in listOf(CHAIN_NAT, CHAIN_NAT_GO)) appendLine("$bin -t nat -X $chain 2>/dev/null")
            for (chain in listOf(CHAIN_FILTER, CHAIN_FILTER_GO)) appendLine("$bin -t filter -F $chain 2>/dev/null")
            for (chain in listOf(CHAIN_FILTER, CHAIN_FILTER_GO)) appendLine("$bin -t filter -X $chain 2>/dev/null")
        }
        append("true")
    }

    fun applyScript(plan: Plan): String = buildString {
        appendLine(clearScript())
        appendLine("fail() { echo \"fail: \$1\"; ${clearScript().lines().joinToString("; ")}; exit 1; }")
        appendLine("warn() { echo \"warn: \$1\"; }")

        appendLine("$V4 -t nat -N $CHAIN_NAT || fail nat")
        appendLine("$V4 -t nat -N $CHAIN_NAT_GO || fail nat")
        natRules(V4, plan, LOCAL_V4).forEach { appendLine("$it || fail nat") }
        appendLine("$V4 -t nat -I OUTPUT 1 -j $CHAIN_NAT || fail hook")

        appendLine("$V4 -t filter -N $CHAIN_FILTER 2>/dev/null || warn filter")
        appendLine("$V4 -t filter -N $CHAIN_FILTER_GO 2>/dev/null || warn filter")
        filterRules(V4, plan, LOCAL_V4, refuseTcp = false).forEach { appendLine("$it || warn filter") }
        appendLine("$V4 -t filter -I OUTPUT 1 -j $CHAIN_FILTER || warn filter")

        appendLine("V6NAT=0")
        if (plan.ipv6Loopback) {
            appendLine("if $V6 -t nat -N $CHAIN_NAT 2>/dev/null && $V6 -t nat -N $CHAIN_NAT_GO 2>/dev/null; then")
            appendLine("  V6NAT=1")
            natRules(V6, plan, LOCAL_V6).forEach { appendLine("  $it || V6NAT=0") }
            appendLine("  $V6 -t nat -I OUTPUT 1 -j $CHAIN_NAT || V6NAT=0")
            appendLine("fi")
            appendLine("if [ \$V6NAT = 0 ]; then")
            appendLine("  while $V6 -t nat -D OUTPUT -j $CHAIN_NAT 2>/dev/null; do :; done")
            appendLine("  $V6 -t nat -F $CHAIN_NAT 2>/dev/null; $V6 -t nat -F $CHAIN_NAT_GO 2>/dev/null")
            appendLine("  $V6 -t nat -X $CHAIN_NAT 2>/dev/null; $V6 -t nat -X $CHAIN_NAT_GO 2>/dev/null")
            appendLine("fi")
        }
        appendLine("$V6 -t filter -N $CHAIN_FILTER 2>/dev/null || warn filter6")
        appendLine("$V6 -t filter -N $CHAIN_FILTER_GO 2>/dev/null || warn filter6")
        appendLine("if [ \$V6NAT = 1 ]; then")
        filterRules(V6, plan, LOCAL_V6, refuseTcp = false).forEach { appendLine("  $it || warn filter6") }
        appendLine("else")
        appendLine("  warn ipv6-refused")
        filterRules(V6, plan, LOCAL_V6, refuseTcp = true).forEach { appendLine("  $it || warn filter6") }
        appendLine("fi")
        appendLine("$V6 -t filter -I OUTPUT 1 -j $CHAIN_FILTER || warn filter6")
        appendLine("echo \"ok: v6nat=\$V6NAT\"")
    }

    private fun natRules(bin: String, plan: Plan, local: List<String>): List<String> = buildList {
        add("$bin -t nat -A $CHAIN_NAT -m owner --uid-owner ${plan.ownUid} -j RETURN")
        local.forEach { add("$bin -t nat -A $CHAIN_NAT -d $it -j RETURN") }
        addAll(selectionRules(bin, "nat", CHAIN_NAT, CHAIN_NAT_GO, plan.selection))
        add("$bin -t nat -A $CHAIN_NAT_GO -p udp --dport 53 -j REDIRECT --to-ports ${plan.dnsPort}")
        add("$bin -t nat -A $CHAIN_NAT_GO -p tcp --dport 53 -j REDIRECT --to-ports ${plan.dnsPort}")
        add("$bin -t nat -A $CHAIN_NAT_GO -p tcp -j REDIRECT --to-ports ${plan.tcpPort}")
    }

    private fun filterRules(bin: String, plan: Plan, local: List<String>, refuseTcp: Boolean): List<String> = buildList {
        plan.guardedPorts.distinct().forEach { port ->
            add(
                "$bin -t filter -A $CHAIN_FILTER -o lo -p tcp --dport $port " +
                    "-m owner ! --uid-owner ${plan.ownUid} -m conntrack ! --ctstate DNAT " +
                    "-j REJECT --reject-with tcp-reset",
            )
        }
        add(
            "$bin -t filter -A $CHAIN_FILTER -o lo -p udp --dport ${plan.dnsPort} " +
                "-m owner ! --uid-owner ${plan.ownUid} -m conntrack ! --ctstate DNAT -j REJECT",
        )
        if (!plan.blockQuic && !plan.resetStale && !refuseTcp) return@buildList
        add("$bin -t filter -A $CHAIN_FILTER -m owner --uid-owner ${plan.ownUid} -j RETURN")
        local.forEach { add("$bin -t filter -A $CHAIN_FILTER -d $it -j RETURN") }
        addAll(selectionRules(bin, "filter", CHAIN_FILTER, CHAIN_FILTER_GO, plan.selection))
        if (plan.blockQuic) add("$bin -t filter -A $CHAIN_FILTER_GO -p udp --dport 443 -j REJECT")
        if (refuseTcp) {
            add("$bin -t filter -A $CHAIN_FILTER_GO -p tcp --dport 53 -j RETURN")
            add("$bin -t filter -A $CHAIN_FILTER_GO -p tcp -j REJECT --reject-with tcp-reset")
        } else if (plan.resetStale) {
            add(
                "$bin -t filter -A $CHAIN_FILTER_GO -p tcp -m conntrack ! --ctstate DNAT " +
                    "-j REJECT --reject-with tcp-reset",
            )
        }
    }

    private fun selectionRules(
        bin: String,
        table: String,
        chain: String,
        go: String,
        selection: Selection,
    ): List<String> = when (selection) {
        Selection.All -> listOf("$bin -t $table -A $chain -m owner --uid-owner $APP_UID_RANGE -j $go")
        is Selection.AllExcept -> selection.uids.sorted().map {
            "$bin -t $table -A $chain -m owner --uid-owner $it -j RETURN"
        } + "$bin -t $table -A $chain -m owner --uid-owner $APP_UID_RANGE -j $go"
        is Selection.Only -> selection.uids.sorted().map {
            "$bin -t $table -A $chain -m owner --uid-owner $it -j $go"
        }
    }

    fun watchdogScript(pid: Int, token: String, tokenFile: String): String {
        val body = watchdogBody()
        val args = "lean-watchdog $pid $token \"$tokenFile\" </dev/null >/dev/null 2>&1 &"
        return buildString {
            appendLine("if command -v setsid >/dev/null 2>&1; then")
            appendLine("  setsid sh -c '$body' $args")
            appendLine("else")
            appendLine("  nohup sh -c '$body' $args")
            appendLine("fi")
            append("true")
        }
    }

    internal fun watchdogBody(): String = buildString {
        append("for f in /sys/fs/cgroup/cgroup.procs /acct/cgroup.procs; do ")
        append("[ -w \"\$f\" ] && echo \$\$ > \"\$f\" 2>/dev/null; done; ")
        append("while [ -d /proc/\$1 ]; do ")
        append("[ \"\$(cat \"\$3\" 2>/dev/null)\" = \"\$2\" ] || exit 0; sleep 2; done; ")
        append("[ \"\$(cat \"\$3\" 2>/dev/null)\" = \"\$2\" ] || exit 0; ")
        append(clearScript().lines().joinToString("; "))
        append("; rm -f \"\$3\"")
    }
}
