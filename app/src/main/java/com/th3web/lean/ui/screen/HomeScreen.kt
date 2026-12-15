package com.th3web.lean.ui.screen

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.th3web.lean.LeanApp
import com.th3web.lean.R
import com.th3web.lean.core.CoreManager
import com.th3web.lean.core.LeanForeground
import com.th3web.lean.core.TrafficStats
import com.th3web.lean.core.VpnState
import com.th3web.lean.data.PerAppMode
import com.th3web.lean.data.SubscriptionDiff
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.parse.ShareLinks
import com.th3web.lean.ui.ConnCheckState
import com.th3web.lean.ui.HomeViewModel
import com.th3web.lean.ui.components.rememberLeanClipboard
import com.th3web.lean.ui.formatBytes
import com.th3web.lean.ui.openUrl
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.RectangleShape
import com.th3web.lean.ui.theme.leanGlass
import com.th3web.lean.core.NetworkRule
import com.th3web.lean.data.net.LoadCheck
import com.th3web.lean.data.net.PhysicalNetwork
import com.th3web.lean.data.net.PingState
import com.th3web.lean.ui.tr
import com.th3web.lean.ui.components.BackgroundWorkCard
import com.th3web.lean.ui.components.LeanBadge
import com.th3web.lean.ui.components.LeanDivider
import com.th3web.lean.ui.components.PingGlyph
import com.th3web.lean.ui.components.SubscriptionCard
import com.th3web.lean.ui.components.SubscriptionDiffSheet
import com.th3web.lean.ui.components.SubscriptionHwidHint
import com.th3web.lean.ui.components.SubscriptionServerRow
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.icons.LeanIconImage
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.leanBackground
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanMetrics
import com.th3web.lean.ui.theme.LeanMotion
import com.th3web.lean.ui.theme.LeanOptions
import com.th3web.lean.ui.theme.LeanType
import com.th3web.lean.ui.theme.depthShadow
import com.th3web.lean.ui.theme.motionAllowed
import com.th3web.lean.ui.theme.rememberTapHaptic
import com.th3web.lean.ui.theme.systemAnimatorsEnabled

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSpeedTest: () -> Unit = {},
    onOpenServices: () -> Unit = {},
    onOpenPerApp: () -> Unit = {},
    vm: HomeViewModel = viewModel(),
) {
    val app = LeanApp.instance
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selectedId by vm.selectedId.collectAsStateWithLifecycle()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val autoPick by vm.autoPick.collectAsStateWithLifecycle()
    val selectedAutoPick by vm.selectedAutoPick.collectAsStateWithLifecycle()
    val connCheck by vm.connCheck.collectAsStateWithLifecycle()
    val quickGroups by vm.quickGroups.collectAsStateWithLifecycle()
    val pinging by vm.pinging.collectAsStateWithLifecycle()
    val pingingIds by PingState.inFlight.collectAsStateWithLifecycle()
    val loadResults by LoadCheck.results.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val settings by app.settings.state.collectAsStateWithLifecycle()

    var expandedGroupIds by rememberSaveable(
        stateSaver = listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() },
        ),
    ) { mutableStateOf(emptySet()) }
    fun isGroupExpanded(id: String) = id in expandedGroupIds
    fun toggleGroup(id: String) {
        expandedGroupIds = if (id in expandedGroupIds) expandedGroupIds - id else expandedGroupIds + id
    }
    val refreshingSubs = remember { mutableStateMapOf<String, Boolean>() }
    var subscriptionDiff by remember { mutableStateOf<SubscriptionDiff?>(null) }

    val clipboard = rememberLeanClipboard()
    val context = LocalContext.current
    fun copyLink(p: Profile) {
        ShareLinks.toShareLink(p)?.let { clipboard.copy(it) }
    }
    val isAuto = selectedId == CoreManager.AUTO_PROFILE_ID
    val canConnect = (isAuto && profiles.isNotEmpty()) || selected != null
    val active = state is VpnState.Connected || state is VpnState.Connecting

    val quickPeek = LeanOptions.quickPeek
    val showQuickPick = LeanOptions.showQuickPickBlock && quickPeek > 0
    val showGroupChrome = LeanOptions.showSubscriptionBlock

    val splitTunnelOn = settings.perAppMode != PerAppMode.OFF
    fun toggleSplitTunnel() {
        if (!splitTunnelOn && settings.perAppPackages.isEmpty()) {
            onOpenPerApp()
            return
        }
        val next = if (splitTunnelOn) PerAppMode.OFF else settings.perAppResume
        scope.launch {
            app.settings.setPerAppModeRemembering(next)
            val live = state
            if (CoreManager.isActive && live is VpnState.Connected) {
                CoreManager.connect(context, live.profileId, restart = true)
            }
            Toast.makeText(
                context,
                when (next) {
                    PerAppMode.OFF -> tr("Раздельный туннель выключен")
                    PerAppMode.INCLUDE -> tr("Только выбранные приложения — через VPN")
                    PerAppMode.EXCLUDE -> tr("Выбранные приложения — мимо VPN")
                },
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val listState = rememberLazyListState()
    val heroScrolledAway by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > HeroHiddenThresholdPx
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().leanBackground(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.mipmap.ic_launcher_fg),
                            contentDescription = null,
                            modifier = Modifier.size(30.dp),
                            colorFilter = if (LeanColors.light) ColorFilter.tint(LeanColors.TextPrimary) else null,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Lean", style = LeanType.appTitle)
                    }
                },
                actions = {
                    SplitTunnelAction(
                        on = splitTunnelOn,
                        onToggle = { toggleSplitTunnel() },
                        onOpenList = onOpenPerApp,
                    )
                    IconButton(onClick = onOpenSpeedTest) {
                        LeanIconImage(LeanIcon.Speed, tint = LeanColors.TextSecondary, modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = onOpenServers) {
                        LeanIconImage(LeanIcon.Servers, tint = LeanColors.TextSecondary, modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = onOpenSettings) {
                        LeanIconImage(LeanIcon.Gear, tint = LeanColors.TextSecondary, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = LeanColors.Surface,
                    titleContentColor = LeanColors.TextPrimary,
                    navigationIconContentColor = LeanColors.TextPrimary,
                    actionIconContentColor = LeanColors.TextSecondary,
                ),
            )
        },
    ) { padding ->
      Box(Modifier.fillMaxSize().padding(padding)) {
        LazyColumn(
            state = listState,
            overscrollEffect = null,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 8.dp,
                bottom = 8.dp + if (LeanOptions.heroFloating) FloatingConnectReserve else 0.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item(key = "hwid-hint", contentType = "hint") { SubscriptionHwidHint() }
            item {
                Spacer(Modifier.height(8.dp))
                ConnectButton(
                    state = state,
                    enabled = (active || canConnect) && state !is VpnState.Stopping,
                    onToggle = {
                        when (state) {
                            is VpnState.Connected, is VpnState.Connecting -> onDisconnect()
                            is VpnState.Stopping -> {}
                            else -> {
                                val id = NetworkRule.onConnect(
                                    app.settings.state.value,
                                    PhysicalNetwork.kindOf(context, PhysicalNetwork.find(context)),
                                    fallback = if (isAuto) CoreManager.AUTO_PROFILE_ID else selected?.id,
                                )
                                id?.let { onConnect(it) }
                            }
                        }
                    },
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    statusLabel(state),
                    color = statusColor(state),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (isAuto && (autoPick != null || state is VpnState.Connected)) {
                    Spacer(Modifier.height(8.dp))
                    CurrentServerLabel(isAuto = true, autoStatus = autoPick, selectedName = null, proto = null)
                } else if (!isAuto && selected?.outbound is Outbound.Auto && state !is VpnState.Connected && selectedAutoPick != null) {
                    Spacer(Modifier.height(8.dp))
                    CurrentServerLabel(
                        isAuto = false,
                        autoStatus = null,
                        selectedName = selected?.name,
                        proto = null,
                    )
                    AutoActiveServerLine(selectedAutoPick)
                }
                if (state is VpnState.Connected) {
                    if (!isAuto) {
                        Spacer(Modifier.height(8.dp))
                        val isSubAuto = selected?.outbound is Outbound.Auto
                        CurrentServerLabel(
                            isAuto = false,
                            autoStatus = null,
                            selectedName = selected?.name,
                            proto = if (isSubAuto) null else selected?.outbound?.protocol,
                        )
                        if (isSubAuto) AutoActiveServerLine(selectedAutoPick)
                    }
                    UptimeLine()
                    if (LeanOptions.trafficRow != "hidden") {
                        Spacer(Modifier.height(12.dp))
                        TrafficRow(vm.traffic)
                        if (LeanOptions.trafficRow == "large") {
                            Spacer(Modifier.height(10.dp))
                            ThroughputGraph(vm.traffic)
                        }
                    }
                    if (LeanOptions.showConnectionTestBlock) {
                        Spacer(Modifier.height(14.dp))
                        ConnectionCheckButton(connCheck) { vm.checkConnection() }
                        Spacer(Modifier.height(8.dp))
                        ServiceCheckRow(onClick = onOpenServices)
                    }
                }
                Spacer(Modifier.height(22.dp))
            }

            if (profiles.isNotEmpty()) {
                item(key = "auto-pill", contentType = "auto-pill") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AutoPill(
                            selected = isAuto,
                            onClick = { vm.select(CoreManager.AUTO_PROFILE_ID) },
                        )
                        PingAllPill(
                            running = pinging,
                            onClick = { if (pinging) vm.cancelPing() else vm.pingAll() },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            item(key = "background-work", contentType = "background-work") {
                BackgroundWorkCard(Modifier.padding(bottom = 12.dp))
            }

            if (profiles.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 22.dp), contentAlignment = Alignment.Center) {
                        Text(
                            tr("Серверов пока нет — добавьте на экране «Серверы»."),
                            color = LeanColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else if (showQuickPick) {
                quickGroups.forEach { group ->
                    val sub = group.subscription
                    val canExpand = group.servers.size > quickPeek
                    val groupExpanded = !canExpand || isGroupExpanded(group.id)
                    val visibleServers =
                        if (groupExpanded) group.servers else peekServers(group.servers, selectedId, quickPeek)
                    if (showGroupChrome) {
                        item(key = "qp-header-${group.id}", contentType = "qp-header") {
                            if (sub != null) {
                                SubscriptionCard(
                                    name = sub.displayName,
                                    meta = sub.description.ifBlank { tr("%d серверов").format(group.servers.size) },
                                    expanded = groupExpanded,
                                    onToggleExpanded = { toggleGroup(group.id) },
                                    active = false,
                                    isEmpty = false,
                                    announce = if (settings.subscriptionNotes) sub.announce else "",
                                    refreshing = refreshingSubs[sub.id] == true,
                                    onRefresh = {
                                        scope.launch {
                                            refreshingSubs[sub.id] = true
                                            val result = try {
                                                app.profiles.updateSubscriptionWithDiff(sub.id)
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                Result.failure(e)
                                            } finally {
                                                refreshingSubs[sub.id] = false
                                            }
                                            result.onSuccess { diff ->
                                                subscriptionDiff = diff
                                            }.onFailure {
                                                Toast.makeText(
                                                    context,
                                                    tr("Не удалось обновить подписку"),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                            refreshedProfilesForPing(
                                                refreshSucceeded = result.isSuccess,
                                                pingOnUpdate = app.settings.state.value.pingOnUpdate,
                                                subscriptionId = sub.id,
                                                profiles = app.profiles.state.value.profiles,
                                            ).takeIf { it.isNotEmpty() }?.let(vm::pingGroup)
                                        }
                                    },
                                    usedBytes = sub.usedBytes,
                                    totalBytes = sub.totalBytes,
                                    expireEpochSec = sub.expireEpochSec,
                                    onPing = { vm.pingGroup(group.servers) },
                                    pinging = pinging,
                                    expandable = canExpand,
                                    attachedBelow = true,
                                )
                            } else {
                                val isFavorites = group.id == HomeViewModel.FAVORITES_GROUP_ID
                                ManualGroupCard(
                                    name = if (isFavorites) tr("Избранное") else tr("Свои серверы"),
                                    meta = tr("%d серверов").format(group.servers.size),
                                    expanded = groupExpanded,
                                    expandable = canExpand,
                                    onToggleExpanded = { toggleGroup(group.id) },
                                    onPing = { vm.pingGroup(group.servers) },
                                    pingEnabled = !pinging,
                                )
                            }
                        }
                    }
                    items(
                        visibleServers,
                        key = { "${group.id}/${it.id}" },
                        contentType = { "qp-server" },
                    ) { p ->
                        SubscriptionServerRow(
                            probing = p.id in pingingIds,
                            profile = p,
                            selected = p.id == selectedId,
                            onSelect = { vm.select(p.id) },
                            onPing = { vm.pingOne(p) },
                            onCopyLink = { copyLink(p) },
                            onToggleFavorite = { scope.launch { app.profiles.toggleFavorite(p.id) } },
                            onToggleExcludeFromTest = { scope.launch { app.profiles.setExcludedFromTest(p.id, !p.excludedFromTest) } },
                            load = loadResults[p.id],
                        )
                    }
                    if (canExpand) {
                        item(key = "qp-more-${group.id}", contentType = "qp-more") {
                            ShowAllToggleRow(
                                expanded = groupExpanded,
                                total = group.servers.size,
                                onToggle = { toggleGroup(group.id) },
                            )
                        }
                    }
                    item(key = "qp-gap-${group.id}", contentType = "qp-gap") {
                        if (showGroupChrome) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(14.dp)
                                    .leanGlass(LeanCorner.CardBottom, MaterialTheme.colorScheme.surfaceContainer),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }

            item {
                Spacer(Modifier.height(2.dp))
                AllServersRow(onClick = onOpenServers)
                Spacer(Modifier.height(16.dp))
            }
        }

        if (LeanOptions.heroFloating) {
            FloatingConnectButton(
                visible = heroScrolledAway,
                state = state,
                enabled = (active || canConnect) && state !is VpnState.Stopping,
                onToggle = {
                    when (state) {
                        is VpnState.Connected, is VpnState.Connecting -> onDisconnect()
                        is VpnState.Stopping -> {}
                        else -> {
                            val id = NetworkRule.onConnect(
                                app.settings.state.value,
                                PhysicalNetwork.kindOf(context, PhysicalNetwork.find(context)),
                                fallback = if (isAuto) CoreManager.AUTO_PROFILE_ID else selected?.id,
                            )
                            id?.let { onConnect(it) }
                        }
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
      }
    }

    subscriptionDiff?.let { diff ->
        SubscriptionDiffSheet(
            diff = diff,
            onDismiss = { subscriptionDiff = null },
            onPingAdded = if (diff.added.isNotEmpty()) {
                {
                    val addedIds = diff.addedIds
                    val targets = app.profiles.state.value.profiles.filter { it.id in addedIds }
                    if (targets.isNotEmpty()) vm.pingGroup(targets)
                }
            } else {
                null
            },
        )
    }
}

@Composable
private fun ServiceCheckRow(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = LeanMotion.tween(140),
        label = "services-press",
    )
    Surface(
        color = Color.Transparent,
        shape = LeanCorner.Row,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = press; scaleY = press }
            .clip(LeanCorner.Row)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tr("Что работает сейчас"),
                style = LeanType.meta,
                color = LeanColors.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            Text("›", style = LeanType.rowTitle, color = LeanColors.TextTertiary)
        }
    }
}

@Composable
private fun ConnectionCheckButton(check: ConnCheckState, onCheck: () -> Unit) {
    val label = when (check) {
        is ConnCheckState.Idle -> tr("Проверить соединение")
        is ConnCheckState.Checking -> tr("Проверка…")
        is ConnCheckState.Stressing -> tr("Нагрузка >16 КБ…")
        is ConnCheckState.Ok -> tr("%d мс").format(check.ms)
        is ConnCheckState.Survived -> tr("%d мс · держит %d КБ/с").format(check.ms, check.kbps)
        is ConnCheckState.Torn -> tr("рвётся после %d КБ").format(check.kb)
        is ConnCheckState.Timeout -> tr("Таймаут")
        is ConnCheckState.Offline -> tr("Нет интернета")
        is ConnCheckState.Unverified -> tr("Передача не проверена")
    }
    val tint = when (check) {
        is ConnCheckState.Ok, is ConnCheckState.Survived -> LeanColors.Connected
        is ConnCheckState.Torn, is ConnCheckState.Timeout, is ConnCheckState.Offline,
        is ConnCheckState.Unverified -> MaterialTheme.colorScheme.error
        is ConnCheckState.Checking, is ConnCheckState.Stressing -> LeanColors.TextSecondary
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    FilledTonalButton(
        onClick = onCheck,
        enabled = check !is ConnCheckState.Checking && check !is ConnCheckState.Stressing,
        shape = MaterialTheme.shapes.small,
    ) {
        LeanIconImage(LeanIcon.Pulse, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, color = tint)
    }
}

@Composable
private fun ManualGroupCard(
    name: String,
    meta: String,
    expanded: Boolean,
    expandable: Boolean,
    onToggleExpanded: () -> Unit,
    onPing: () -> Unit,
    pingEnabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val chevRot by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = LeanMotion.tween(220, FastOutSlowInEasing),
        label = "manualChev",
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .depthShadow(LeanCorner.Card)
            .leanGlass(LeanCorner.CardTop, scheme.surfaceContainer),
        shape = LeanCorner.CardTop,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (expandable) Modifier.clickable { onToggleExpanded() } else Modifier)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LeanBadge(LeanIcon.Servers, tint = LeanColors.Accent)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    color = LeanColors.TextPrimary,
                    style = LeanType.cardName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(meta, color = LeanColors.TextSecondary, style = LeanType.meta, maxLines = 1)
            }
            IconButton(onClick = onPing, enabled = pingEnabled) {
                PingGlyph(active = !pingEnabled)
            }
            if (expandable) {
                Spacer(Modifier.width(4.dp))
                LeanIconImage(
                    LeanIcon.Chev,
                    tint = LeanColors.TextTertiary,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(chevRot),
                )
            }
        }
    }
}

@Composable
private fun ShowAllToggleRow(expanded: Boolean, total: Int, onToggle: () -> Unit) {
    Column(Modifier.fillMaxWidth().leanGlass(RectangleShape, MaterialTheme.colorScheme.surfaceContainer)) {
        LeanDivider()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (expanded) tr("Свернуть") else tr("Показать все (%d)").format(total),
                color = LeanColors.Accent,
                style = LeanType.meta,
            )
        }
    }
}

@Composable
private fun AllServersRow(onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(vertical = 13.dp),
    ) {
        LeanIconImage(LeanIcon.Servers, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(tr("Все серверы"))
    }
}

@Composable
private fun AutoPill(selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val fill = if (selected) scheme.secondaryContainer else LeanColors.SurfaceVariant
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(
            1.dp,
            if (selected) scheme.primary.copy(alpha = 0.40f) else scheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .leanGlass(CircleShape, fill)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LeanIconImage(
                LeanIcon.Speed,
                tint = if (selected) LeanColors.Accent else LeanColors.TextSecondary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                tr("Авто · быстрейший"),
                color = if (selected) scheme.onSecondaryContainer else LeanColors.TextSecondary,
                style = LeanType.chip,
            )
            if (selected) {
                Spacer(Modifier.width(6.dp))
                LeanIconImage(LeanIcon.Check, tint = LeanColors.Accent, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun PingAllPill(running: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(
            modifier = Modifier
                .leanGlass(CircleShape, LeanColors.SurfaceVariant)
                .padding(7.dp),
            contentAlignment = Alignment.Center,
        ) {
            PingGlyph(active = running, size = 16.dp)
        }
    }
}

@Immutable
private data class ConnectHeroStyle(
    val icon: LeanIcon,
    val frame: Dp = 252.dp,
    val ring: Dp = 224.dp,
    val disc: Dp = 204.dp,
    val glyph: Dp = 78.dp,
    val strokeIdle: Dp = 1.5.dp,
    val strokeActive: Dp = 2.dp,
    val strokeSweep: Dp = 3.dp,
    val ringGap: Dp = 0.dp,
    val filled: Boolean = true,
)

private fun connectHeroStyle(style: String, glyph: String, scale: Float): ConnectHeroStyle {
    val icon = when (glyph) {
        "shield" -> LeanIcon.Shield
        "globe" -> LeanIcon.Globe
        "pulse" -> LeanIcon.Pulse
        else -> LeanIcon.Power
    }
    val shipping = ConnectHeroStyle(icon = icon)
    val base = when (style) {
        "disc" -> shipping.copy(disc = 216.dp, glyph = 84.dp, strokeIdle = 0.dp)
        "pulse" -> shipping.copy(ring = 232.dp, disc = 196.dp, glyph = 76.dp, ringGap = 12.dp)
        "minimal" -> shipping.copy(
            frame = 236.dp,
            ring = 216.dp,
            disc = 216.dp,
            glyph = 92.dp,
            strokeIdle = 1.dp,
            strokeActive = 1.dp,
            strokeSweep = 2.dp,
            filled = false,
        )
        else -> shipping
    }
    if (scale == 1f) return base
    return base.copy(
        frame = base.frame * scale,
        ring = base.ring * scale,
        disc = base.disc * scale,
        glyph = base.glyph * scale,
        ringGap = base.ringGap * scale,
    )
}

@Composable
private fun ConnectButton(state: VpnState, enabled: Boolean, onToggle: () -> Unit) {
    val on = state is VpnState.Connected
    val connecting = state is VpnState.Connecting || state is VpnState.Stopping
    val error = state is VpnState.Error
    val animate = motionAllowed()
    val motion = connectHeroMotion(state, animate)
    val style = connectHeroStyle(LeanOptions.heroStyle, LeanOptions.heroGlyph, LeanMetrics.heroScale)
    val haptic = rememberTapHaptic()

    val colorSpec: FiniteAnimationSpec<Color> =
        if (animate && LeanOptions.colorCrossfade) LeanMotion.tween(300) else snap()

    val container by animateColorAsState(
        targetValue = if (on) MaterialTheme.colorScheme.primaryContainer else LeanColors.SurfaceVariant,
        animationSpec = colorSpec,
        label = "connectContainer",
    )
    val ringColor by animateColorAsState(
        targetValue = when {
            error -> LeanColors.Error
            on -> LeanColors.Accent
            else -> LeanColors.Outline
        },
        animationSpec = colorSpec,
        label = "connectRing",
    )
    val glyph by animateColorAsState(
        targetValue = when {
            on -> MaterialTheme.colorScheme.onPrimaryContainer
            connecting -> LeanColors.AccentDim
            error -> LeanColors.Error
            else -> LeanColors.TextSecondary
        },
        animationSpec = colorSpec,
        label = "connectGlyph",
    )

    val sweepAngle = if (motion == ConnectHeroMotion.Connecting) {
        connectingSweepAngle()
    } else {
        0f
    }
    val breath = if (motion == ConnectHeroMotion.Connected && LeanOptions.heroBreath) {
        connectedBreathAlpha()
    } else {
        1f
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = LeanMotion.spring(),
        label = "connectScale",
    )

    Box(Modifier.size(style.frame), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(style.ring)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .drawBehind {
                    if (connecting) {
                        val stroke = style.strokeSweep.toPx()
                        drawArc(
                            color = LeanColors.Accent,
                            startAngle = sweepAngle,
                            sweepAngle = 100f,
                            useCenter = false,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    } else {
                        val stroke = (if (on || error) style.strokeActive else style.strokeIdle).toPx()
                        if (stroke > 0f) {
                            val alpha = if (on) breath else 1f
                            val ink = ringColor.copy(alpha = ringColor.alpha * alpha)
                            val radius = (size.minDimension - stroke) / 2f
                            drawCircle(color = ink, radius = radius, style = Stroke(width = stroke))
                            val gap = style.ringGap.toPx()
                            if (gap > 0f) {
                                drawCircle(
                                    color = ink.copy(alpha = ink.alpha * 0.5f),
                                    radius = radius - gap,
                                    style = Stroke(width = stroke),
                                )
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                onClick = {
                    haptic()
                    onToggle()
                },
                enabled = enabled,
                shape = CircleShape,
                color = Color.Transparent,
                interactionSource = interaction,
                modifier = Modifier
                    .size(style.disc)
                    .leanGlass(CircleShape, if (style.filled) container else Color.Transparent),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    LeanIconImage(style.icon, tint = glyph, modifier = Modifier.size(style.glyph))
                }
            }
        }
    }
}

@Composable
private fun connectingSweepAngle(): Float {
    val transition = rememberInfiniteTransition(label = "connectSweep")
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = LeanMotion.loop(1200, LinearEasing),
        label = "sweep",
    )
    return sweepAngle
}

@Composable
private fun connectedBreathAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "connectedBreath")
    val breath by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = LeanMotion.loop(2400, EaseInOutSine, RepeatMode.Reverse),
        label = "breath",
    )
    return breath
}

internal fun systemAnimationsEnabled(context: android.content.Context): Boolean =
    systemAnimatorsEnabled(context)

@Composable
private fun CurrentServerLabel(
    isAuto: Boolean,
    autoStatus: String?,
    selectedName: String?,
    proto: String?,
) {
    if (LeanOptions.currentServerLabel == "hidden") return
    val name = if (isAuto) autoStatus ?: tr("Авто · быстрейший") else selectedName
    if (name.isNullOrBlank()) return
    val text = if (!isAuto && LeanOptions.currentServerLabel == "name_proto" && !proto.isNullOrBlank()) {
        "$name · $proto"
    } else {
        name
    }
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        color = LeanColors.TextPrimary,
        style = LeanType.cardName,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun AutoActiveServerLine(activeNode: String?) {
    if (LeanOptions.currentServerLabel == "hidden" || activeNode.isNullOrBlank()) return
    Spacer(Modifier.height(4.dp))
    Text(
        activeNode,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        color = LeanColors.TextSecondary,
        style = LeanType.meta,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun TrafficRow(flow: StateFlow<TrafficStats>) {
    val traffic by flow.collectAsStateWithLifecycle()
    val compact = LeanOptions.trafficRow == "compact"
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        TrafficCell("↑", formatRate(traffic.uplink), formatBytes(traffic.uplinkTotal), compact)
        TrafficCell("↓", formatRate(traffic.downlink), formatBytes(traffic.downlinkTotal), compact)
    }
}

@Composable
private fun TrafficCell(arrow: String, rate: String, total: String, compact: Boolean) {
    if (compact) {
        Text("$arrow $rate · $total", color = LeanColors.TextPrimary, style = LeanType.statValue)
        return
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$arrow $rate", color = LeanColors.TextPrimary, style = LeanType.heroNumber)
        Text(
            total,
            color = LeanColors.TextSecondary,
            style = LeanType.valuePill,
        )
    }
}

@Composable
private fun UptimeLine() {
    val since by CoreManager.connectedSince.collectAsStateWithLifecycle()
    if (since == 0L) return
    var now by remember(since) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(since) {
        while (true) {
            delay(UptimeTickMs)
            now = System.currentTimeMillis()
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        tr("на связи %s").format(uptimeText(now - since)),
        color = LeanColors.TextTertiary,
        style = LeanType.tagBadge,
    )
}

private fun uptimeText(elapsedMs: Long): String {
    val minutes = (elapsedMs.coerceAtLeast(0L) / 60_000L)
    return when {
        minutes < 1 -> tr("меньше минуты")
        minutes < 60 -> tr("%d мин").format(minutes)
        else -> tr("%d ч %d мин").format(minutes / 60, minutes % 60)
    }
}

private const val UptimeTickMs = 30_000L

@Composable
private fun ThroughputGraph(flow: StateFlow<TrafficStats>) {
    val samples = remember { mutableStateListOf<TrafficSample>() }
    LaunchedEffect(flow) {
        while (true) {
            if (LeanForeground.visible) {
                val now = flow.value
                samples.add(TrafficSample(now.downlink, now.uplink))
                while (samples.size > GraphSamples) samples.removeAt(0)
            }
            delay(GraphTickMs)
        }
    }
    val peak = samples.maxOfOrNull { maxOf(it.down, it.up) } ?: 0L
    val scale = maxOf(peak, GraphFloorBytes).toFloat()
    val accent = LeanColors.Accent
    val uplinkInk = LeanColors.TextTertiary
    val baseline = LeanColors.Hairline
    Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Canvas(Modifier.fillMaxWidth().height(GraphHeight)) {
            val height = size.height
            val width = size.width
            drawLine(baseline, Offset(0f, height), Offset(width, height), strokeWidth = 1f)
            if (samples.size < 2) return@Canvas
            val step = width / (GraphSamples - 1).toFloat()
            val firstX = width - (samples.size - 1) * step
            fun y(value: Long) = height - (value / scale).coerceIn(0f, 1f) * (height - 2f)
            val downlink = Path()
            val uplink = Path()
            samples.forEachIndexed { i, sample ->
                val x = firstX + i * step
                if (i == 0) {
                    downlink.moveTo(x, y(sample.down))
                    uplink.moveTo(x, y(sample.up))
                } else {
                    downlink.lineTo(x, y(sample.down))
                    uplink.lineTo(x, y(sample.up))
                }
            }
            val band = Path().apply {
                addPath(downlink)
                lineTo(width, height)
                lineTo(firstX, height)
                close()
            }
            drawPath(band, accent.copy(alpha = 0.14f))
            drawPath(downlink, accent, style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round))
            drawPath(uplink, uplinkInk, style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round))
        }
        if (peak > 0) {
            Text(
                formatRate(peak),
                color = LeanColors.TextTertiary,
                style = LeanType.tagBadge,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

private data class TrafficSample(val down: Long, val up: Long)

private val GraphHeight = 44.dp
private const val GraphSamples = 60
private const val GraphTickMs = 1_000L
private const val GraphFloorBytes = 64L * 1024

private fun peekServers(servers: List<Profile>, selectedId: String?, peek: Int): List<Profile> {
    if (peek <= 0) return emptyList()
    if (servers.size <= peek) return servers
    val head = servers.take(peek)
    if (selectedId == null || head.any { it.id == selectedId }) return head
    val selected = servers.firstOrNull { it.id == selectedId } ?: return head
    return servers.take(peek - 1) + selected
}

private fun statusLabel(state: VpnState): String = when (state) {
    is VpnState.Disconnected -> tr("Нажмите для подключения")
    is VpnState.Connecting -> tr("Подключение…")
    is VpnState.Connected -> tr("Подключено")
    is VpnState.Stopping -> tr("Отключение…")
    is VpnState.Error -> tr(publicConnectionError(state.message).messageKey)
}

internal fun refreshedProfilesForPing(
    refreshSucceeded: Boolean,
    pingOnUpdate: Boolean,
    subscriptionId: String,
    profiles: List<Profile>,
): List<Profile> {
    if (!refreshSucceeded || !pingOnUpdate) return emptyList()
    return profiles.filter { it.subscriptionId == subscriptionId }
}

private fun statusColor(state: VpnState) = when (state) {
    is VpnState.Connected -> LeanColors.Connected
    is VpnState.Connecting, is VpnState.Stopping -> LeanColors.Connecting
    is VpnState.Error -> LeanColors.Error
    else -> LeanColors.TextSecondary
}

private fun formatRate(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"

private const val HeroHiddenThresholdPx = 320

@Composable
private fun BoxScope.FloatingConnectButton(
    visible: Boolean,
    state: VpnState,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animate = motionAllowed()
    AnimatedVisibility(
        visible = visible,
        enter = if (animate) fadeIn() + slideInVertically { it } else fadeIn(tween(0)),
        exit = if (animate) fadeOut() + slideOutVertically { it } else fadeOut(tween(0)),
        modifier = modifier,
    ) {
        val on = state is VpnState.Connected
        val busy = state is VpnState.Connecting || state is VpnState.Stopping
        val container = when {
            state is VpnState.Error -> LeanColors.Error
            on -> LeanColors.Connected
            busy -> LeanColors.Connecting
            else -> LeanColors.Accent
        }
        val haptic = rememberTapHaptic()
        Box(Modifier.padding(bottom = 20.dp)) {
            Button(
                onClick = { haptic(); onToggle() },
                enabled = enabled,
                shape = LeanCorner.Button,
                colors = ButtonDefaults.buttonColors(
                    containerColor = container,
                    contentColor = contentColorFor(container),
                ),
            ) {
                Text(
                    if (on || busy) tr("Отключить") else tr("Подключить"),
                    style = LeanType.rowTitle,
                )
            }
        }
    }
}

private val FloatingConnectReserve = 76.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SplitTunnelAction(
    on: Boolean,
    onToggle: () -> Unit,
    onOpenList: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Switch,
                onClickLabel = tr("Раздельный туннель"),
                onLongClickLabel = tr("Приложения"),
                onClick = onToggle,
                onLongClick = onOpenList,
            ),
        contentAlignment = Alignment.Center,
    ) {
        LeanIconImage(
            LeanIcon.Apps,
            tint = if (on) LeanColors.Accent else LeanColors.TextSecondary,
            modifier = Modifier.size(22.dp),
        )
    }
}
