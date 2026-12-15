package com.th3web.lean.core

import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

object LocalProxyAuth {
    const val USER = "lean"
    const val LOOPBACK = "127.0.0.1"

    private const val ALPHABET = "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val LENGTH = 24

    val password: String = newPassword()

    private val portCredentials = ConcurrentHashMap<Int, Pair<String, String>>()

    fun newPassword(): String {
        val random = SecureRandom()
        return buildString(LENGTH) {
            repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
        }
    }

    fun install() {
        synchronized(this) {
            if (installed) return
            installed = true
        }
        runCatching { Authenticator.setDefault(SessionAuthenticator) }
    }

    fun registerPort(port: Int, user: String = USER, secret: String = password) {
        if (port > 0) portCredentials[port] = user to secret
    }

    fun unregisterPort(port: Int) {
        if (port > 0) portCredentials.remove(port)
    }

    fun proxy(port: Int): Proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(LOOPBACK, port))

    internal fun answers(protocol: String?, host: String?, proxyRequest: Boolean): Boolean =
        isLoopback(host) && (proxyRequest || protocol.equals("SOCKS5", ignoreCase = true))

    internal fun credentialsFor(
        protocol: String?,
        host: String?,
        port: Int,
        proxyRequest: Boolean,
    ): PasswordAuthentication? {
        if (!answers(protocol, host, proxyRequest)) return null
        val entry = portCredentials[port] ?: return null
        return PasswordAuthentication(entry.first, entry.second.toCharArray())
    }

    private fun isLoopback(host: String?): Boolean = when {
        host.isNullOrBlank() -> false
        host == "::1" || host == "localhost" -> true
        else -> host.startsWith("127.")
    }

    @Volatile
    private var installed = false

    private object SessionAuthenticator : Authenticator() {
        override fun getPasswordAuthentication(): PasswordAuthentication? =
            credentialsFor(
                requestingProtocol,
                requestingHost,
                requestingPort,
                requestorType == Authenticator.RequestorType.PROXY,
            )
    }
}
