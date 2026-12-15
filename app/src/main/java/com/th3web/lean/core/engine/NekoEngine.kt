package com.th3web.lean.core.engine

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import com.th3web.lean.core.connection.ConnectionCommand
import com.th3web.lean.core.connection.ConnectionRuntime
import com.th3web.lean.core.connection.ConnectionSession
import com.th3web.lean.core.connection.DesiredConnection
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.core.tun.TunRuntimePolicy

const val AMNEZIA_WG_UNSUPPORTED_MESSAGE =
    "AmneziaWG должен запускаться отдельным движком Amnezia Go"

internal fun statsTags(profiles: List<Profile>): String =
    if (profiles.size > 1) {
        (listOf("proxy") + profiles.map { "node-${it.id}" }).joinToString("\n")
    } else {
        "proxy"
    }

data class EngineConfig(
    val profileId: String,
    val profiles: List<Profile>,
    val json: String,
    val tunnelPolicy: TunRuntimePolicy? = null,
    val isAutoGroup: Boolean = false,
    val displayName: String = "",
)

interface NekoCore {
    fun newInstance(config: String): NekoBox
}

interface NekoBox {
    fun setAsMain()
    fun setV2rayStats(tags: String)
    fun start()
    fun close()
    fun queryStats(tag: String, direction: String): Long
    fun selectOutbound(tag: String): Boolean
    fun urlTest(url: String, timeoutMs: Int): Int = -1
    fun clearLogs() = Unit

    fun resetNetwork() = Unit

    fun sleep() = Unit

    fun wake() = Unit
}

interface NekoTunnelSession {
    fun begin(generation: Long, config: EngineConfig)
    fun close(generation: Long)
}

fun interface NekoSessionObserver {
    suspend fun close()
}

class NekoEngine(
    private val configProvider: suspend (String) -> EngineConfig,
    private val core: NekoCore,
    private val generationIsCurrent: (Long) -> Boolean,
    private val tunnel: NekoTunnelSession,
    private val profileProvider: suspend (String) -> List<Profile> = { configProvider(it).profiles },
    private val onStarted: (Long, NekoBox, EngineConfig) -> NekoSessionObserver? = { _, _, _ -> null },
    private val discardCoreCache: () -> Boolean = { false },
) : ConnectionRuntime {
    override suspend fun start(command: ConnectionCommand): ConnectionSession {
        val desired = command.desired as? DesiredConnection.Running
            ?: error("Cannot start a stopped connection")
        val profiles = profileProvider(desired.profileId)
        rejectAmnezia(profiles)
        ensureCurrent(command.generation)

        var cacheDiscarded = false
        var withoutRemoteRuleSets = false
        while (true) {
            try {
                return startOnce(command, desired, withoutRemoteRuleSets)
            } catch (error: Throwable) {
                when {
                    !cacheDiscarded && isCorruptCoreCache(error) && discardCoreCache() -> cacheDiscarded = true
                    !withoutRemoteRuleSets && isRuleSetFetchFailure(error) -> withoutRemoteRuleSets = true
                    else -> throw error
                }
                ensureCurrent(command.generation)
            }
        }
    }

    private suspend fun startOnce(
        command: ConnectionCommand,
        desired: DesiredConnection.Running,
        withoutRemoteRuleSets: Boolean = false,
    ): ConnectionSession {
        nativeSessionEpoch.incrementAndGet()
        var box: NekoBox? = null
        var observer: NekoSessionObserver? = null
        var tunnelStarted = false
        try {
            val config = configProvider(desired.profileId).let {
                if (withoutRemoteRuleSets) it.copy(json = stripRemoteRuleSets(it.json)) else it
            }
            rejectAmnezia(config.profiles)
            ensureCurrent(command.generation)
            tunnel.begin(command.generation, config)
            tunnelStarted = true
            ensureCurrent(command.generation)
            awaitNativeQuiet { generationIsCurrent(command.generation) }
            ensureCurrent(command.generation)
            box = core.newInstance(config.json)
            ensureCurrent(command.generation)
            box.setAsMain()
            ensureCurrent(command.generation)
            box.setV2rayStats(statsTags(config.profiles))
            ensureCurrent(command.generation)
            startBounded(box, command.generation)
            ensureCurrent(command.generation)
            observer = onStarted(command.generation, box, config)
            ensureCurrent(command.generation)
            return Session(desired.profileId, command.generation, box, observer, tunnel)
        } catch (error: Throwable) {
            runCatching { observer?.close() }
            val timeoutMs = if (generationIsCurrent(command.generation)) CLOSE_TIMEOUT_MS else CANCELLED_CLOSE_TIMEOUT_MS
            box?.let { closeBounded(it, timeoutMs) }
            if (tunnelStarted) runCatching { tunnel.close(command.generation) }
            throw error
        }
    }

    private suspend fun startBounded(box: NekoBox, generation: Long) {
        val done = launchNative("start") { box.start() }
        val deadline = System.nanoTime() + START_TIMEOUT_MS * 1_000_000L
        while (true) {
            val remainingMs = (deadline - System.nanoTime()) / 1_000_000L
            if (remainingMs <= 0L) {
                error(
                    "Ядро не запустилось за ${START_TIMEOUT_MS / 1000} с " +
                        "(проверьте доступность сервера и DNS)",
                )
            }
            val outcome = withTimeoutOrNull(minOf(START_POLL_MS, remainingMs)) { done.await() }
            if (outcome != null) {
                outcome.getOrThrow()
                return
            }
            ensureCurrent(generation)
        }
    }

    private fun ensureCurrent(generation: Long) {
        check(generationIsCurrent(generation)) { "Connection generation $generation is stale" }
    }

    private fun isCorruptCoreCache(error: Throwable): Boolean {
        val text = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return CORRUPT_CACHE_MARKERS.any { it in text }
    }

    private fun isRuleSetFetchFailure(error: Throwable): Boolean =
        generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .any { RULE_SET_INIT_MARKER in it }

    private fun rejectAmnezia(profiles: List<Profile>) {
        require(profiles.none { (it.outbound as? Outbound.WireGuard)?.awg != null }) {
            AMNEZIA_WG_UNSUPPORTED_MESSAGE
        }
    }

    private class Session(
        override val profileId: String,
        private val generation: Long,
        private val box: NekoBox,
        private val observer: NekoSessionObserver?,
        private val tunnel: NekoTunnelSession,
    ) : ConnectionSession {
        private val closed = AtomicBoolean()

        override suspend fun close() {
            if (!closed.compareAndSet(false, true)) return
            withTimeoutOrNull(OBSERVER_CLOSE_TIMEOUT_MS) { runCatching { observer?.close() } }
            try {
                closeBounded(box)
                releaseNativeMemory()
            } finally {
                tunnel.close(generation)
            }
        }
    }
}

private val CORRUPT_CACHE_MARKERS = listOf(
    "invalid page type",
    "misplaced bucket header",
    "invalid page id",
    "page ids overlap",
    "invalid meta page",
    "checksum error",
    "database not open",
    "invalid database",
)

private const val RULE_SET_INIT_MARKER = "initialize rule-set"

private val RULE_KEYS_WITHOUT_MATCH = setOf(
    "rule_set", "outbound", "action", "invert", "server",
    "rule_set_ip_cidr_match_source", "rule_set_ipcidr_match_source", "rule_set_ip_cidr_accept_empty",
)

internal fun stripRemoteRuleSets(json: String): String {
    val root = runCatching { Json.parseToJsonElement(json) as? JsonObject }.getOrNull() ?: return json
    val route = root["route"] as? JsonObject ?: return json
    val sets = route["rule_set"] as? JsonArray ?: return json
    fun tagOf(element: JsonElement) = ((element as? JsonObject)?.get("tag") as? JsonPrimitive)?.contentOrNull
    val removed = sets.filter { ((it as? JsonObject)?.get("type") as? JsonPrimitive)?.contentOrNull == "remote" }
        .mapNotNull(::tagOf)
        .toSet()
    if (removed.isEmpty()) return json

    fun prune(rules: JsonElement?): JsonArray? {
        val list = rules as? JsonArray ?: return null
        return JsonArray(list.mapNotNull { rule ->
            val obj = rule as? JsonObject ?: return@mapNotNull rule
            val refs = obj["rule_set"] as? JsonArray ?: return@mapNotNull rule
            val left = refs.filterNot { (it as? JsonPrimitive)?.contentOrNull in removed }
            when {
                left.size == refs.size -> rule
                left.isNotEmpty() -> JsonObject(obj + ("rule_set" to JsonArray(left)))
                obj.keys.any { it !in RULE_KEYS_WITHOUT_MATCH } -> JsonObject(obj - "rule_set")
                else -> null
            }
        })
    }

    val newRoute = route.toMutableMap()
    val keptSets = sets.filterNot { tagOf(it) in removed }
    if (keptSets.isEmpty()) newRoute.remove("rule_set") else newRoute["rule_set"] = JsonArray(keptSets)
    prune(route["rules"])?.let { newRoute["rules"] = it }
    val newRoot = root.toMutableMap()
    newRoot["route"] = JsonObject(newRoute)
    (root["dns"] as? JsonObject)?.let { dns ->
        prune(dns["rules"])?.let { newRoot["dns"] = JsonObject(dns + ("rules" to it)) }
    }
    return JsonObject(newRoot).toString()
}

private const val START_TIMEOUT_MS = 30_000L
private const val START_POLL_MS = 50L
private const val CLOSE_TIMEOUT_MS = 3_000L
private const val CANCELLED_CLOSE_TIMEOUT_MS = 1_000L
private const val OBSERVER_CLOSE_TIMEOUT_MS = 1_000L
private const val RELEASE_MEMORY_DELAY_MS = 1_500L

private val nativeSessionEpoch = AtomicLong(0L)

private suspend fun closeBounded(box: NekoBox, timeoutMs: Long = CLOSE_TIMEOUT_MS) {
    runCatching { awaitNative(timeoutMs, "close") { box.close() } }
}

private fun releaseNativeMemory() {
    val epoch = nativeSessionEpoch.get()
    Thread(
        {
            runCatching {
                Thread.sleep(RELEASE_MEMORY_DELAY_MS)
                if (nativeSessionEpoch.get() == epoch && nativeCallsInFlight.get() == 0) {
                    libcore.Libcore.forceGc()
                }
            }
        },
        "lean-core-gc",
    ).apply {
        isDaemon = true
        start()
    }
}

private fun <T> launchNative(
    name: String,
    block: () -> T,
): CompletableDeferred<Result<T>> {
    val done = CompletableDeferred<Result<T>>()
    nativeCallsInFlight.incrementAndGet()
    Thread(
        {
            try {
                done.complete(runCatching(block))
            } finally {
                nativeCallsInFlight.decrementAndGet()
            }
        },
        "lean-neko-$name",
    ).apply {
        isDaemon = true
        start()
    }
    return done
}

private suspend fun <T> awaitNative(
    timeoutMs: Long,
    name: String,
    block: () -> T,
): Result<T>? {
    val done = launchNative(name, block)
    return withTimeoutOrNull(timeoutMs) { done.await() }
}

private val nativeCallsInFlight = java.util.concurrent.atomic.AtomicInteger(0)

private suspend fun awaitNativeQuiet(stillCurrent: () -> Boolean) {
    withTimeoutOrNull(NATIVE_QUIET_TIMEOUT_MS) {
        while (nativeCallsInFlight.get() > 0 && stillCurrent()) delay(NATIVE_QUIET_POLL_MS)
    }
}

private const val NATIVE_QUIET_TIMEOUT_MS = 6_000L
private const val NATIVE_QUIET_POLL_MS = 20L
