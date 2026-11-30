package com.th3web.lean.data.net

import android.content.Context
import android.net.Network
import android.util.Log
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLException
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

private const val MIB = 1_048_576L

private const val UPLOAD_FIRST_BODY_BYTES = 1 * MIB
private const val UPLOAD_MIN_BODY_BYTES = 256 * 1024L
private const val UPLOAD_MAX_BODY_BYTES = 32 * MIB

private const val UPLOAD_FILL = 0.9

object SpeedTest {
    data class Server(
        val id: String,
        val sponsor: String,
        val place: String,
        val host: String,
        val distanceKm: Int,
        val kind: Kind = Kind.Ookla,
    ) {
        enum class Kind { Ookla, Cloudflare, LibreSpeed }

        val latencyUrl: String
            get() = when (kind) {
                Kind.Ookla -> "https://$host/speedtest/latency.txt"
                Kind.Cloudflare -> "https://$host/__down?bytes=0"
                Kind.LibreSpeed -> "https://$host/empty.php"
            }

        val downloadChunkBytes: Long
            get() = when (kind) {
                Kind.Ookla -> OOKLA_CHUNK_BYTES
                Kind.Cloudflare -> CLOUDFLARE_CHUNK_BYTES
                Kind.LibreSpeed -> LIBRESPEED_CHUNK_BYTES
            }

        fun downloadUrl(bytes: Long): String = when (kind) {
            Kind.Ookla -> "https://$host/download?size=$bytes&nocache=${nonce()}"
            Kind.Cloudflare -> "https://$host/__down?bytes=$bytes"
            Kind.LibreSpeed ->
                "https://$host/garbage.php?ckSize=${(bytes / MIB).coerceAtLeast(1)}&nocache=${nonce()}"
        }

        val uploadUrl: String
            get() = when (kind) {
                Kind.Ookla -> "https://$host/upload"
                Kind.Cloudflare -> "https://$host/__up"
                Kind.LibreSpeed -> "https://$host/empty.php"
            }
    }

    val BUILT_IN_TARGETS: List<Server> = listOf(
        Server("selectel", "Selectel", "Москва", "speedtest.selectel.ru", 0, Server.Kind.LibreSpeed),
        Server("46685", "fdcservers.net", "Москва", "speedtest.dme.fdcservers.net:8080", 0),
        Server("58664", "ProCloud", "Москва", "speedtest.procloud.ru:8080", 0),
        Server("12461", "PG-19", "Таганрог", "speedtesttgn.pg19.ru:8080", 0),
        Server("27144", "Yacolo", "Кемерово", "speedtest.yacolo.com:8080", 0),
        Server("40162", "RIKT", "Междуреченск", "speedtest.rikt.ru.prod.hosts.ooklaserver.net:8080", 0),
        Server("46700", "fdcservers.net", "Хабаровск", "speedtest.khv.fdcservers.net:8080", 0),
        cloudflareFallback(),
    )

    fun cloudflareFallback(): Server = Server(
        id = "cloudflare",
        sponsor = "Cloudflare",
        place = "ближайший узел",
        host = "speed.cloudflare.com",
        distanceKm = 0,
        kind = Server.Kind.Cloudflare,
    )

    enum class Phase { Latency, Download, Upload }

    data class Progress(val phase: Phase, val mbps: Double, val fraction: Float)

    data class Result(
        val downloadMbps: Double?,
        val uploadMbps: Double?,
        val pingMs: Int?,
        val jitterMs: Int?,
        val viaTunnel: Boolean,
        val server: Server,
        val downloadNote: String? = null,
        val uploadNote: String? = null,
        val path: String? = null,
        val atMillis: Long = System.currentTimeMillis(),
    ) {
        val isEmpty: Boolean get() = downloadMbps == null && uploadMbps == null && pingMs == null
    }

    const val NOTE_NO_ANSWER = "сервер не отвечает"
    const val NOTE_REFUSED = "сервер отклонил запрос"
    const val NOTE_TLS = "TLS не прошёл"
    const val NOTE_DNS = "адрес не разрешается"
    const val NOTE_BLOCKED = "соединение отклонено"
    const val NOTE_NOTHING = "нет данных"

    suspend fun discoverServers(
        context: Context,
        viaTunnel: Boolean,
        limit: Int = SERVER_LIST_LIMIT,
    ): List<Server> = withContext(Dispatchers.IO) {
        val network = if (viaTunnel) null else PhysicalNetwork.find(context)
        val body = runCatching { fetchText(network, "$SERVER_LIST_URL&limit=$limit") }
            .onFailure { Log.i(TAG, "каталог Ookla недоступен: ${reasonOf(it)}") }
            .getOrNull()
            ?: return@withContext emptyList()
        runCatching { parseServers(body) }.getOrDefault(emptyList())
    }

    private fun parseServers(json: String): List<Server> {
        val array = JSONArray(json)
        val servers = mutableListOf<Server>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            if (item.optInt("https_functional", 0) != 1) continue
            val host = item.optString("host").takeIf { it.isNotBlank() } ?: continue
            servers += Server(
                id = item.optString("id", host),
                sponsor = item.optString("sponsor").ifBlank { host.substringBefore(':') },
                place = listOf(item.optString("name"), item.optString("country"))
                    .filter { it.isNotBlank() }
                    .joinToString(", "),
                host = host,
                distanceKm = item.optDouble("distance", 0.0).toInt(),
            )
        }
        return servers
    }

    suspend fun pickFastest(
        context: Context,
        candidates: List<Server>,
        viaTunnel: Boolean,
    ): Server? = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) return@withContext null
        val network = if (viaTunnel) null else PhysicalNetwork.find(context)
        val timed = mutableListOf<Pair<Server, Int>>()
        for (server in candidates.take(LATENCY_CANDIDATES)) {
            if (!currentCoroutineContext().isActive) break
            val ms = timeToFirstByte(network, server.latencyUrl) ?: continue
            timed += server to ms
        }
        timed.sortBy { it.second }
        for ((server, ms) in timed) {
            if (!currentCoroutineContext().isActive) break
            if (serves(network, server)) {
                Log.i(TAG, "цель: ${server.host}, $ms мс")
                return@withContext server
            }
            Log.w(TAG, "${server.host} отвечает, но данные не отдаёт — беру следующий")
        }
        timed.firstOrNull()?.first ?: candidates.firstOrNull()
    }

    suspend fun verify(
        context: Context,
        server: Server,
        viaTunnel: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        serves(if (viaTunnel) null else PhysicalNetwork.find(context), server)
    }

    suspend fun run(
        context: Context,
        server: Server,
        viaTunnel: Boolean,
        onProgress: (Progress) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        val network = if (viaTunnel) null else PhysicalNetwork.find(context)
        if (!viaTunnel) Log.i(TAG, "в обход туннеля: ${PhysicalNetwork.describe(context, network)}")
        val latency = measureLatency(network, server, onProgress)
        val download = measureTransfer(network, server, Phase.Download, onProgress)
        val upload = measureTransfer(network, server, Phase.Upload, onProgress)
        Result(
            downloadMbps = download.mbps,
            uploadMbps = upload.mbps,
            pingMs = latency?.first,
            jitterMs = latency?.second,
            viaTunnel = viaTunnel,
            server = server,
            downloadNote = download.note,
            uploadNote = upload.note,
            path = if (viaTunnel) null else PhysicalNetwork.describe(context, network),
        )
    }

    private suspend fun measureLatency(
        network: Network?,
        server: Server,
        onProgress: (Progress) -> Unit,
    ): Pair<Int, Int>? {
        val samples = mutableListOf<Int>()
        repeat(LATENCY_SAMPLES) { index ->
            if (!currentCoroutineContext().isActive) return null
            val ms = timeToFirstByte(network, server.latencyUrl)
            if (ms != null && index > 0) samples += ms
            onProgress(Progress(Phase.Latency, 0.0, (index + 1f) / LATENCY_SAMPLES))
        }
        if (samples.isEmpty()) return null
        val ping = samples.min()
        val jitter = if (samples.size < 2) {
            0
        } else {
            samples.zipWithNext { a, b -> abs(a - b) }.average().toInt()
        }
        return ping to jitter
    }

    private data class Leg(val mbps: Double?, val note: String?)

    private suspend fun measureTransfer(
        network: Network?,
        server: Server,
        phase: Phase,
        onProgress: (Progress) -> Unit,
    ): Leg = coroutineScope {
        val moved = AtomicLong(0)
        val failure = AtomicReference<String?>(null)
        val fail: (String) -> Unit = { reason -> failure.compareAndSet(null, reason) }
        val started = System.nanoTime()
        val rampEnd = started + RAMP_MS * 1_000_000L
        val deadline = started + TRANSFER_WINDOW_MS * 1_000_000L
        val rampMark = AtomicLong(-1)
        val rampMarkAt = AtomicLong(0)

        val sampler = launch {
            val smoother = RateSmoother()
            while (isActive && System.nanoTime() < deadline) {
                delay(SAMPLE_TICK_MS)
                val now = System.nanoTime()
                val total = moved.get()
                if (rampMark.get() < 0 && now >= rampEnd) {
                    rampMark.set(total)
                    rampMarkAt.set(now)
                }
                onProgress(
                    Progress(
                        phase = phase,
                        mbps = smoother.observe(now, total),
                        fraction = ((now - started).toFloat() /
                            (TRANSFER_WINDOW_MS * 1_000_000f)).coerceIn(0f, 1f),
                    ),
                )
            }
        }

        val workers = (0 until STREAMS).map {
            launch {
                var chunk = UPLOAD_FIRST_BODY_BYTES
                while (isActive && System.nanoTime() < deadline) {
                    val carried = when (phase) {
                        Phase.Download -> pumpDownload(network, server, deadline, moved, fail)
                        Phase.Upload -> pumpUpload(network, server, deadline, moved, chunk, fail)
                            .also { chunk = it.nextChunk }
                            .carried
                        Phase.Latency -> 0L
                    }
                    if (carried <= 0L) break
                }
            }
        }
        workers.joinAll()
        sampler.cancel()

        val total = moved.get()
        val mark = rampMark.get()
        val markAt = rampMarkAt.get()
        val now = System.nanoTime()
        val rate = when {
            mark >= 0 && now > markAt && total > mark -> mbps(total - mark, now - markAt)
            total > 0 -> mbps(total, now - started)
            else -> null
        }
        if (rate == null) {
            val note = failure.get() ?: NOTE_NOTHING
            Log.w(TAG, "$phase не измерен на ${server.host}: $note")
            Leg(null, note)
        } else {
            Leg(rate, null)
        }
    }

    private fun pumpDownload(
        network: Network?,
        server: Server,
        deadline: Long,
        moved: AtomicLong,
        fail: (String) -> Unit,
    ): Long {
        var conn: HttpURLConnection? = null
        var carried = 0L
        return try {
            conn = open(network, server.downloadUrl(server.downloadChunkBytes), "GET")
            val code = conn.responseCode
            if (code !in 200..299) {
                Log.w(TAG, "приём: ${server.host} ответил $code")
                fail(NOTE_REFUSED)
                return 0
            }
            val buffer = ByteArray(BUFFER_BYTES)
            conn.inputStream.use { input ->
                while (System.nanoTime() < deadline) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    carried += read
                    moved.addAndGet(read.toLong())
                }
            }
            carried
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            if (carried <= 0L) fail(reasonOf(error))
            carried
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun pumpUpload(
        network: Network?,
        server: Server,
        deadline: Long,
        moved: AtomicLong,
        chunkBytes: Long,
        fail: (String) -> Unit,
    ): UploadOutcome {
        val size = chunkBytes.coerceIn(UPLOAD_MIN_BODY_BYTES, UPLOAD_MAX_BODY_BYTES)
        var conn: HttpURLConnection? = null
        var written = 0L
        var cutByClock = false
        return try {
            conn = open(network, server.uploadUrl, "POST").apply {
                doOutput = true
                setFixedLengthStreamingMode(size)
                setRequestProperty("Content-Type", "application/octet-stream")
            }
            val payload = ByteArray(BUFFER_BYTES) { (it * 31 + 7).toByte() }
            val startedAt = System.nanoTime()
            val out = conn.outputStream
            try {
                while (written < size) {
                    val slice = minOf(payload.size.toLong(), size - written).toInt()
                    out.write(payload, 0, slice)
                    written += slice
                    moved.addAndGet(slice.toLong())
                    if (System.nanoTime() >= deadline) {
                        cutByClock = true
                        break
                    }
                }
            } finally {
                runCatching { out.close() }
            }
            if (cutByClock) {
                return UploadOutcome(carried = written, nextChunk = size)
            }
            val elapsed = System.nanoTime() - startedAt
            val code = runCatching { conn.responseCode }.getOrDefault(-1)
            if (code in 200..299) {
                UploadOutcome(
                    carried = written,
                    nextChunk = nextUploadSize(size, elapsed, deadline - System.nanoTime()),
                )
            } else {
                Log.w(TAG, "отдача: ${server.host} ответил $code")
                fail(NOTE_REFUSED)
                moved.addAndGet(-written)
                UploadOutcome(carried = 0, nextChunk = size)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            if (cutByClock) return UploadOutcome(carried = written, nextChunk = size)
            fail(reasonOf(error))
            moved.addAndGet(-written)
            UploadOutcome(carried = 0, nextChunk = size)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private data class UploadOutcome(val carried: Long, val nextChunk: Long)

    private fun serves(network: Network?, server: Server): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = open(network, server.downloadUrl(server.downloadChunkBytes), "GET").apply {
                connectTimeout = VERIFY_TIMEOUT_MS
                readTimeout = VERIFY_TIMEOUT_MS
            }
            if (conn.responseCode !in 200..299) return false
            conn.inputStream.use { it.read(ByteArray(BUFFER_BYTES)) > 0 }
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun timeToFirstByte(network: Network?, url: String): Int? {
        val started = System.nanoTime()
        var conn: HttpURLConnection? = null
        return try {
            conn = open(network, url, "GET").apply {
                connectTimeout = VERIFY_TIMEOUT_MS
                readTimeout = VERIFY_TIMEOUT_MS
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { it.read() }
            ((System.nanoTime() - started) / 1_000_000L).toInt().coerceAtLeast(1)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun fetchText(network: Network?, url: String): String {
        var conn: HttpURLConnection? = null
        try {
            conn = open(network, url, "GET")
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            return conn.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun open(network: Network?, url: String, method: String): HttpURLConnection {
        val target = URL(url)
        val connection = if (network != null) {
            network.openConnection(target) as HttpURLConnection
        } else {
            com.th3web.lean.core.CoreManager.openThroughTunnel(target) as HttpURLConnection
        }
        return connection.apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = method
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("User-Agent", BROWSER_UA)
            setRequestProperty("Accept-Encoding", "identity")
        }
    }

    private fun reasonOf(error: Throwable): String = when (error) {
        is SocketTimeoutException -> NOTE_NO_ANSWER
        is SSLException -> NOTE_TLS
        is UnknownHostException -> NOTE_DNS
        is ConnectException -> NOTE_BLOCKED
        else -> error.javaClass.simpleName
    }

    private fun nonce(): Int = Random.nextInt(Int.MAX_VALUE)

    private const val TAG = "SpeedTest"

    private const val SERVER_LIST_URL =
        "https://www.speedtest.net/api/js/servers?engine=js&https_functional=true"

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Mobile Safari/537.36"

    private const val SERVER_LIST_LIMIT = 10
    private const val LATENCY_CANDIDATES = 4

    private const val STREAMS = 4

    private const val OOKLA_CHUNK_BYTES = 100_000_000L

    private const val CLOUDFLARE_CHUNK_BYTES = 50_000_000L

    private const val LIBRESPEED_CHUNK_BYTES = 100 * MIB

    private const val TRANSFER_WINDOW_MS = 8_000L

    private const val RAMP_MS = 2_000L

    private const val SAMPLE_TICK_MS = 300L

    private const val BUFFER_BYTES = 64 * 1024

    private const val LATENCY_SAMPLES = 6

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000

    private const val VERIFY_TIMEOUT_MS = 4_000
}

internal fun nextUploadSize(size: Long, elapsedNanos: Long, remainingNanos: Long): Long {
    if (elapsedNanos <= 0L || remainingNanos <= 0L) return size
    val bytesPerNano = size.toDouble() / elapsedNanos
    val want = (bytesPerNano * remainingNanos * UPLOAD_FILL).toLong()
    return want.coerceIn(UPLOAD_MIN_BODY_BYTES, UPLOAD_MAX_BODY_BYTES)
}

internal class RateSmoother(
    private val spanNanos: Long = SAMPLE_SPAN_MS * 1_000_000L,
    private val alpha: Double = SMOOTHING_ALPHA,
) {
    private val times = ArrayDeque<Long>()
    private val totals = ArrayDeque<Long>()
    private var blended = Double.NaN

    fun observe(nowNanos: Long, totalBytes: Long): Double {
        times.addLast(nowNanos)
        totals.addLast(totalBytes)
        while (times.size > 2 && nowNanos - times[1] >= spanNanos) {
            times.removeFirst()
            totals.removeFirst()
        }
        val raw = mbps(totalBytes - totals.first(), nowNanos - times.first())
        blended = if (blended.isNaN()) raw else blended + alpha * (raw - blended)
        return blended
    }

    val value: Double get() = if (blended.isNaN()) 0.0 else blended
}

internal const val SAMPLE_SPAN_MS = 1_200L

internal const val SMOOTHING_ALPHA = 0.45

private fun mbps(bytes: Long, nanos: Long): Double {
    if (nanos <= 0 || bytes <= 0) return 0.0
    return bytes * 8.0 / (nanos / 1_000_000_000.0) / 1_000_000.0
}
