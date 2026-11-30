package com.th3web.lean.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.th3web.lean.LeanApp
import com.th3web.lean.core.CoreManager
import com.th3web.lean.core.VpnState
import com.th3web.lean.data.SpeedTestHistoryStore
import com.th3web.lean.data.net.SpeedTest

class SpeedTestViewModel : ViewModel() {
    enum class Scope(val id: String) {
        Tunnel("tunnel"),

        Direct("direct"),

        Both("both"),
        ;

        companion object {
            fun of(id: String?): Scope = entries.firstOrNull { it.id == id } ?: Both
        }
    }

    sealed interface Stage {
        data object Idle : Stage

        data class Running(
            val phase: SpeedTest.Phase?,
            val viaTunnel: Boolean,
            val mbps: Double,
            val overall: Float,
        ) : Stage

        data object Done : Stage
    }

    private val app get() = LeanApp.instance
    private val history by lazy { SpeedTestHistoryStore(app) }

    private val _stage = MutableStateFlow<Stage>(Stage.Idle)
    val stage: StateFlow<Stage> = _stage.asStateFlow()

    private val _servers = MutableStateFlow<List<SpeedTest.Server>>(emptyList())
    val servers: StateFlow<List<SpeedTest.Server>> = _servers.asStateFlow()

    private val _pinned = MutableStateFlow<SpeedTest.Server?>(null)
    val pinned: StateFlow<SpeedTest.Server?> = _pinned.asStateFlow()

    private val _active = MutableStateFlow<SpeedTest.Server?>(null)
    val active: StateFlow<SpeedTest.Server?> = _active.asStateFlow()

    private val _scope = MutableStateFlow(Scope.Both)
    val scope: StateFlow<Scope> = _scope.asStateFlow()

    val tunnelUp: StateFlow<Boolean> = CoreManager.state
        .map { it is VpnState.Connected }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = CoreManager.state.value is VpnState.Connected,
        )

    private val _primary = MutableStateFlow<SpeedTest.Result?>(null)
    val primary: StateFlow<SpeedTest.Result?> = _primary.asStateFlow()

    private val _direct = MutableStateFlow<SpeedTest.Result?>(null)
    val direct: StateFlow<SpeedTest.Result?> = _direct.asStateFlow()

    private val _runs = MutableStateFlow(emptyList<SpeedTestHistoryStore.Entry>())
    val runs: StateFlow<List<SpeedTestHistoryStore.Entry>> = _runs.asStateFlow()

    private val _hadTunnel = MutableStateFlow(false)
    val hadTunnel: StateFlow<Boolean> = _hadTunnel.asStateFlow()

    private val _dialPeak = MutableStateFlow(0.0)
    val dialPeak: StateFlow<Double> = _dialPeak.asStateFlow()

    private var job: Job? = null

    @Volatile
    private var progress = RunProgress(legs = 1)

    init {
        viewModelScope.launch {
            _runs.value = history.load()
            _scope.value = Scope.of(history.scopeId)
        }
    }

    val running: Boolean get() = _stage.value is Stage.Running

    fun loadServers() {
        if (_servers.value.isNotEmpty() || running) return
        viewModelScope.launch {
            val viaTunnel = CoreManager.state.value is VpnState.Connected
            val offered = offer(SpeedTest.discoverServers(app, viaTunnel))
            _servers.value = offered
            val remembered = history.selectedEndpointId
            if (remembered != null && _pinned.value == null) {
                _pinned.value = offered.firstOrNull { it.id == remembered }
            }
        }
    }

    fun selectServer(server: SpeedTest.Server?) {
        if (_pinned.value?.id == server?.id) return
        _pinned.value = server
        history.selectedEndpointId = server?.id
        if (!running) {
            _primary.value = null
            _direct.value = null
            _dialPeak.value = 0.0
            _stage.value = Stage.Idle
        }
    }

    fun selectScope(scope: Scope) {
        if (_scope.value == scope) return
        _scope.value = scope
        history.scopeId = scope.id
        if (scope != Scope.Both && !running) _direct.value = null
    }

    fun start() {
        if (running) return
        job?.cancel()
        job = viewModelScope.launch {
            _dialPeak.value = maxOf(
                _primary.value?.downloadMbps ?: 0.0,
                _primary.value?.uploadMbps ?: 0.0,
            )
            _primary.value = null
            _direct.value = null

            val connectedState = CoreManager.state.value as? VpnState.Connected
            val connected = connectedState != null
            val mode = if (connected) _scope.value else Scope.Tunnel
            val compare = mode == Scope.Both
            val bypass = mode == Scope.Direct
            val legs = if (compare) 2 else 1
            _hadTunnel.value = connected && !bypass

            val serverName = connectedState?.let { state ->
                app.profiles.state.value.profiles.firstOrNull { it.id == state.profileId }?.name
            }.orEmpty()

            progress = RunProgress(legs)
            val ticker = launch {
                while (true) {
                    delay(TICK_MS)
                    tick()
                }
            }
            try {
                searching(viaTunnel = !bypass)
                val target = resolveTarget(viaTunnel = !bypass)
                _active.value = target
                val primaryResult = SpeedTest.run(app, target, viaTunnel = !bypass) {
                    onSample(viaTunnel = !bypass, sample = it)
                }
                _primary.value = primaryResult

                val directResult = if (compare) {
                    searching(viaTunnel = false)
                    val directTarget = resolveDirectTarget(target)
                    SpeedTest.run(app, directTarget, viaTunnel = false) {
                        onSample(viaTunnel = false, sample = it)
                    }
                } else {
                    null
                }
                _direct.value = directResult?.takeUnless { it.isEmpty }

                if (!primaryResult.isEmpty) {
                    _runs.value = history.add(
                        SpeedTestHistoryStore.Entry(
                            atMillis = primaryResult.atMillis,
                            serverName = if (_hadTunnel.value) serverName else "",
                            downloadMbps = primaryResult.downloadMbps,
                            uploadMbps = primaryResult.uploadMbps,
                            pingMs = primaryResult.pingMs,
                            jitterMs = primaryResult.jitterMs,
                            directDownloadMbps = _direct.value?.downloadMbps,
                            directUploadMbps = _direct.value?.uploadMbps,
                            endpointId = target.id,
                            endpointLabel = "${target.sponsor} · ${target.place}",
                            direct = !_hadTunnel.value,
                        ),
                    )
                }
            } finally {
                ticker.cancel()
            }
            _stage.value = Stage.Done
        }
    }

    private suspend fun resolveTarget(viaTunnel: Boolean): SpeedTest.Server {
        _pinned.value?.let { return it }
        val found = SpeedTest.discoverServers(app, viaTunnel)
        if (viaTunnel) _servers.value = offer(found)
        val candidates = found.ifEmpty { SpeedTest.BUILT_IN_TARGETS }
        return SpeedTest.pickFastest(app, candidates, viaTunnel)
            ?: SpeedTest.BUILT_IN_TARGETS.first()
    }

    private suspend fun resolveDirectTarget(shared: SpeedTest.Server): SpeedTest.Server =
        if (SpeedTest.verify(app, shared, viaTunnel = false)) shared else resolveTarget(viaTunnel = false)

    private fun offer(found: List<SpeedTest.Server>): List<SpeedTest.Server> =
        (found + SpeedTest.BUILT_IN_TARGETS).distinctBy { it.host }

    private fun onSample(viaTunnel: Boolean, sample: SpeedTest.Progress) {
        if (sample.mbps > _dialPeak.value) _dialPeak.value = sample.mbps
        val now = System.nanoTime()
        progress.enter(RunProgress.Step.of(sample.phase), viaTunnel, now)
        _stage.value = Stage.Running(
            phase = sample.phase,
            viaTunnel = viaTunnel,
            mbps = sample.mbps,
            overall = progress.at(now),
        )
    }

    private fun searching(viaTunnel: Boolean) {
        val now = System.nanoTime()
        progress.enter(RunProgress.Step.Search, viaTunnel, now)
        _stage.value = Stage.Running(
            phase = null,
            viaTunnel = viaTunnel,
            mbps = 0.0,
            overall = progress.at(now),
        )
    }

    private fun tick() {
        val now = System.nanoTime()
        _stage.update { stage ->
            if (stage is Stage.Running) stage.copy(overall = progress.at(now)) else stage
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _stage.value = if (_primary.value == null) Stage.Idle else Stage.Done
    }

    fun clearHistory() {
        history.clear()
        _runs.value = emptyList()
    }

    val downloadDeltaPercent: Int?
        get() {
            val tunnel = _primary.value?.downloadMbps ?: return null
            val direct = _direct.value?.downloadMbps ?: return null
            if (direct <= 0.0) return null
            return (((tunnel - direct) / direct) * 100).toInt()
        }

    private companion object {
        const val TICK_MS = 100L
    }
}

private const val TRANSFER_MS = 8_000L

internal class RunProgress(
    private val legs: Int,
    startedAt: Long = System.nanoTime(),
) {
    enum class Step(val expectedMs: Long, val timed: Boolean) {
        Search(2_500, timed = false),

        Latency(1_500, timed = false),

        Download(TRANSFER_MS, timed = true),
        Upload(TRANSFER_MS, timed = true),
        ;

        companion object {
            fun of(phase: SpeedTest.Phase): Step = when (phase) {
                SpeedTest.Phase.Latency -> Latency
                SpeedTest.Phase.Download -> Download
                SpeedTest.Phase.Upload -> Upload
            }
        }
    }

    private data class Mark(val step: Step, val leg: Int, val atNanos: Long)

    @Volatile
    private var mark = Mark(Step.Search, leg = 0, atNanos = startedAt)

    @Volatile
    private var highest = 0f

    fun enter(step: Step, viaTunnel: Boolean, nowNanos: Long) {
        val leg = if (legs > 1 && !viaTunnel) 1 else 0
        val current = mark
        if (current.step == step && current.leg == leg) return
        mark = Mark(step, leg, nowNanos)
    }

    fun at(nowNanos: Long): Float {
        val current = mark
        val elapsedMs = (nowNanos - current.atNanos).coerceAtLeast(0L) / 1_000_000f
        val raw = position(current.step, current.leg, elapsedMs, legs)
        val next = maxOf(highest, raw)
        highest = next
        return next
    }

    internal companion object {
        private val STEPS = Step.entries
        private val TOTAL_MS = STEPS.sumOf { it.expectedMs }.toFloat()

        fun position(step: Step, leg: Int, elapsedMs: Float, legs: Int): Float {
            val filled = fill(step, elapsedMs.coerceAtLeast(0f))
            val within = floorOf(step) + shareOf(step) * filled
            return ((leg + within) / legs.coerceAtLeast(1)).coerceIn(0f, 1f)
        }

        private fun fill(step: Step, elapsedMs: Float): Float {
            val expected = step.expectedMs.toFloat()
            if (!step.timed) return creep(elapsedMs, expected)
            val linear = (elapsedMs / expected).coerceAtMost(1f)
            val over = (elapsedMs - expected).coerceAtLeast(0f)
            return TIMED_FILL * linear + (1f - TIMED_FILL) * creep(over, expected / 4f)
        }

        private fun creep(elapsedMs: Float, expected: Float): Float =
            elapsedMs / (elapsedMs + expected)

        private const val TIMED_FILL = 0.95f

        private fun shareOf(step: Step): Float = step.expectedMs / TOTAL_MS

        private fun floorOf(step: Step): Float =
            STEPS.take(step.ordinal).sumOf { it.expectedMs } / TOTAL_MS
    }
}
