package com.th3web.lean.core.awg

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import com.th3web.lean.awg.AmneziaWgNative
import com.th3web.lean.core.connection.ConnectionCommand
import com.th3web.lean.core.connection.ConnectionRuntime
import com.th3web.lean.core.connection.ConnectionSession
import com.th3web.lean.core.connection.DesiredConnection
import com.th3web.lean.core.tun.AwgTunSpec
import com.th3web.lean.core.tun.TunRuntimePolicy
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile

interface AwgTunnelSession {
    fun prepareNetwork(generation: Long, policy: TunRuntimePolicy, networkToken: Any): Boolean
    fun establishAndDetach(generation: Long, spec: AwgTunSpec): Int
    fun closeDetachedFd(generation: Long, fd: Int)
    fun close(generation: Long)
}

fun interface AwgSessionObserver {
    suspend fun close()
}

fun interface AwgRuntime {
    suspend fun start(command: ConnectionCommand, profile: Profile): ConnectionSession
}

class AwgEngine(
    private val policyProvider: suspend () -> TunRuntimePolicy,
    private val adapter: AwgProfileAdapter,
    private val endpointResolver: AwgEndpointResolver,
    private val native: AmneziaWgNative,
    private val generationIsCurrent: (Long) -> Boolean,
    private val tunnel: AwgTunnelSession,
    private val protectSocket: (Int) -> Boolean,
    private val onStarted: suspend (Long, Profile, Int) -> AwgSessionObserver,
    private val handshakeTimeoutMs: Long = HANDSHAKE_TIMEOUT_MS,
    private val onProgress: (String) -> Unit = {},
    private val nativeLog: () -> List<String> = { emptyList() },
) : AwgRuntime {
    override suspend fun start(command: ConnectionCommand, profile: Profile): ConnectionSession {
        val desired = command.desired as? DesiredConnection.Running
            ?: throw IllegalArgumentException("AmneziaWG нельзя запустить для команды остановки")
        require(profile.id == desired.profileId) { "Выбран устаревший профиль AmneziaWG" }

        var networkPrepared = false
        var rawFd = -1
        var rawOwned = false
        var handle = -1
        var observer: AwgSessionObserver? = null
        try {
            val policy = policyProvider()
            val prepared = adapter.prepare(profile, policy)
            var settings: String? = null
            var attempt = 0
            while (settings == null) {
                val endpoint = endpointResolver.resolve(prepared.server, prepared.serverPort)
                ensureCurrent(command.generation)
                if (tunnel.prepareNetwork(command.generation, policy, endpoint.networkToken)) {
                    networkPrepared = true
                    settings = adapter.userspaceConfig(prepared, endpoint.endpoint)
                    break
                }
                ensureCurrent(command.generation)
                attempt++
                if (attempt == MAX_NETWORK_ACQUIRE_ATTEMPTS) {
                    throw AwgEndpointException(
                        "Физическая сеть менялась во время запуска AmneziaWG",
                    )
                }
            }
            val nativeSettings = checkNotNull(settings)
            onProgress(
                "AmneziaWG: MTU %d%s, обфускация %s".format(
                    prepared.tunSpec.mtu,
                    if (prepared.tunSpec.mtu < policy.wgMtu) {
                        " (снижен с %d: обфускация добавляет байты в каждый пакет)"
                            .format(policy.wgMtu)
                    } else {
                        ""
                    },
                    describeObfuscation(prepared),
                ),
            )
            ensureCurrent(command.generation)
            rawFd = tunnel.establishAndDetach(command.generation, prepared.tunSpec)
            rawOwned = true
            ensureCurrent(command.generation)
            handle = native.turnOn("lean-awg-${command.generation}", rawFd, nativeSettings)
            if (handle < 0) {
                reportNativeLog()
                throw AwgRuntimeException("Не удалось запустить AmneziaWG")
            }
            onProgress("AmneziaWG: устройство поднято")
            rawOwned = false
            ensureCurrent(command.generation)
            val socketV4 = native.getSocketV4(handle)
            ensureCurrent(command.generation)
            protect(socketV4)
            ensureCurrent(command.generation)
            val socketV6 = native.getSocketV6(handle)
            ensureCurrent(command.generation)
            protect(socketV6)
            ensureCurrent(command.generation)
            awaitHandshake(command.generation, handle)
            observer = onStarted(command.generation, profile, handle)
            ensureCurrent(command.generation)
            return Session(profile.id, command.generation, handle, observer)
        } catch (failure: Throwable) {
            runCatching { observer?.close() }
            if (handle >= 0) {
                runCatching { native.turnOff(handle) }
            } else if (rawOwned) {
                runCatching { tunnel.closeDetachedFd(command.generation, rawFd) }
            }
            if (networkPrepared) runCatching { tunnel.close(command.generation) }
            if (failure is CancellationException) throw failure
            if (failure is IllegalArgumentException || failure is AwgEndpointException ||
                failure is AwgRuntimeException
            ) {
                throw failure
            }
            throw AwgRuntimeException("Не удалось запустить AmneziaWG", failure)
        }
    }

    private suspend fun awaitHandshake(generation: Long, handle: Int) {
        val startedAt = System.nanoTime()
        val deadline = startedAt + handshakeTimeoutMs * 1_000_000L
        var nextNotice = startedAt + HANDSHAKE_NOTICE_MS * 1_000_000L
        while (true) {
            ensureCurrent(generation)
            if (hasHandshake(native.getConfig(handle))) {
                onProgress(
                    "AmneziaWG: рукопожатие за %d мс"
                        .format((System.nanoTime() - startedAt) / 1_000_000L),
                )
                return
            }
            if (System.nanoTime() >= nextNotice) {
                nextNotice += HANDSHAKE_NOTICE_MS * 1_000_000L
                onProgress(
                    "… рукопожатие AmneziaWG ещё идёт (%d с)"
                        .format((System.nanoTime() - startedAt) / 1_000_000_000L),
                )
            }
            if (System.nanoTime() >= deadline) {
                reportNativeLog()
                throw AwgRuntimeException(
                    "Сервер AmneziaWG не ответил на рукопожатие за " +
                        "${handshakeTimeoutMs / 1000} с. Проверьте ключи, Endpoint и " +
                        "параметры обфускации (Jc/Jmin/Jmax, S1-S4, H1-H4, I1-I5) — " +
                        "они должны в точности совпадать с серверными.",
                )
            }
            delay(HANDSHAKE_POLL_MS)
        }
    }

    private fun describeObfuscation(prepared: PreparedAwgProfile): String = prepared.awg.run {
        val parts = buildList {
            if (jc > 0) add("jc=$jc")
            if (s1 > 0) add("s1=$s1")
            if (s2 > 0) add("s2=$s2")
            if (s3 > 0) add("s3=$s3")
            if (s4 > 0) add("s4=$s4 (в каждом пакете)")
            listOf("h1" to h1, "h2" to h2, "h3" to h3, "h4" to h4).forEach { (name, value) ->
                if (value.isNotBlank()) add("$name=$value")
            }
            if (i1.isNotBlank()) add("i1…i5")
        }
        val listed = if (parts.isEmpty()) "нет" else parts.joinToString(" ")
        if (h4.isBlank() && s4 <= 0) {
            "$listed — транспорт БЕЗ маскировки (только рукопожатие)"
        } else {
            listed
        }
    }

    private fun hasHandshake(config: String?): Boolean =
        config?.lineSequence()?.any { line ->
            line.startsWith(HANDSHAKE_KEY) &&
                (line.substringAfter('=').trim().toLongOrNull() ?: 0L) > 0L
        } ?: false

    private fun reportNativeLog() {
        val lines = runCatching { nativeLog() }.getOrDefault(emptyList())
        if (lines.isEmpty()) {
            onProgress("AmneziaWG: лог ядра недоступен на этой прошивке")
            return
        }
        onProgress("— лог ядра AmneziaWG —")
        lines.forEach { onProgress(it) }
    }

    private fun protect(fd: Int) {
        if (fd >= 0 && !protectSocket(fd)) {
            throw AwgRuntimeException("Не удалось защитить сокет AmneziaWG")
        }
    }

    private fun ensureCurrent(generation: Long) {
        if (!generationIsCurrent(generation)) {
            throw AwgRuntimeException("Запуск AmneziaWG устарел")
        }
    }

    private inner class Session(
        override val profileId: String,
        private val generation: Long,
        private val handle: Int,
        private val observer: AwgSessionObserver,
    ) : ConnectionSession {
        private val closed = AtomicBoolean()

        override suspend fun close() {
            if (!closed.compareAndSet(false, true)) return
            try {
                observer.close()
            } finally {
                try {
                    native.turnOff(handle)
                } finally {
                    tunnel.close(generation)
                }
            }
        }
    }

    private companion object {
        const val MAX_NETWORK_ACQUIRE_ATTEMPTS = 3

        const val HANDSHAKE_TIMEOUT_MS = 95_000L
        const val HANDSHAKE_POLL_MS = 250L

        const val HANDSHAKE_NOTICE_MS = 15_000L
        const val HANDSHAKE_KEY = "last_handshake_time_sec="
    }
}

class EngineSelector(
    private val profileProvider: suspend (ConnectionCommand) -> List<Profile>,
    private val neko: ConnectionRuntime,
    private val awg: AwgRuntime,
) : ConnectionRuntime {
    override suspend fun start(command: ConnectionCommand): ConnectionSession {
        val profiles = profileProvider(command)
        val awgCount = profiles.count {
            (it.outbound as? Outbound.WireGuard)?.awg != null
        }
        return if (awgCount > 0) {
            require(profiles.size == 1 && awgCount == 1) {
                "Для AmneziaWG нужно выбрать ровно один профиль"
            }
            awg.start(command, profiles.single())
        } else {
            neko.start(command)
        }
    }
}

class AwgRuntimeException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)
