package com.th3web.lean.core

import android.annotation.SuppressLint
import android.net.DnsResolver
import android.net.Network
import android.os.Build
import android.os.CancellationSignal
import android.system.ErrnoException
import androidx.annotation.RequiresApi
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Future
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import libcore.ExchangeContext
import libcore.LocalDNSTransport

class LocalResolver(
    private val underlyingNetwork: () -> Network?,
    private val vpnActive: () -> Boolean = { false },
) : LocalDNSTransport {
    override fun raw(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    override fun networkHandle(): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            underlyingNetwork()?.networkHandle ?: 0L
        } else {
            0L
        }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("InlinedApi")
    override fun exchange(ctx: ExchangeContext, message: ByteArray) {
        val reported = AtomicBoolean(false)
        try {
            exchangeOrThrow(ctx, message, reported)
        } catch (fatal: Throwable) {
            if (reported.compareAndSet(false, true)) {
                runCatching { ctx.errorCode(RCODE_FAILURE) }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("InlinedApi")
    private fun exchangeOrThrow(ctx: ExchangeContext, message: ByteArray, reported: AtomicBoolean) {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val targetNetwork = underlyingNetwork()
        if (targetNetwork == null && vpnActive()) {
            if (reported.compareAndSet(false, true)) ctx.errorCode(RCODE_FAILURE)
            return
        }
        val done = CountDownLatch(1)
        val signal = CancellationSignal()
        ctx.onCancel {
            if (reported.compareAndSet(false, true)) {
                signal.cancel()
                done.countDown()
            }
        }
        DnsResolver.getInstance().rawQuery(
            targetNetwork,
            message,
            DnsResolver.FLAG_NO_RETRY,
            DNS_EXECUTOR,
            signal,
            object : DnsResolver.Callback<ByteArray> {
                override fun onAnswer(answer: ByteArray, rcode: Int) {
                    if (reported.compareAndSet(false, true)) {
                        if (rawDnsAnswerHasFakeIp(answer)) ctx.errorCode(RCODE_FAILURE)
                        else ctx.rawSuccess(answer)
                        done.countDown()
                    }
                }

                override fun onError(error: DnsResolver.DnsException) {
                    if (reported.compareAndSet(false, true)) {
                        val cause = error.cause
                        if (cause is ErrnoException) ctx.errnoCode(cause.errno)
                        else ctx.errorCode(error.code)
                        done.countDown()
                    }
                }
            },
        )
        if (!done.await(DNS_DEADLINE_SECONDS, TimeUnit.SECONDS) &&
            reported.compareAndSet(false, true)
        ) {
            signal.cancel()
            ctx.errorCode(RCODE_TIMEOUT)
        }
    }

    override fun lookup(ctx: ExchangeContext, network: String, domain: String) {
        val running = AtomicReference<Future<*>?>(null)
        val completion = DnsLookupCompletion { running.get()?.cancel(true) }
        try {
            lookupOrThrow(ctx, network, domain, completion, running)
        } catch (fatal: Throwable) {
            completion.report { runCatching { ctx.errorCode(RCODE_FAILURE) } }
        }
    }

    private fun lookupOrThrow(
        ctx: ExchangeContext,
        network: String,
        domain: String,
        completion: DnsLookupCompletion,
        running: AtomicReference<Future<*>?>,
    ) {
        val targetNetwork = underlyingNetwork()
        if (targetNetwork == null && vpnActive()) {
            completion.report { ctx.errorCode(RCODE_FAILURE) }
            return
        }
        val task = DNS_EXECUTOR.submit<List<InetAddress>> {
            val result = targetNetwork?.getAllByName(domain) ?: InetAddress.getAllByName(domain)
            val filtered = result.filterNot(::isFakeIpAddress)
            when (network) {
                "ip4" -> filtered.filterIsInstance<Inet4Address>()
                "ip6" -> filtered.filterIsInstance<Inet6Address>()
                else -> filtered
            }
        }
        running.set(task)
        ctx.onCancel(completion::cancel)
        try {
            val answer = task.get(DNS_DEADLINE_SECONDS, TimeUnit.SECONDS)
            completion.report {
                if (answer.isEmpty()) {
                    ctx.errorCode(RCODE_NXDOMAIN)
                } else {
                    ctx.success(answer.mapNotNull { it.hostAddress?.substringBefore('%') }.joinToString("\n"))
                }
            }
        } catch (_: UnknownHostException) {
            completion.report { ctx.errorCode(RCODE_NXDOMAIN) }
        } catch (_: TimeoutException) {
            completion.report {
                task.cancel(true)
                ctx.errorCode(RCODE_TIMEOUT)
            }
        } catch (_: CancellationException) {
            completion.cancel()
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            completion.cancel()
        } catch (error: java.util.concurrent.ExecutionException) {
            completion.report {
                if (error.cause is UnknownHostException) ctx.errorCode(RCODE_NXDOMAIN)
                else ctx.errorCode(RCODE_FAILURE)
            }
        }
    }

    private companion object {
        const val DNS_DEADLINE_SECONDS = 10L
        const val RCODE_FAILURE = 2
        const val RCODE_TIMEOUT = 2
        const val RCODE_NXDOMAIN = 3
        val DNS_EXECUTOR = Executors.newCachedThreadPool { runnable ->
            Thread(runnable, "lean-dns").apply { isDaemon = true }
        }
    }
}

internal fun isFakeIpAddress(address: InetAddress): Boolean {
    val raw = address.address
    return isFakeIpBytes(raw, 0, raw.size)
}

internal fun isFakeIpBytes(raw: ByteArray, offset: Int, length: Int): Boolean = when (length) {
    4 -> (raw[offset].toInt() and 0xFF) == 198 && (raw[offset + 1].toInt() and 0xFE) == 18
    16 -> (raw[offset].toInt() and 0xFF) == 0xFC && (raw[offset + 1].toInt() and 0xC0) == 0
    else -> false
}

internal fun rawDnsAnswerHasFakeIp(packet: ByteArray): Boolean {
    if (packet.size < 12) return false
    val qdCount = ((packet[4].toInt() and 0xFF) shl 8) or (packet[5].toInt() and 0xFF)
    val anCount = ((packet[6].toInt() and 0xFF) shl 8) or (packet[7].toInt() and 0xFF)
    if (anCount == 0) return false
    var pos = 12
    repeat(qdCount) {
        pos = skipDnsName(packet, pos)
        if (pos < 0 || pos + 4 > packet.size) return false
        pos += 4
    }
    repeat(anCount) {
        pos = skipDnsName(packet, pos)
        if (pos < 0 || pos + 10 > packet.size) return false
        val type = ((packet[pos].toInt() and 0xFF) shl 8) or (packet[pos + 1].toInt() and 0xFF)
        val rdLength = ((packet[pos + 8].toInt() and 0xFF) shl 8) or (packet[pos + 9].toInt() and 0xFF)
        val rdata = pos + 10
        if (rdata + rdLength > packet.size) return false
        if (type == 1 && rdLength == 4 && isFakeIpBytes(packet, rdata, 4)) return true
        if (type == 28 && rdLength == 16 && isFakeIpBytes(packet, rdata, 16)) return true
        pos = rdata + rdLength
    }
    return false
}

private fun skipDnsName(packet: ByteArray, start: Int): Int {
    var pos = start
    while (pos < packet.size) {
        val len = packet[pos].toInt() and 0xFF
        when {
            len == 0 -> return pos + 1
            (len and 0xC0) == 0xC0 -> return if (pos + 2 <= packet.size) pos + 2 else -1
            (len and 0xC0) != 0 -> return -1
            else -> {
                pos += 1 + len
                if (pos > packet.size) return -1
            }
        }
    }
    return -1
}

internal class DnsLookupCompletion(private val interrupt: () -> Unit) {
    private val terminal = AtomicBoolean(false)

    fun cancel() {
        if (terminal.compareAndSet(false, true)) interrupt()
    }

    fun report(block: () -> Unit): Boolean {
        if (!terminal.compareAndSet(false, true)) return false
        block()
        return true
    }
}
