package com.th3web.lean.data.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

const val MAX_CONCURRENT_PROBES = 16

const val BACKGROUND_FLUSH_MS = 1_500L

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
suspend fun <T> runPingBurst(
    ids: List<String>,
    flushEveryMs: Long = 400,
    maxConcurrency: Int = MAX_CONCURRENT_PROBES,
    measure: suspend (String) -> T,
    publish: suspend (Map<String, T>) -> Unit,
) {
    if (ids.isEmpty()) return
    coroutineScope {
        val done = Channel<Pair<String, T>>(Channel.UNLIMITED)
        val gate = Semaphore(maxConcurrency)
        ids.forEach { id ->
            launch(Dispatchers.IO) {
                val ms = gate.withPermit { measure(id) }
                done.send(id to ms)
            }
        }
        launch(Dispatchers.IO) {
            val pending = LinkedHashMap<String, T>()
            var received = 0
            while (received < ids.size) {
                val first = done.receive()
                pending[first.first] = first.second
                received++
                while (received < ids.size) {
                    val next = select<Pair<String, T>?> {
                        done.onReceive { it }
                        onTimeout(flushEveryMs) { null }
                    } ?: break
                    pending[next.first] = next.second
                    received++
                }
                publish(pending.toMap())
                pending.clear()
            }
        }
    }
}
