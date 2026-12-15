package com.th3web.lean.data.net

import android.os.Process
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.th3web.lean.core.plugin.PluginSession
import com.th3web.lean.data.model.Outbound
import java.io.FileDescriptor
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

private const val LINUX_SOCK_NONBLOCK = 0x800

object Pinger {
    const val URL_TEST_PROTOCOL = "URLTEST"

    const val LOAD_PROTOCOL = "LOAD"

    const val NOT_MEASURED = -2

    fun usesRawSocket(protocol: String): Boolean =
        protocol.uppercase() !in setOf("GET", "HEAD", URL_TEST_PROTOCOL, LOAD_PROTOCOL)

    private const val IPPROTO_ICMP = 1
    private const val IPPROTO_ICMPV6 = 58

    private const val ICMP_ECHO_REQUEST = 8
    private const val ICMP_ECHO_REPLY = 0
    private const val ICMPV6_ECHO_REQUEST = 128
    private const val ICMPV6_ECHO_REPLY = 129

    suspend fun measure(
        host: String,
        port: Int,
        protocol: String,
        timeoutMs: Int = 3000,
        protect: ((FileDescriptor) -> Unit)? = null,
        resolve: ((String) -> InetAddress)? = null,
    ): Int = measure(host, port, protocol, timeoutMs, pingUrl = null, protect = protect, resolve = resolve)

    suspend fun measure(
        host: String,
        port: Int,
        protocol: String,
        timeoutMs: Int = 3000,
        pingUrl: String?,
        udpService: Boolean = false,
        protect: ((FileDescriptor) -> Unit)? = null,
        outbound: Outbound? = null,
        urlTestProbe: (suspend (Outbound, String, Int) -> Int?)? = null,
        resolve: ((String) -> InetAddress)? = null,
        loadProbe: (suspend (Outbound) -> LoadReading?)? = null,
    ): Int = when (protocol.uppercase()) {
        "ICMP" -> icmpLatency(host, port, timeoutMs, protect, resolve)
        LOAD_PROTOCOL -> {
            val reading = if (outbound != null && loadProbe != null && supportsUrlTest(outbound)) {
                loadProbe(outbound)
            } else {
                null
            }
            reading?.loadedMs ?: NOT_MEASURED
        }
        "GET", "HEAD", "URLTEST" -> {
            if (outbound != null && !supportsUrlTest(outbound)) {
                if (udpService) {
                    udpLatency(host, port, timeoutMs, protect, resolve)
                        .takeIf { it >= 0 } ?: icmpLatency(host, port, timeoutMs, protect, resolve)
                } else {
                    tcpLatency(host, port, timeoutMs, protect, resolve)
                }
            } else {
                val viaCore = if (
                    outbound != null && supportsUrlTest(outbound) &&
                    urlTestProbe != null && !pingUrl.isNullOrBlank()
                ) {
                    urlTestProbe(outbound, pingUrl, timeoutMs)
                } else {
                    null
                }
                if (viaCore == null && outbound != null) {
                    PingState.countSubstitution()
                }
                viaCore ?: if (outbound == null && protocol.uppercase() != URL_TEST_PROTOCOL && !pingUrl.isNullOrBlank()) {
                    httpLatency(pingUrl, protocol.uppercase(), timeoutMs)
                } else {
                    -1
                }
            }
        }
        else ->
            if (udpService) {
                udpLatency(host, port, timeoutMs, protect, resolve)
                    .takeIf { it >= 0 } ?: icmpLatency(host, port, timeoutMs, protect, resolve)
            } else {
                tcpLatency(host, port, timeoutMs, protect, resolve)
            }
    }

    fun isUdpService(o: Outbound): Boolean = when (o) {
        is Outbound.Hysteria2, is Outbound.Hysteria, is Outbound.Tuic, is Outbound.WireGuard -> true
        is Outbound.Naive -> o.proto.equals("quic", ignoreCase = true)
        is Outbound.Mieru -> o.transport.equals("UDP", ignoreCase = true)
        else -> false
    }

    fun supportsUrlTest(o: Outbound): Boolean = when {
        o is Outbound.WireGuard || o is Outbound.Auto -> false
        o is Outbound.Vless -> true
        else -> !PluginSession.isPluginOutbound(o)
    }

    suspend fun httpLatency(url: String, method: String, timeoutMs: Int = 3000): Int =
        withContext(Dispatchers.IO) {
            val start = System.nanoTime()
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    requestMethod = method
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", Http.userAgent)
                    setRequestProperty("Accept", "*/*")
                }
                val code = conn.responseCode
                if (code == 204 || code == 200) {
                    ((System.nanoTime() - start) / 1_000_000).toInt().coerceAtLeast(1)
                } else {
                    -1
                }
            } catch (e: Exception) {
                -1
            } finally {
                conn?.disconnect()
            }
        }

    private val dnsWorkers = ThreadPoolExecutor(
        16, 16, 30L, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>(),
        { task -> Thread(task, "lean-ping-dns").apply { isDaemon = true } },
    ).apply { allowCoreThreadTimeOut(true) }

    private suspend fun resolveHostBounded(
        host: String,
        timeoutMs: Int,
        resolve: ((String) -> InetAddress)?,
    ): InetAddress? {
        if (timeoutMs <= 0) return null
        val result = CompletableDeferred<InetAddress?>()
        val future = try {
            dnsWorkers.submit {
                try {
                    result.complete(resolve?.invoke(host) ?: InetAddress.getByName(host))
                } catch (error: ProbeRouteLost) {
                    result.completeExceptionally(error)
                } catch (_: Exception) {
                    result.complete(null)
                }
            }
        } catch (_: RejectedExecutionException) {
            return null
        }
        return try {
            withTimeoutOrNull(timeoutMs.toLong()) { result.await() }
        } finally {
            if (!result.isCompleted) future.cancel(true)
        }
    }

    suspend fun icmpLatency(
        host: String,
        port: Int,
        timeoutMs: Int,
        protect: ((FileDescriptor) -> Unit)? = null,
        resolve: ((String) -> InetAddress)? = null,
    ): Int = withContext(Dispatchers.IO) {
        var fd: FileDescriptor? = null
        try {
            val addr = resolveHostBounded(host, timeoutMs, resolve) ?: return@withContext -1
            val isV6 = addr is Inet6Address
            val proto = if (isV6) IPPROTO_ICMPV6 else IPPROTO_ICMP
            val domain = if (isV6) OsConstants.AF_INET6 else OsConstants.AF_INET
            val echoType = if (isV6) ICMPV6_ECHO_REQUEST else ICMP_ECHO_REQUEST
            val expectReply = if (isV6) ICMPV6_ECHO_REPLY else ICMP_ECHO_REPLY

            fd = Os.socket(domain, OsConstants.SOCK_DGRAM, proto)

            protectOrThrow(protect, fd)

            val id = Process.myPid() and 0xFFFF
            val seq = 1
            val packet = buildEchoRequest(echoType, id, seq, isV6)

            val start = System.nanoTime()
            Os.sendto(fd, packet, 0, packet.size, 0, addr, 0)
            if (!awaitReadable(fd, timeoutMs)) return@withContext -1

            val buf = ByteArray(1500)
            val n = Os.recvfrom(fd, buf, 0, buf.size, 0, null)
            val rttMs = ((System.nanoTime() - start) / 1_000_000).toInt().coerceAtLeast(1)

            val replyType = if (n >= 1) buf[0].toInt() and 0xFF else -1
            val replySeq = if (n >= 8) ((buf[6].toInt() and 0xFF) shl 8) or (buf[7].toInt() and 0xFF) else -1
            if (n >= 8 && replyType == expectReply && replySeq == seq) rttMs else -1
        } catch (e: ProbeRouteLost) {
            NOT_MEASURED
        } catch (e: ErrnoException) {
            if (e.errno == OsConstants.EAGAIN) {
                -1
            } else {
                tcpLatency(host, port, timeoutMs, protect, resolve)
            }
        } catch (e: Exception) {
            -1
        } finally {
            fd?.let { runCatching { Os.close(it) } }
        }
    }

    private fun buildEchoRequest(type: Int, id: Int, seq: Int, isV6: Boolean): ByteArray {
        val payload = ByteArray(32) { it.toByte() }
        val pkt = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.BIG_ENDIAN)
        pkt.put(type.toByte())
        pkt.put(0)
        pkt.putShort(0)
        pkt.putShort(id.toShort())
        pkt.putShort(seq.toShort())
        pkt.put(payload)
        val bytes = pkt.array()
        if (!isV6) {
            val csum = checksum(bytes)
            bytes[2] = ((csum ushr 8) and 0xFF).toByte()
            bytes[3] = (csum and 0xFF).toByte()
        }
        return bytes
    }

    private fun checksum(data: ByteArray): Int {
        var sum = 0
        var i = 0
        while (i < data.size - 1) {
            sum += ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            i += 2
        }
        if (i < data.size) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while ((sum shr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum shr 16)
        }
        return sum.inv() and 0xFFFF
    }

    suspend fun udpLatency(
        host: String,
        port: Int,
        timeoutMs: Int = 3000,
        protect: ((FileDescriptor) -> Unit)? = null,
        resolve: ((String) -> InetAddress)? = null,
    ): Int = withContext(Dispatchers.IO) {
        var fd: FileDescriptor? = null
        try {
            val addr = resolveHostBounded(host, timeoutMs, resolve) ?: return@withContext -1
            val isV6 = addr is Inet6Address
            val domain = if (isV6) OsConstants.AF_INET6 else OsConstants.AF_INET

            val sock = Os.socket(domain, OsConstants.SOCK_DGRAM, 0)
            fd = sock

            protectOrThrow(protect, sock)

            Os.connect(sock, addr, port)

            val payload = ByteArray(8)
            val start = System.nanoTime()
            Os.sendto(sock, payload, 0, payload.size, 0, addr, port)

            val buf = ByteArray(1500)
            if (!awaitReadable(sock, timeoutMs)) return@withContext -1
            try {
                Os.recvfrom(sock, buf, 0, buf.size, 0, null)
                ((System.nanoTime() - start) / 1_000_000).toInt().coerceAtLeast(1)
            } catch (e: ErrnoException) {
                when (e.errno) {
                    OsConstants.EAGAIN -> -1
                    OsConstants.ECONNREFUSED ->
                        ((System.nanoTime() - start) / 1_000_000).toInt().coerceAtLeast(1)
                    else -> -1
                }
            }
        } catch (e: ProbeRouteLost) {
            NOT_MEASURED
        } catch (e: Exception) {
            -1
        } finally {
            fd?.let { runCatching { Os.close(it) } }
        }
    }

    suspend fun tcpLatency(
        host: String,
        port: Int,
        timeoutMs: Int = 3000,
        protect: ((FileDescriptor) -> Unit)? = null,
        resolve: ((String) -> InetAddress)? = null,
    ): Int {
        val first = tcpConnectOnce(host, port, timeoutMs, protect, resolve)
        if (first < 0) return first
        val second = tcpConnectOnce(host, port, timeoutMs, protect, resolve)
        return warmResult(first, second)
    }

    @VisibleForTesting
    internal fun warmResult(first: Int, second: Int): Int =
        if (second in 0 until first) second else first

    private suspend fun tcpConnectOnce(
        host: String,
        port: Int,
        timeoutMs: Int,
        protect: ((FileDescriptor) -> Unit)?,
        resolve: ((String) -> InetAddress)?,
    ): Int = withContext(Dispatchers.IO) {
        var fd: FileDescriptor? = null
        try {
            val addr = resolveHostBounded(host, timeoutMs, resolve) ?: return@withContext -1
            val isV6 = addr is Inet6Address
            val domain = if (isV6) OsConstants.AF_INET6 else OsConstants.AF_INET

            val sock = Os.socket(
                domain,
                OsConstants.SOCK_STREAM or LINUX_SOCK_NONBLOCK,
                0,
            )
            fd = sock

            protectOrThrow(protect, sock)

            val start = System.nanoTime()
            val connectedImmediately =
                try {
                    Os.connect(sock, addr, port)
                    true
                } catch (e: ErrnoException) {
                    if (e.errno == OsConstants.EINPROGRESS) {
                        false
                    } else {
                        throw e
                    }
                }

            if (!connectedImmediately) {
                val pfd = StructPollfd().apply {
                    this.fd = sock
                    events = OsConstants.POLLOUT.toShort()
                }
                val ready = Os.poll(arrayOf(pfd), timeoutMs)
                if (ready == 0) return@withContext -1

                try {
                    Os.connect(sock, addr, port)
                } catch (e: ErrnoException) {
                    if (e.errno != OsConstants.EISCONN) return@withContext -1
                }
            }

            ((System.nanoTime() - start) / 1_000_000).toInt().coerceAtLeast(1)
        } catch (e: ProbeRouteLost) {
            NOT_MEASURED
        } catch (e: Exception) {
            -1
        } finally {
            fd?.let { runCatching { Os.close(it) } }
        }
    }

    private fun protectOrThrow(protect: ((FileDescriptor) -> Unit)?, fd: FileDescriptor) {
        if (protect == null) return
        try {
            protect(fd)
        } catch (e: ProbeRouteLost) {
            throw e
        } catch (e: Exception) {
            throw ProbeRouteLost(e)
        }
    }

    private fun awaitReadable(fd: FileDescriptor, timeoutMs: Int): Boolean {
        val pollFd = StructPollfd().apply {
            this.fd = fd
            events = (OsConstants.POLLIN or OsConstants.POLLERR).toShort()
        }
        return Os.poll(arrayOf(pollFd), timeoutMs) > 0
    }
}
