package com.th3web.lean.core.plugin

import java.io.DataInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedSocks5BridgeTest {
    @Test
    fun relaysThroughProtectedSocketAndDns() {
        val echoServer = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val echoThread = Thread {
            runCatching {
                echoServer.accept().use { client ->
                    val buf = ByteArray(16)
                    val n = client.getInputStream().read(buf)
                    if (n > 0) client.getOutputStream().write(buf, 0, n)
                }
            }
        }.apply { isDaemon = true; start() }

        val protectedBeforeConnect = AtomicBoolean(false)
        val resolvedHost = AtomicReference<String?>(null)
        val bridge = ProtectedSocks5Bridge(
            protectSocket = { sock ->
                protectedBeforeConnect.set(!sock.isConnected)
                true
            },
            resolveHost = { host ->
                resolvedHost.set(host)
                InetAddress.getByName("127.0.0.1")
            },
            user = "lean",
            password = "test-password",
        )

        try {
            Socket().use { client ->
                client.soTimeout = 3_000
                client.connect(InetSocketAddress("127.0.0.1", bridge.port), 3_000)
                val out = client.getOutputStream()
                val inp = DataInputStream(client.getInputStream())

                out.write(byteArrayOf(0x05, 0x01, 0x02))
                out.flush()
                assertEquals(0x05, inp.readUnsignedByte())
                assertEquals(0x02, inp.readUnsignedByte())

                val u = "lean".toByteArray()
                val p = "test-password".toByteArray()
                out.write(byteArrayOf(0x01, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p)
                out.flush()
                assertEquals(0x01, inp.readUnsignedByte())
                assertEquals(0x00, inp.readUnsignedByte())

                val domain = "probe.example.test".toByteArray()
                val port = echoServer.localPort
                out.write(
                    byteArrayOf(0x05, 0x01, 0x00, 0x03, domain.size.toByte()) +
                        domain +
                        byteArrayOf(((port ushr 8) and 0xFF).toByte(), (port and 0xFF).toByte()),
                )
                out.flush()

                assertEquals(0x05, inp.readUnsignedByte())
                assertEquals(0x00, inp.readUnsignedByte())
                inp.readUnsignedByte()
                val atyp = inp.readUnsignedByte()
                assertEquals(0x01, atyp)
                val skip = ByteArray(6)
                inp.readFully(skip)

                out.write("ping".toByteArray())
                out.flush()
                val echoed = ByteArray(4)
                inp.readFully(echoed)
                assertEquals("ping", String(echoed))
            }
            assertTrue(protectedBeforeConnect.get())
            assertEquals("probe.example.test", resolvedHost.get())
        } finally {
            bridge.close()
            runCatching { echoServer.close() }
            runCatching { echoThread.join(1_000) }
        }
    }

    @Test
    fun rejectsWrongSocks5Credentials() {
        val bridge = ProtectedSocks5Bridge(
            protectSocket = { true },
            resolveHost = { InetAddress.getByName("127.0.0.1") },
            user = "lean",
            password = "expected",
        )
        try {
            Socket().use { client ->
                client.soTimeout = 3_000
                client.connect(InetSocketAddress("127.0.0.1", bridge.port), 3_000)
                val out = client.getOutputStream()
                val inp = DataInputStream(client.getInputStream())

                out.write(byteArrayOf(0x05, 0x01, 0x02))
                out.flush()
                assertEquals(0x05, inp.readUnsignedByte())
                assertEquals(0x02, inp.readUnsignedByte())

                val u = "lean".toByteArray()
                val p = "wrong".toByteArray()
                out.write(byteArrayOf(0x01, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p)
                out.flush()
                assertEquals(0x01, inp.readUnsignedByte())
                assertEquals(0x01, inp.readUnsignedByte())
            }
        } finally {
            bridge.close()
        }
    }
}
