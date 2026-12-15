package com.th3web.lean.ui

import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.th3web.lean.LeanApp
import com.th3web.lean.core.CoreManager
import com.th3web.lean.core.OutboundGroupState
import com.th3web.lean.core.TrafficStats
import com.th3web.lean.core.ServerPing
import com.th3web.lean.core.VpnState
import com.th3web.lean.data.StoreData
import com.th3web.lean.data.AutoPick
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.Subscription
import com.th3web.lean.data.net.ConnectionChecker
import com.th3web.lean.data.net.PingState
import com.th3web.lean.data.net.runPingBurst
import com.th3web.lean.data.resolveProfileSelection

sealed interface ConnCheckState {
    data object Idle : ConnCheckState
    data object Checking : ConnCheckState
    data class Ok(val ms: Int) : ConnCheckState
    data object Stressing : ConnCheckState
    data class Survived(val ms: Int, val kbps: Int) : ConnCheckState
    data class Torn(val kb: Int) : ConnCheckState
    data object Timeout : ConnCheckState
    data object Offline : ConnCheckState
    data object Unverified : ConnCheckState
}

@Immutable
data class QuickGroup(
    val id: String,
    val name: String,
    val servers: List<Profile>,
    val subscription: Subscription? = null,
)

class HomeViewModel : ViewModel() {
    companion object {
        const val MANUAL_GROUP_ID = "__manual__"

        const val FAVORITES_GROUP_ID = "__favorites__"

        private const val CONN_CHECK_TIMEOUT_MS = 5_000
    }

    private val app = LeanApp.instance

    val state: StateFlow<VpnState> = CoreManager.state
    val traffic: StateFlow<TrafficStats> = CoreManager.traffic

    val autoStatus: StateFlow<String?> =
        combine(CoreManager.groups, app.profiles.state) { groups, store ->
            formatAutoGroup(groups, store.profiles)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val profiles: StateFlow<List<Profile>> =
        app.profiles.state.map { it.profiles }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val autoPick: StateFlow<String?> =
        combine(state, CoreManager.groups, app.profiles.state) { vpnState, groups, store ->
            formatAutoLabel(vpnState, groups, store.profiles)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val selectedId: StateFlow<String?> =
        combine(app.profiles.state, app.settings.flow) { store, settings ->
            resolveProfileSelection(settings.selectedProfileId, store.profiles)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val selected: StateFlow<Profile?> =
        combine(app.profiles.state, selectedId) { store, id ->
            store.profiles.find { it.id == id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val selectedAutoPick: StateFlow<String?> =
        combine(state, selected, CoreManager.groups, app.profiles.state) { vpnState, sel, groups, store ->
            formatSelectedAutoLabel(vpnState, sel, groups, store.profiles)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val quickGroups: StateFlow<List<QuickGroup>> =
        combine(app.profiles.state, selectedId) { store, sel ->
            buildQuickGroups(store, sel)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _connCheck = MutableStateFlow<ConnCheckState>(ConnCheckState.Idle)

    val connCheck: StateFlow<ConnCheckState> = _connCheck.asStateFlow()

    private val _pinging = MutableStateFlow(false)

    val pinging: StateFlow<Boolean> = _pinging.asStateFlow()

    private var pingJob: Job? = null

    private fun reportSubstitutions() {
        val count = PingState.substituted.value
        if (count <= 0) return
        CoreManager.appendLog(
            tr("HTTP-проверка недоступна для %d серверов. Работа этих узлов не подтверждена.")
                .format(count),
        )
    }

    fun cancelPing() {
        pingJob?.cancel()
        pingJob = null
        PingState.clear()
    }

    private var connCheckJob: Job? = null
    private data class ConnectionRoute(
        val vpnState: VpnState,
        val selectedId: String?,
        val selectors: List<Pair<String, String>>,
        val pingUrl: String,
    )
    private var connCheckRoute: ConnectionRoute? = null

    private fun connectionRoute() = ConnectionRoute(
        CoreManager.state.value,
        app.settings.state.value.selectedProfileId,
        CoreManager.groups.value.map { it.tag to it.selected },
        app.settings.state.value.pingUrl,
    )

    init {
        viewModelScope.launch {
            combine(state, app.settings.flow, CoreManager.groups) { _, _, _ -> Unit }
                .collect {
                    if (connCheckRoute?.let { it != connectionRoute() } == true) {
                        connCheckJob?.cancel()
                        connCheckRoute = null
                        _connCheck.value = ConnCheckState.Idle
                    }
                }
        }
    }

    fun select(id: String) {
        viewModelScope.launch {
            app.settings.setSelectedProfile(id)
            if (CoreManager.isActive) {
                CoreManager.connect(app, id)
            }
        }
    }

    private suspend fun pingBatch(targets: List<Profile>, settings: com.th3web.lean.data.Settings, manual: Boolean) {
        val (autoTargets, leafTargets) = targets.partition { it.outbound is Outbound.Auto }
        val measuredByOutbound = java.util.concurrent.ConcurrentHashMap<Outbound, Int>()
        if (leafTargets.isNotEmpty()) {
            val byId = leafTargets.associateBy { it.id }
            runPingBurst(
                ids = leafTargets.map { it.id },
                measure = { id ->
                    val outbound = byId.getValue(id).outbound
                    PingState.probing(id) {
                        ServerPing.measure(app, outbound, settings, id = id, manual = manual).also { ms ->
                            if (ms != com.th3web.lean.data.net.Pinger.NOT_MEASURED) {
                                measuredByOutbound[outbound] = ms
                            }
                        }
                    }
                },
                publish = { app.profiles.updateLatencies(it) },
            )
        }
        if (autoTargets.isNotEmpty()) {
            val byId = autoTargets.associateBy { it.id }
            runPingBurst(
                ids = autoTargets.map { it.id },
                measure = { id ->
                    val outbound = byId.getValue(id).outbound
                    PingState.probing(id) {
                        ServerPing.measure(
                            app,
                            outbound,
                            settings,
                            id = id,
                            manual = manual,
                            knownByOutbound = measuredByOutbound,
                        )
                    }
                },
                publish = { app.profiles.updateLatencies(it) },
            )
        }
    }

    fun pingMissing() {
        if (_pinging.value) return
        if (ServerPing.unavailableReason(app, app.settings.state.value.pingProtocol) != null) return
        pingJob = viewModelScope.launch {
            _pinging.value = true
            PingState.beginSweep()
            try {
                val s = app.settings.flow.first()
                val targets = app.profiles.state.value.profiles
                    .filter { it.latencyMs == null && !it.excludedFromTest }
                if (targets.isEmpty()) return@launch
                pingBatch(targets, s, manual = false)
                app.profiles.persistLatencies()
            } finally {
                _pinging.value = false
                PingState.clear()
                reportSubstitutions()
            }
        }
    }

    fun pingAll() {
        if (_pinging.value) return
        if (refuseWithoutDirectPath()) return
        pingJob = viewModelScope.launch {
            _pinging.value = true
            PingState.beginSweep()
            try {
                val s = app.settings.flow.first()
                val targets = app.profiles.state.value.profiles.filterNot { it.excludedFromTest }
                if (targets.isEmpty()) return@launch
                pingBatch(targets, s, manual = true)
                app.profiles.persistLatencies()
            } finally {
                _pinging.value = false
                PingState.clear()
                reportSubstitutions()
            }
        }
    }

    fun pingGroup(servers: List<Profile>) {
        if (_pinging.value) return
        if (refuseWithoutDirectPath()) return
        pingJob = viewModelScope.launch {
            _pinging.value = true
            PingState.beginSweep()
            try {
                val s = app.settings.flow.first()
                val targets = servers.filterNot { it.excludedFromTest }
                if (targets.isEmpty()) return@launch
                pingBatch(targets, s, manual = true)
                app.profiles.persistLatencies()
            } finally {
                _pinging.value = false
                PingState.clear()
                reportSubstitutions()
            }
        }
    }

    fun pingOne(profile: Profile) {
        if (refuseWithoutDirectPath()) return
        viewModelScope.launch {
            val s = app.settings.flow.first()
            app.profiles.updateLatency(
                profile.id,
                ServerPing.measure(app, profile.outbound, s, id = profile.id, manual = true),
            )
        }
    }

    private fun refuseWithoutDirectPath(): Boolean {
        val reason = ServerPing.unavailableReason(app, app.settings.state.value.pingProtocol) ?: return false
        Toast.makeText(app, reason, Toast.LENGTH_SHORT).show()
        return true
    }

    fun checkConnection() {
        connCheckJob?.cancel()
        val route = connectionRoute()
        connCheckRoute = route
        connCheckJob = viewModelScope.launch {
            if (route.vpnState == VpnState.Connecting || route.vpnState == VpnState.Stopping) {
                _connCheck.value = ConnCheckState.Unverified
                delay(5_000)
                _connCheck.value = ConnCheckState.Idle
                return@launch
            }
            _connCheck.value = ConnCheckState.Checking
            val s = app.settings.flow.first()
            if (route != connectionRoute()) return@launch
            val connection = if (route.vpnState is VpnState.Connected) {
                CoreManager.tunnelConnectionFactory(app)
            } else {
                { url: java.net.URL -> url.openConnection() as java.net.HttpURLConnection }
            }
            val result = ConnectionChecker.checkAny(s.pingUrl, CONN_CHECK_TIMEOUT_MS, connection)
            if (route != connectionRoute()) {
                _connCheck.value = ConnCheckState.Idle
                return@launch
            }
            when (result) {
                is ConnectionChecker.CheckResult.Timeout -> _connCheck.value = ConnCheckState.Timeout
                is ConnectionChecker.CheckResult.NoInternet -> _connCheck.value = ConnCheckState.Offline
                is ConnectionChecker.CheckResult.Ok -> {
                    _connCheck.value = ConnCheckState.Stressing
                    val sustained = ConnectionChecker.sustainedCheck(openConnection = connection)
                    if (route != connectionRoute()) {
                        _connCheck.value = ConnCheckState.Idle
                        return@launch
                    }
                    _connCheck.value = when (val sust = sustained) {
                        is ConnectionChecker.SustainedResult.Survived ->
                            ConnCheckState.Survived(result.ms, sust.kbps)
                        is ConnectionChecker.SustainedResult.Torn ->
                            ConnCheckState.Torn(sust.bytes / 1024)
                        ConnectionChecker.SustainedResult.Failed -> ConnCheckState.Ok(result.ms)
                    }
                }
            }
            delay(5_000)
            _connCheck.value = ConnCheckState.Idle
        }
    }
}

private val QuickFastestFirst =
    compareBy<Profile> { it.latencyMs == null || it.latencyMs < 0 }
        .thenBy { it.latencyMs ?: Int.MAX_VALUE }

@VisibleForTesting
internal fun buildQuickGroups(store: StoreData, selectedId: String?): List<QuickGroup> {
    if (store.profiles.isEmpty()) return emptyList()
    val bySub = store.profiles.groupBy { it.subscriptionId }
    val groups = buildList {
        store.subscriptions.forEach { sub ->
            val servers = bySub[sub.id].orEmpty()
            if (servers.isNotEmpty()) {
                add(QuickGroup(id = sub.id, name = sub.displayName, servers = servers.sortedWith(QuickFastestFirst), subscription = sub))
            }
        }
        bySub[null]?.takeIf { it.isNotEmpty() }?.let { manual ->
            add(QuickGroup(id = HomeViewModel.MANUAL_GROUP_ID, name = "", servers = manual.sortedWith(QuickFastestFirst)))
        }
    }
    val bestMs = groups.associate { g ->
        g.id to g.servers.first().latencyMs?.takeIf { it >= 0 }
    }
    val sorted = groups.sortedWith(
        compareByDescending<QuickGroup> { g -> selectedId != null && g.servers.any { it.id == selectedId } }
            .thenBy { bestMs[it.id] == null }
            .thenBy { bestMs[it.id] ?: Int.MAX_VALUE },
    )
    val favorites = store.profiles.filter { it.favorite }
    if (favorites.isEmpty()) return sorted
    return buildList {
        add(
            QuickGroup(
                id = HomeViewModel.FAVORITES_GROUP_ID,
                name = "",
                servers = favorites.sortedWith(QuickFastestFirst),
            ),
        )
        addAll(sorted)
    }
}

internal fun formatAutoGroup(
    groups: List<OutboundGroupState>,
    profiles: List<Profile>,
): String? {
    val auto = groups.firstOrNull { it.tag == "auto" } ?: return null
    val sel = auto.selected
    val id = sel.removePrefix("node-")
    val node = auto.items.firstOrNull { it.tag == sel }
    val name = profiles.firstOrNull { it.id == id }?.name
        ?: node?.name?.takeIf { it.isNotBlank() }
        ?: return null
    val ms = node?.delayMs?.takeIf { it >= 0 }
    val base = if (ms != null) "$name · ${tr("%d мс").format(ms)}" else name
    return if (auto.confirmed) base else tr("≈ %s").format(base)
}

@VisibleForTesting
internal fun formatAutoLabel(
    vpnState: VpnState,
    groups: List<OutboundGroupState>,
    profiles: List<Profile>,
): String? {
    if (vpnState is VpnState.Connected) {
        formatAutoGroup(groups, profiles)?.let { return it }
    }
    val predicted = AutoPick.predicted(profiles) ?: return null
    if (!AutoPick.hasMeasuredLatency(predicted)) return null
    return tr("≈ %s").format(predicted.name)
}

@VisibleForTesting
internal fun formatSelectedAutoLabel(
    vpnState: VpnState,
    selected: Profile?,
    groups: List<OutboundGroupState>,
    profiles: List<Profile>,
): String? {
    if (selected == null || selected.outbound !is Outbound.Auto) return null
    if (vpnState is VpnState.Connected && vpnState.profileId == selected.id) {
        formatAutoGroup(groups, profiles)?.let { return it }
    }
    val predicted = AutoPick.predictedFor(selected, profiles) ?: return null
    if (!AutoPick.hasMeasuredLatency(predicted)) return null
    return tr("≈ %s").format(predicted.name)
}
