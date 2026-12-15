package com.th3web.lean.core.plugin

import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import com.th3web.lean.core.LocalProxyAuth

internal class ProtectedSocks5Bridge(
    private val protectSocket: (Socket) -> Boolean,
    private val resolveHost: (String) -> InetAddress,
    private val user: String = LocalProxyAuth.USER,
    private val password: String = LocalProxyAuth.password,
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
) : Closeable {
    private val server = ServerSocket(0, BACKLOG, InetAddress.getByName(PluginConfig.LOCALHOST))
    private val closed = AtomicBoolean(false)
    private val activeSockets = CopyOnWriteArrayList<Socket>()

    val port: Int get() = server.localPort

    private val acceptThread = Thread(::acceptLoop, "lean-xray-probe-bridge").apply {
        isDaemon = true
        start()
    }

    private fun acceptLoop() {
        while (!closed.get()) {
            val client = try {
                server.accept()
            } catch (_: IOException) {
                break
            }
            activeSockets += client
            Thread({ handleClient(client) }, "lean-xray-probe-conn").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun handleClient(client: Socket) {
        var upstream: Socket? = null
        try {
            client.soTimeout = HANDSHAKE_TIMEOUT_MS
            val input = DataInputStream(client.getInputStream())
            val output = client.getOutputStream()
            if (!negotiateAuth(input, output)) return

            val version = input.readUnsignedByte()
            val command = input.readUnsignedByte()
            input.readUnsignedByte()
            val atyp = input.readUnsignedByte()
            if (version != SOCKS5 || command != CMD_CONNECT) {
                writeReply(output, REPLY_COMMAND_NOT_SUPPORTED)
                return
            }

            val targetHost = readAddress(input, atyp) ?: run {
                writeReply(output, REPLY_ADDR_NOT_SUPPORTED)
                return
            }
            val targetPort = input.readUnsignedShort()
            val address = try {
                resolveHost(targetHost)
            } catch (_: Throwable) {
                writeReply(output, REPLY_HOST_UNREACHABLE)
                return
            }

            val remote = Socket()
            upstream = remote
            activeSockets += remote
            remote.bind(InetSocketAddress(0))
            if (!protectSocket(remote)) {
                writeReply(output, REPLY_GENERAL_FAILURE)
                return
            }
            remote.connect(InetSocketAddress(address, targetPort), connectTimeoutMs)
            client.soTimeout = IDLE_TIMEOUT_MS
            remote.soTimeout = IDLE_TIMEOUT_MS
            writeReply(output, REPLY_SUCCESS)

            val reverse = Thread(
                { copyQuietly(remote.getInputStream(), output) { runCatching { client.shutdownOutput() } } },
                "lean-xray-probe-down",
            ).apply {
                isDaemon = true
                start()
            }
            copyQuietly(input, remote.getOutputStream()) { runCatching { remote.shutdownOutput() } }
            runCatching { reverse.join(JOIN_TIMEOUT_MS) }
        } catch (_: Throwable) {
        } finally {
            upstream?.let {
                activeSockets.remove(it)
                runCatching { it.close() }
            }
            activeSockets.remove(client)
            runCatching { client.close() }
        }
    }

    private fun negotiateAuth(input: DataInputStream, output: OutputStream): Boolean {
        val version = input.readUnsignedByte()
        if (version != SOCKS5) return false
        val count = input.readUnsignedByte()
        val methods = ByteArray(count)
        input.readFully(methods)
        val supportsPassword = methods.any { it.toInt() and 0xFF == AUTH_PASSWORD }
        if (!supportsPassword) {
            output.write(byteArrayOf(SOCKS5.toByte(), AUTH_NONE_ACCEPTABLE.toByte()))
            output.flush()
            return false
        }
        output.write(byteArrayOf(SOCKS5.toByte(), AUTH_PASSWORD.toByte()))
        output.flush()

        val authVersion = input.readUnsignedByte()
        val userLen = input.readUnsignedByte()
        val userBytes = ByteArray(userLen)
        input.readFully(userBytes)
        val passLen = input.readUnsignedByte()
        val passBytes = ByteArray(passLen)
        input.readFully(passBytes)

        val ok = authVersion == AUTH_SUBNEG_VERSION &&
            String(userBytes, Charsets.UTF_8) == user &&
            String(passBytes, Charsets.UTF_8) == password
        output.write(byteArrayOf(AUTH_SUBNEG_VERSION.toByte(), if (ok) 0x00 else 0x01))
        output.flush()
        return ok
    }

    private fun readAddress(input: DataInputStream, atyp: Int): String? = when (atyp) {
        ATYP_IPV4 -> {
            val raw = ByteArray(4)
            input.readFully(raw)
            InetAddress.getByAddress(raw).hostAddress
        }
        ATYP_DOMAIN -> {
            val len = input.readUnsignedByte()
            val raw = ByteArray(len)
            input.readFully(raw)
            String(raw, Charsets.UTF_8)
        }
        ATYP_IPV6 -> {
            val raw = ByteArray(16)
            input.readFully(raw)
            InetAddress.getByAddress(raw).hostAddress
        }
        else -> null
    }

    private fun writeReply(output: OutputStream, status: Int) {
        output.write(
            byteArrayOf(
                SOCKS5.toByte(),
                status.toByte(),
                0x00,
                ATYP_IPV4.toByte(),
                0x00, 0x00, 0x00, 0x00,
                0x00, 0x00,
            ),
        )
        output.flush()
    }

    private fun copyQuietly(input: InputStream, output: OutputStream, onDone: () -> Unit) {
        try {
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            while (!closed.get()) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                output.flush()
            }
        } catch (_: Throwable) {
        } finally {
            onDone()
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { server.close() }
        activeSockets.forEach { socket -> runCatching { socket.close() } }
        activeSockets.clear()
        runCatching { acceptThread.join(JOIN_TIMEOUT_MS) }
    }

    private companion object {
        const val SOCKS5 = 0x05
        const val AUTH_PASSWORD = 0x02
        const val AUTH_NONE_ACCEPTABLE = 0xFF
        const val AUTH_SUBNEG_VERSION = 0x01
        const val CMD_CONNECT = 0x01
        const val ATYP_IPV4 = 0x01
        const val ATYP_DOMAIN = 0x03
        const val ATYP_IPV6 = 0x04
        const val REPLY_SUCCESS = 0x00
        const val REPLY_GENERAL_FAILURE = 0x01
        const val REPLY_HOST_UNREACHABLE = 0x04
        const val REPLY_COMMAND_NOT_SUPPORTED = 0x07
        const val REPLY_ADDR_NOT_SUPPORTED = 0x08
        const val BACKLOG = 16
        const val HANDSHAKE_TIMEOUT_MS = 3_000
        const val CONNECT_TIMEOUT_MS = 5_000
        const val IDLE_TIMEOUT_MS = 15_000
        const val JOIN_TIMEOUT_MS = 300L
        const val COPY_BUFFER_BYTES = 16 * 1024
    }
}
