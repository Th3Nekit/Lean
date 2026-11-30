package com.th3web.lean.data.net

import android.content.Context
import android.net.Network
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

object ServiceCheck {
    data class Service(
        val id: String,
        val name: String,
        val url: String,
    )

    val services: List<Service> = listOf(
        Service("youtube", "YouTube", "https://www.youtube.com/generate_204"),
        Service("telegram", "Telegram", "https://web.telegram.org/favicon.ico"),
        Service("discord", "Discord", "https://discord.com/api/v10/gateway"),
        Service("instagram", "Instagram", "https://www.instagram.com/favicon.ico"),
        Service("chatgpt", "ChatGPT", "https://chatgpt.com/favicon.ico"),
        Service("x", "X (Twitter)", "https://x.com/favicon.ico"),
        Service("steam", "Steam", "https://api.steampowered.com/ISteamWebAPIUtil/GetServerInfo/v1/"),
        Service("twitch", "Twitch", "https://www.twitch.tv/favicon.ico"),
        Service("spotify", "Spotify", "https://open.spotify.com/favicon.ico"),
        Service("rutracker", "RuTracker", "https://rutracker.org/favicon.ico"),
    )

    enum class Outcome {
        Reachable,
        Reset,
        Intercepted,
        Timeout,
        Skipped,
    }

    data class Probe(val outcome: Outcome, val ms: Int?) {
        val ok: Boolean get() = outcome == Outcome.Reachable
    }

    data class Status(
        val service: Service,
        val viaTunnel: Probe,
        val direct: Probe?,
    ) {
        val verdict: Verdict
            get() = when {
                viaTunnel.ok && direct?.ok == true -> Verdict.WorksEitherWay
                viaTunnel.ok && direct == null -> Verdict.Works
                viaTunnel.ok -> Verdict.BlockedWithoutVpn
                direct?.ok == true -> Verdict.BrokenByTunnel
                else -> Verdict.Unreachable
            }
    }

    enum class Verdict {
        Works,
        WorksEitherWay,
        BlockedWithoutVpn,
        BrokenByTunnel,
        Unreachable,
    }

    suspend fun checkAll(
        context: Context,
        list: List<Service> = services,
        includeDirect: Boolean = true,
        timeoutMs: Int = TIMEOUT_MS,
        onResult: (Status) -> Unit = {},
    ): List<Status> = coroutineScope {
        val physical = if (includeDirect) PhysicalNetwork.find(context) else null
        val gate = Semaphore(MAX_PARALLEL)
        list.map { service ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val viaTunnel = probe(null, service.url, timeoutMs)
                    val direct = physical?.let { probe(it, service.url, timeoutMs) }
                    Status(service, viaTunnel, direct).also(onResult)
                }
            }
        }.awaitAll()
    }

    private suspend fun probe(network: Network?, url: String, timeoutMs: Int): Probe =
        withContext(Dispatchers.IO) {
            val started = System.nanoTime()
            var conn: HttpURLConnection? = null
            try {
                val target = URL(url)
                conn = (network?.openConnection(target) ?: com.th3web.lean.core.CoreManager.openThroughTunnel(target))
                    as HttpURLConnection
                conn.apply {
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", BROWSER_UA)
                    setRequestProperty("Accept", "*/*")
                }
                val code = conn.responseCode
                val ms = ((System.nanoTime() - started) / 1_000_000L).toInt().coerceAtLeast(1)
                when {
                    code in 300..399 -> {
                        val location = conn.getHeaderField("Location")
                        val sameSite = location == null ||
                            runCatching { URL(URL(url), location).host }.getOrNull()
                                ?.endsWith(registrableSuffix(target.host)) == true
                        if (sameSite) Probe(Outcome.Reachable, ms) else Probe(Outcome.Intercepted, ms)
                    }
                    code in 200..599 -> Probe(Outcome.Reachable, ms)
                    else -> Probe(Outcome.Reset, ms)
                }
            } catch (_: SocketTimeoutException) {
                Probe(Outcome.Timeout, null)
            } catch (_: SSLException) {
                Probe(Outcome.Reset, null)
            } catch (_: IOException) {
                Probe(Outcome.Reset, null)
            } catch (_: Throwable) {
                Probe(Outcome.Reset, null)
            } finally {
                runCatching { conn?.disconnect() }
            }
        }

    private fun registrableSuffix(host: String): String =
        host.split('.').takeLast(2).joinToString(".")

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Mobile Safari/537.36"

    private const val MAX_PARALLEL = 4

    private const val TIMEOUT_MS = 4_000
}
