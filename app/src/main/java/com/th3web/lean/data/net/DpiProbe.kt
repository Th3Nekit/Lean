package com.th3web.lean.data.net

import android.content.Context
import android.net.Network
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DpiProbe {
    enum class Verdict {
        Clear,
        Blocked,
        Unknown,
    }

    data class Finding(
        val id: String,
        val title: String,
        val verdict: Verdict,
        val detail: String,
    )

    data class Report(val findings: List<Finding>) {
        fun verdictOf(id: String): Verdict =
            findings.firstOrNull { it.id == id }?.verdict ?: Verdict.Unknown

        val needsTweaks: Boolean
            get() = verdictOf(ID_TLS_SNI) == Verdict.Blocked ||
                verdictOf(ID_SUSTAINED) == Verdict.Blocked ||
                verdictOf(ID_DNS) == Verdict.Blocked
    }

    const val ID_TCP = "tcp"
    const val ID_TLS_SNI = "tls_sni"
    const val ID_UDP = "udp"
    const val ID_DNS = "dns"
    const val ID_SUSTAINED = "sustained"

    suspend fun run(
        context: Context,
        onFinding: (Finding) -> Unit = {},
    ): Report = withContext(Dispatchers.IO) {
        val network = PhysicalNetwork.find(context)
        val findings = mutableListOf<Finding>()
        fun add(finding: Finding) {
            findings += finding
            onFinding(finding)
        }
        add(probeTcp(network))
        add(probeTlsSni(network))
        add(probeUdp(network))
        add(probeDns(network))
        add(probeSustained(network))
        Report(findings)
    }

    private fun probeTcp(network: Network?): Finding {
        val ms = connectTcp(network, CONTROL_HOST, 443)
        return Finding(
            id = ID_TCP,
            title = "Выход в сеть",
            verdict = if (ms != null) Verdict.Clear else Verdict.Blocked,
            detail = if (ms != null) {
                "TCP 443 открывается за %d мс".format(ms)
            } else {
                "порт 443 не открывается даже до %s — проблема в самой сети".format(CONTROL_HOST)
            },
        )
    }

    private fun probeTlsSni(network: Network?): Finding {
        val tcp = connectTcp(network, SNI_TEST_HOST, 443)
        val tls = handshake(network, SNI_TEST_HOST)
        return when {
            tcp != null && tls -> Finding(
                ID_TLS_SNI,
                "Фильтр по имени сайта (SNI)",
                Verdict.Clear,
                "рукопожатие TLS с %s проходит".format(SNI_TEST_HOST),
            )
            tcp != null && !tls -> Finding(
                ID_TLS_SNI,
                "Фильтр по имени сайта (SNI)",
                Verdict.Blocked,
                "порт открыт, но TLS с именем %s обрывают — классический DPI".format(SNI_TEST_HOST),
            )
            else -> Finding(
                ID_TLS_SNI,
                "Фильтр по имени сайта (SNI)",
                Verdict.Unknown,
                "адрес %s недоступен целиком — по имени судить нельзя".format(SNI_TEST_HOST),
            )
        }
    }

    private fun probeUdp(network: Network?): Finding {
        val answered = dnsQuery(network, UDP_RESOLVER, CONTROL_HOST) != null
        return Finding(
            id = ID_UDP,
            title = "UDP наружу",
            verdict = if (answered) Verdict.Clear else Verdict.Blocked,
            detail = if (answered) {
                "UDP работает — Hysteria2, TUIC и WireGuard поедут"
            } else {
                "UDP до %s не проходит — Hysteria2, TUIC и WireGuard здесь не поедут".format(UDP_RESOLVER)
            },
        )
    }

    private fun probeDns(network: Network?): Finding {
        val public = dnsQuery(network, UDP_RESOLVER, DNS_TEST_HOST)
        val system = runCatching {
            if (network != null) {
                network.getAllByName(DNS_TEST_HOST).map { it.hostAddress }
            } else {
                InetAddress.getAllByName(DNS_TEST_HOST).map { it.hostAddress }
            }
        }.getOrNull()?.filterNotNull().orEmpty()
        return when {
            public == null && system.isEmpty() -> Finding(
                ID_DNS,
                "Подмена DNS",
                Verdict.Unknown,
                "ни один резолвер не ответил",
            )
            public == null -> Finding(
                ID_DNS,
                "Подмена DNS",
                Verdict.Blocked,
                "публичный DNS по UDP не отвечает, остаётся только провайдерский",
            )
            system.isEmpty() -> Finding(
                ID_DNS,
                "Подмена DNS",
                Verdict.Blocked,
                "системный резолвер не отдаёт адрес для %s".format(DNS_TEST_HOST),
            )
            system.any { it in public } -> Finding(
                ID_DNS,
                "Подмена DNS",
                Verdict.Clear,
                "системный и публичный DNS согласны",
            )
            else -> Finding(
                ID_DNS,
                "Подмена DNS",
                Verdict.Blocked,
                "системный DNS отдаёт %s, публичный — %s".format(
                    system.first(),
                    public.first(),
                ),
            )
        }
    }

    private suspend fun probeSustained(network: Network?): Finding {
        val result = sustainedOnPhysical(network)
        return when (result) {
            is ConnectionChecker.SustainedResult.Survived -> Finding(
                ID_SUSTAINED,
                "Обрыв на объёме (ТСПУ)",
                Verdict.Clear,
                "256 КБ прошли целиком, %d КБ/с".format(result.kbps),
            )
            is ConnectionChecker.SustainedResult.Torn -> Finding(
                ID_SUSTAINED,
                "Обрыв на объёме (ТСПУ)",
                Verdict.Blocked,
                "соединение оборвали после %d КБ — помогает фрагментация".format(result.bytes / 1024),
            )
            ConnectionChecker.SustainedResult.Failed -> Finding(
                ID_SUSTAINED,
                "Обрыв на объёме (ТСПУ)",
                Verdict.Unknown,
                "загрузка не началась — судить не о чем",
            )
        }
    }

    private fun sustainedOnPhysical(network: Network?): ConnectionChecker.SustainedResult {
        val url = ConnectionChecker.stressUrl(ConnectionChecker.SUSTAINED_TARGET_BYTES)
        var conn: HttpURLConnection? = null
        return try {
            val target = URL(url)
            conn = (network?.openConnection(target) ?: target.openConnection()) as HttpURLConnection
            conn.apply {
                connectTimeout = SUSTAINED_TIMEOUT_MS
                readTimeout = SUSTAINED_TIMEOUT_MS
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", Http.userAgent)
                setRequestProperty("Accept-Encoding", "identity")
            }
            val code = conn.responseCode
            if (code != 200 && code != 206) return ConnectionChecker.SustainedResult.Failed
            val started = System.nanoTime()
            var total = 0
            val buffer = ByteArray(16 * 1024)
            val torn = try {
                conn.inputStream.use { input ->
                    while (total < ConnectionChecker.SUSTAINED_TARGET_BYTES) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                    }
                }
                false
            } catch (_: IOException) {
                true
            }
            val ms = ((System.nanoTime() - started) / 1_000_000L).toInt().coerceAtLeast(1)
            when {
                total >= ConnectionChecker.SUSTAINED_TARGET_BYTES -> {
                    val kbps = ((total.toLong() * 1000L) / (ms.toLong() * 1024L)).toInt()
                    ConnectionChecker.SustainedResult.Survived(total, ms, kbps.coerceAtLeast(1))
                }
                total > 0 || torn -> ConnectionChecker.SustainedResult.Torn(total, ms)
                else -> ConnectionChecker.SustainedResult.Failed
            }
        } catch (_: Throwable) {
            ConnectionChecker.SustainedResult.Failed
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun connectTcp(network: Network?, host: String, port: Int): Int? {
        var socket: Socket? = null
        return try {
            socket = Socket()
            network?.bindSocket(socket)
            val started = System.nanoTime()
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            ((System.nanoTime() - started) / 1_000_000L).toInt().coerceAtLeast(1)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun handshake(network: Network?, host: String): Boolean {
        var plain: Socket? = null
        var tls: SSLSocket? = null
        return try {
            plain = Socket()
            network?.bindSocket(plain)
            plain.connect(InetSocketAddress(host, 443), CONNECT_TIMEOUT_MS)
            tls = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(plain, host, 443, true) as SSLSocket
            tls.soTimeout = CONNECT_TIMEOUT_MS
            tls.startHandshake()
            true
        } catch (_: SSLException) {
            false
        } catch (_: IOException) {
            false
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { tls?.close() }
            runCatching { plain?.close() }
        }
    }

    private fun dnsQuery(network: Network?, resolver: String, host: String): List<String>? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            network?.bindSocket(socket)
            socket.soTimeout = DNS_TIMEOUT_MS
            val query = buildDnsQuery(host)
            val address = InetAddress.getByName(resolver)
            socket.send(DatagramPacket(query, query.size, address, 53))
            val buffer = ByteArray(512)
            val response = DatagramPacket(buffer, buffer.size)
            socket.receive(response)
            parseDnsAnswers(buffer, response.length).takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun buildDnsQuery(host: String): ByteArray {
        val labels = host.split('.').filter { it.isNotEmpty() }
        val body = ArrayList<Byte>(host.length + 18)
        body += byteArrayOf(0x4C, 0x4E, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00).toList()
        labels.forEach { label ->
            body += label.length.toByte()
            body += label.toByteArray(Charsets.US_ASCII).toList()
        }
        body += 0
        body += byteArrayOf(0x00, 0x01, 0x00, 0x01).toList()
        return body.toByteArray()
    }

    private fun parseDnsAnswers(buffer: ByteArray, length: Int): List<String> {
        if (length < 12) return emptyList()
        fun u16(at: Int) = ((buffer[at].toInt() and 0xFF) shl 8) or (buffer[at + 1].toInt() and 0xFF)
        val questions = u16(4)
        val answers = u16(6)
        var cursor = 12
        repeat(questions) {
            while (cursor < length && buffer[cursor] != 0.toByte()) {
                val len = buffer[cursor].toInt() and 0xFF
                if (len and 0xC0 == 0xC0) { cursor += 2; return@repeat }
                cursor += len + 1
            }
            cursor += 1 + 4
        }
        val addresses = mutableListOf<String>()
        repeat(answers) {
            if (cursor + 12 > length) return addresses
            if (buffer[cursor].toInt() and 0xC0 == 0xC0) {
                cursor += 2
            } else {
                while (cursor < length && buffer[cursor] != 0.toByte()) {
                    cursor += (buffer[cursor].toInt() and 0xFF) + 1
                }
                cursor += 1
            }
            if (cursor + 10 > length) return addresses
            val type = u16(cursor)
            val rdLength = u16(cursor + 8)
            cursor += 10
            if (type == 1 && rdLength == 4 && cursor + 4 <= length) {
                addresses += (0..3).joinToString(".") { (buffer[cursor + it].toInt() and 0xFF).toString() }
            }
            cursor += rdLength
        }
        return addresses
    }

    private const val CONTROL_HOST = "www.google.com"

    private const val SNI_TEST_HOST = "rutracker.org"

    private const val DNS_TEST_HOST = "rutracker.org"

    private const val UDP_RESOLVER = "8.8.8.8"

    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val DNS_TIMEOUT_MS = 3_000
    private const val SUSTAINED_TIMEOUT_MS = 15_000
}
