package com.th3web.lean.ui.screen

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.th3web.lean.LeanApp
import com.th3web.lean.core.CoreManager
import com.th3web.lean.core.ServerPing
import com.th3web.lean.core.UrlTestPinger
import com.th3web.lean.core.VpnState
import com.th3web.lean.data.AutoPick
import com.th3web.lean.data.Settings
import com.th3web.lean.data.SubscriptionDiff
import com.th3web.lean.data.model.Folder
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.model.Subscription
import com.th3web.lean.data.net.PingState
import com.th3web.lean.data.net.SubscriptionHwidRequired
import com.th3web.lean.data.net.LoadCheck
import com.th3web.lean.data.net.TransferCheck
import com.th3web.lean.data.net.TransferVerdict
import com.th3web.lean.data.net.runPingBurst
import com.th3web.lean.data.parse.ShareLinks
import com.th3web.lean.data.resolveProfileSelection
import com.th3web.lean.ui.AWG_EDITOR_DESCRIPTION
import com.th3web.lean.ui.Routes
import com.th3web.lean.ui.components.LatencyMeter
import com.th3web.lean.ui.components.LeanBadge
import com.th3web.lean.ui.components.PingGlyph
import com.th3web.lean.ui.components.ServerRow
import com.th3web.lean.ui.components.SubscriptionCard
import com.th3web.lean.ui.components.SubscriptionDiffSheet
import com.th3web.lean.ui.components.SubscriptionHwidHint
import com.th3web.lean.ui.components.SubscriptionServerRow
import com.th3web.lean.ui.components.TelegramPromoBanner
import com.th3web.lean.ui.components.enableHwidAndRetry
import com.th3web.lean.ui.components.hwidRejectedMessage
import com.th3web.lean.ui.components.latencyTier
import com.th3web.lean.ui.components.leanSectionStyle
import com.th3web.lean.ui.components.leanSectionText
import com.th3web.lean.ui.components.rememberLeanClipboard
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.icons.LeanIconImage
import com.th3web.lean.ui.openUrl
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanMetrics
import com.th3web.lean.ui.theme.LeanMotion
import com.th3web.lean.ui.theme.LeanOptions
import com.th3web.lean.ui.theme.LeanType
import com.th3web.lean.ui.theme.leanBackground
import com.th3web.lean.ui.theme.leanGlass
import com.th3web.lean.ui.theme.motionAllowed
import com.th3web.lean.ui.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit = {},
    onConnect: (String) -> Unit = {},
) {
    val app = LeanApp.instance
    val store by app.profiles.state.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val vpnState by CoreManager.state.collectAsStateWithLifecycle()
    val coreGroups by CoreManager.groups.collectAsStateWithLifecycle()
    val liveDelays = remember(vpnState, coreGroups) {
        if (vpnState is VpnState.Connected) {
            coreGroups.firstOrNull { it.tag == "auto" }?.items.orEmpty()
                .mapNotNull { node -> node.delayMs?.let { node.tag.removePrefix("node-") to it } }
                .toMap()
        } else {
            emptyMap()
        }
    }
    val scope = rememberCoroutineScope()
    val clipboard = rememberLeanClipboard()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    fun toast(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    fun offerHwidRetry(url: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val sendHwid = app.settings.state.value.sendHwid
            val answer = snackbar.showSnackbar(
                message = hwidRejectedMessage(sendHwid),
                actionLabel = if (sendHwid) tr("Повторить") else tr("Включить HWID"),
                duration = SnackbarDuration.Long,
            )
            if (answer != SnackbarResult.ActionPerformed) return@launch
            val retry = app.profiles.hwidFailures.value.values.firstOrNull { it.url == url }
            val results = enableHwidAndRetry(retry)
            toast(
                when {
                    results.all { it.isSuccess } ->
                        tr("Добавлено серверов: %d").format(results.sumOf { it.getOrDefault(0) })
                    results.any { it.exceptionOrNull() is SubscriptionHwidRequired } ->
                        hwidRejectedMessage(sendHwid = true)
                    else -> tr("Не удалось обновить подписку")
                },
            )
        }
    }

    val importConfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val displayName = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                    }
                }.getOrNull()
            }
            val name = displayName.orEmpty().substringBeforeLast('.').trim()
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (text.isNullOrBlank()) {
                toast(tr("Не удалось разобрать файл"))
                return@launch
            }
            val result = app.profiles.importConfFile(text, name)
            when {
                result.count <= 0 -> toast(tr("Не удалось разобрать файл"))
                result.isAmnezia -> toast(tr("Импортирован сервер AmneziaWG"))
                result.count == 1 -> toast(tr("Импортирован 1 сервер"))
                else -> toast("${tr("Импортировано серверов")}: ${result.count}")
            }
        }
    }

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddSub by remember { mutableStateOf(false) }
    var addSubError by remember { mutableStateOf(false) }
    var addSubBusy by remember { mutableStateOf(false) }
    var showAddServer by remember { mutableStateOf(false) }
    var addServerError by remember { mutableStateOf(false) }
    var addServerBusy by remember { mutableStateOf(false) }

    var editSub by remember { mutableStateOf<Subscription?>(null) }
    var editSubError by remember { mutableStateOf(false) }
    var deleteSub by remember { mutableStateOf<Subscription?>(null) }
    var renameTarget by remember { mutableStateOf<Profile?>(null) }
    var awgTarget by remember { mutableStateOf<Profile?>(null) }
    var subscriptionDiff by remember { mutableStateOf<SubscriptionDiff?>(null) }
    val refreshingSubs = remember { mutableStateMapOf<String, Boolean>() }

    val selectedId = resolveProfileSelection(settings.selectedProfileId, store.profiles)
    val protocols = remember(store.profiles) { store.profiles.map { it.outbound.protocol }.distinct() }

    val expandedSubs = remember { mutableStateMapOf<String, Boolean>() }
    fun isSubExpanded(id: String) = expandedSubs[id] ?: true
    fun toggleSub(id: String) { expandedSubs[id] = !isSubExpanded(id) }

    var newFolderName by remember { mutableStateOf("") }
    var showAddFolder by remember { mutableStateOf(false) }
    var renameFolderTarget by remember { mutableStateOf<Folder?>(null) }
    var deleteFolderTarget by remember { mutableStateOf<Folder?>(null) }
    var moveSubTarget by remember { mutableStateOf<Subscription?>(null) }

    val expandedFolders = remember { mutableStateMapOf<String, Boolean>() }
    fun isFolderExpanded(id: String) = expandedFolders[id] ?: true
    fun toggleFolder(id: String) { expandedFolders[id] = !isFolderExpanded(id) }

    val allSubsCollapsed = store.subscriptions.isNotEmpty() &&
        store.subscriptions.none { isSubExpanded(it.id) } &&
        store.folders.none { expandedFolders[it.id] ?: true }
    fun toggleAllSubs() {
        val expand = allSubsCollapsed
        store.subscriptions.forEach { expandedSubs[it.id] = expand }
        store.folders.forEach { expandedFolders[it.id] = expand }
    }

    val bySub = remember(store.profiles) { store.profiles.groupBy { it.subscriptionId } }

    LaunchedEffect(protocols) {
        if (filter != null && filter !in protocols) filter = null
    }

    val transferResults by TransferCheck.results.collectAsStateWithLifecycle()
    val loadResults by LoadCheck.results.collectAsStateWithLifecycle()
    val checkingTransferIds by TransferCheck.inFlight.collectAsStateWithLifecycle()
    var onlyPassing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(transferResults.isEmpty()) {
        if (transferResults.isEmpty()) onlyPassing = false
    }

    fun matches(p: Profile) =
        (filter == null || p.outbound.protocol == filter) &&
            (query.isBlank() || p.name.contains(query, true) || p.outbound.server.contains(query, true)) &&
            (!onlyPassing || transferResults[p.id] is TransferVerdict.Passed)

    fun selectServer(id: String) {
        scope.launch {
            app.settings.setSelectedProfile(id)
            if (CoreManager.isActive) {
                CoreManager.connect(app, id)
            }
        }
    }

    fun connectTo(profile: Profile) {
        scope.launch {
            val current = app.profiles.findProfile(profile.id)
            if (current == null) {
                toast(tr("Сервер больше не в списке"))
                return@launch
            }
            app.settings.setSelectedProfile(current.id)
            val needsConsent = !CoreManager.isActive && android.net.VpnService.prepare(context) != null
            if (CoreManager.isActive) {
                CoreManager.connect(app, current.id, restart = true)
            } else {
                onConnect(current.id)
            }
            if (!needsConsent) {
                toast(tr("Подключаюсь: %s").format(current.name))
            }
        }
    }

    var pinging by remember { mutableStateOf(false) }
    var pingJob by remember { mutableStateOf<Job?>(null) }
    suspend fun pingProfiles(profiles: List<Profile>) {
        val currentSettings = app.settings.state.value
        if (ServerPing.unavailableReason(context, currentSettings.pingProtocol) != null) return
        val targets = profiles.filterNot { it.excludedFromTest }
        if (targets.isEmpty()) return
        val (autoTargets, leafTargets) = targets.partition { it.outbound is Outbound.Auto }
        val measuredByOutbound = java.util.concurrent.ConcurrentHashMap<Outbound, Int>()
        if (leafTargets.isNotEmpty()) {
            val byId = leafTargets.associateBy { it.id }
            runPingBurst(
                ids = leafTargets.map { it.id },
                measure = { id ->
                    val outbound = byId.getValue(id).outbound
                    ServerPing.measure(context, outbound, currentSettings, id = id, manual = true).also { ms ->
                        if (ms != com.th3web.lean.data.net.Pinger.NOT_MEASURED) {
                            measuredByOutbound[outbound] = ms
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
                    ServerPing.measure(
                        context,
                        byId.getValue(id).outbound,
                        currentSettings,
                        id = id,
                        manual = true,
                        knownByOutbound = measuredByOutbound,
                    )
                },
                publish = { app.profiles.updateLatencies(it) },
            )
        }
        app.profiles.persistLatencies()
    }

    fun pingAll() {
        if (pinging) return
        ServerPing.unavailableReason(context, settings.pingProtocol)?.let {
            toast(it)
            return
        }
        pinging = true
        pingJob = scope.launch {
            try {
                pingProfiles(app.profiles.state.value.profiles)
            } finally {
                pinging = false
                pingJob = null
            }
        }
    }

    fun cancelPingAll() {
        pingJob?.cancel()
        pingJob = null
        pinging = false
    }

    val groupPingJobs = remember { mutableStateMapOf<String, Job>() }
    fun isGroupPinging(key: String) = groupPingJobs.containsKey(key)

    fun toggleGroupPing(key: String, profiles: List<Profile>) {
        groupPingJobs.remove(key)?.let {
            it.cancel()
            return
        }
        ServerPing.unavailableReason(context, settings.pingProtocol)?.let {
            toast(it)
            return
        }
        if (profiles.isEmpty()) return
        groupPingJobs[key] = scope.launch {
            try {
                pingProfiles(profiles)
            } finally {
                groupPingJobs.remove(key)
            }
        }
    }

    fun pingOne(p: Profile) {
        ServerPing.unavailableReason(context, settings.pingProtocol)?.let {
            toast(it)
            return
        }
        scope.launch {
            app.profiles.updateLatency(
                p.id,
                ServerPing.measure(context, p.outbound, settings, id = p.id, manual = true),
            )
        }
    }

    var transferJob by remember { mutableStateOf<Job?>(null) }
    fun toggleTransferCheck() {
        transferJob?.let {
            it.cancel()
            transferJob = null
            TransferCheck.clearInFlight()
            return
        }
        val targets = app.profiles.state.value.profiles.filterNot { it.excludedFromTest }
        if (targets.isEmpty()) return
        val byId = targets.associateBy { it.id }
        transferJob = scope.launch {
            val self = coroutineContext[Job]
            try {
                TransferCheck.begin(byId.keys)
                runPingBurst(
                    ids = targets.map { it.id },
                    maxConcurrency = MAX_CONCURRENT_TRANSFERS,
                    measure = { id ->
                        TransferCheck.checking(id) { UrlTestPinger.transfer(byId.getValue(id).outbound) }
                    },
                    publish = { TransferCheck.publish(it) },
                )
                val passed = TransferCheck.results.value.count { (id, verdict) ->
                    id in byId && verdict is TransferVerdict.Passed
                }
                toast(tr("Передают данные: %d из %d").format(passed, targets.size))
            } finally {
                if (transferJob === self) {
                    transferJob = null
                    TransferCheck.clearInFlight()
                }
            }
        }
    }

    fun copyLink(p: Profile) {
        val link = ShareLinks.toShareLink(p)
        if (link != null) {
            clipboard.copy(link)
            toast(tr("Ссылка скопирована"))
        } else {
            toast(tr("Ссылку нельзя сформировать"))
        }
    }

    val passingKey = if (onlyPassing) transferResults else null
    val manual = remember(bySub, filter, query, settings.serverSort, passingKey) {
        sortProfiles(bySub[null].orEmpty().filter { matches(it) }, settings.serverSort)
    }
    val best by remember {
        derivedStateOf {
            AutoPick.candidates(store.profiles).firstOrNull(AutoPick::hasMeasuredLatency)
        }
    }

    val subViews = remember(bySub, store.subscriptions, filter, query, settings.serverSort, passingKey) {
        store.subscriptions.map { sub ->
            val slice = bySub[sub.id].orEmpty()
            val servers = sortProfiles(slice.filter { matches(it) }, settings.serverSort)
            SubView(sub = sub, servers = servers, totalCount = slice.size)
        }
    }

    val folderIds = remember(store.folders) { store.folders.map { it.id }.toSet() }
    val folderViews = remember(subViews, store.folders, folderIds) {
        store.folders
            .sortedWith(compareBy({ it.order }, { it.name.lowercase() }))
            .map { folder -> FolderView(folder, subViews.filter { it.sub.folderId == folder.id }) }
    }
    val looseSubViews = remember(subViews, folderIds) {
        subViews.filter { it.sub.folderId.isEmpty() || it.sub.folderId !in folderIds }
    }

    LaunchedEffect(Unit) {
        if (!settings.pingOnLaunch) return@LaunchedEffect
        val targets = app.profiles.state.value.profiles
            .filter { (it.latencyMs == null || it.latencyMs!! < 0) && !it.excludedFromTest }
        if (targets.isEmpty()) return@LaunchedEffect
        pingProfiles(targets)
    }

    val listState = rememberLazyListState()
    val scrolledDown by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex >= TOP_BUTTON_AFTER_ITEMS }
    }
    val showBanner = LeanOptions.showBannerBlock
    val pingingIds by PingState.inFlight.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.leanBackground(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ScrollTopButton(visible = scrolledDown) {
                scope.launch { listState.animateScrollToItem(0) }
            }
        },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        LeanIconImage(LeanIcon.Back, tint = LeanColors.TextPrimary, modifier = Modifier.size(22.dp))
                    }
                },
                title = { Text(tr("Серверы")) },
                actions = {
                    IconButton(onClick = { if (pinging) cancelPingAll() else pingAll() }) {
                        if (pinging) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = tr("Отменить проверку"),
                                tint = LeanColors.TextSecondary,
                                modifier = Modifier.size(22.dp),
                            )
                        } else {
                            LeanIconImage(LeanIcon.Refresh, tint = LeanColors.TextSecondary, modifier = Modifier.size(22.dp))
                        }
                    }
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
        LazyColumn(
            overscrollEffect = null,
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            if (showBanner) {
                item(key = "telegram-promo", contentType = "promo") {
                    TelegramPromoBanner(onClick = { context.openUrl(TELEGRAM_BOT_URL) })
                    Spacer(Modifier.height(12.dp))
                }
            }

            item(key = "hwid-hint", contentType = "hint") { SubscriptionHwidHint(showGeneralHint = true) }

            item(key = "search", contentType = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(tr("Поиск серверов…"), color = LeanColors.TextTertiary) },
                    leadingIcon = { LeanIconImage(LeanIcon.Search, tint = LeanColors.TextSecondary, modifier = Modifier.size(19.dp)) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = tr("Очистить"),
                                    tint = LeanColors.TextSecondary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = LeanCorner.Input,
                )
            }
            item(key = "filter-pills", contentType = "filter") {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterPill(tr("Все"), filter == null && !onlyPassing) {
                        filter = null
                        onlyPassing = false
                    }
                    if (transferResults.isNotEmpty()) {
                        FilterPill(tr("Передают данные"), onlyPassing) { onlyPassing = !onlyPassing }
                    }
                    protocols.forEach { proto -> FilterPill(proto, filter == proto) { filter = proto } }
                }
            }
            item(key = "sort-chips", contentType = "sort") {
                SortChipsRow(current = settings.serverSort) { mode ->
                    scope.launch { app.settings.setServerSort(mode) }
                }
            }

            item(key = "auto-hero", contentType = "hero") {
                AutoHero(
                    selected = selectedId == CoreManager.AUTO_PROFILE_ID,
                    bestName = best?.name,
                    bestMs = best?.latencyMs,
                    onSelect = { selectServer(CoreManager.AUTO_PROFILE_ID) },
                    onReping = ::pingAll,
                )
                Spacer(Modifier.height(14.dp))
            }

            item(key = "ping-all", contentType = "ping-button") {
                FilledTonalButton(
                    onClick = { if (pinging) cancelPingAll() else pingAll() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(vertical = 13.dp),
                ) {
                    LeanIconImage(LeanIcon.Pulse, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (pinging) tr("Отменить проверку") else tr("Проверить пинг"))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = ::toggleTransferCheck,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(vertical = 11.dp),
                ) {
                    Text(if (transferJob != null) tr("Остановить проверку передачи") else tr("Проверить передачу"))
                }
                Spacer(Modifier.height(14.dp))
            }

            fun LazyListScope.subscriptionItems(view: SubView) {
                val sub = view.sub
                item(key = "sub-${sub.id}", contentType = "subscription") {
                    val metaLine = sub.description.ifBlank { tr("%d серверов").format(view.totalCount) }
                    SubscriptionCard(
                        modifier = Modifier.animateItem(),
                        name = sub.displayName,
                        meta = metaLine,
                        expanded = isSubExpanded(sub.id),
                        onToggleExpanded = { toggleSub(sub.id) },
                        active = selectedId != null && bySub[sub.id].orEmpty().any { it.id == selectedId },
                        isEmpty = view.totalCount == 0,
                        fetchFailed = view.totalCount == 0 && sub.lastUpdated == 0L,
                        announce = if (settings.subscriptionNotes) sub.announce else "",
                        refreshing = refreshingSubs[sub.id] == true,
                        pinging = isGroupPinging(sub.id),
                        onPing = { toggleGroupPing(sub.id, bySub[sub.id].orEmpty()) },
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
                                    toast(tr("Не удалось обновить подписку"))
                                }
                                pingProfiles(
                                    refreshedProfilesForPing(
                                        refreshSucceeded = result.isSuccess,
                                        pingOnUpdate = app.settings.state.value.pingOnUpdate,
                                        subscriptionId = sub.id,
                                        profiles = app.profiles.state.value.profiles,
                                    ),
                                )
                            }
                        },
                        usedBytes = sub.usedBytes,
                        totalBytes = sub.totalBytes,
                        expireEpochSec = sub.expireEpochSec,
                        onEdit = {
                            editSubError = false
                            editSub = sub
                        },
                        onCopyUrl = {
                            clipboard.copy(sub.url)
                            toast(tr("Ссылка скопирована"))
                        },
                        onDelete = { deleteSub = sub },
                            onMoveToFolder = { moveSubTarget = sub },
                        excludedFromTest = bySub[sub.id].orEmpty()
                            .let { it.isNotEmpty() && it.all(Profile::excludedFromTest) },
                        onToggleExcludedFromTest = {
                            val servers = bySub[sub.id].orEmpty()
                            val exclude = servers.any { !it.excludedFromTest }
                            scope.launch {
                                app.profiles.setSubscriptionExcludedFromTest(sub.id, exclude)
                            }
                            toast(
                                if (exclude) {
                                    tr("«%s» больше не участвует в тесте скорости").format(sub.name)
                                } else {
                                    tr("«%s» снова участвует в тесте скорости").format(sub.name)
                                },
                            )
                        },
                    )
                }
                if (isSubExpanded(sub.id)) {
                    items(
                        view.servers,
                        key = { "sub-${sub.id}/${it.id}" },
                        contentType = { "server" },
                    ) { p ->
                        SubscriptionServerRow(
                            probing = p.id in pingingIds,
                            profile = p,
                            selected = p.id == selectedId,
                            onSelect = { selectServer(p.id) },
                            onConnect = { connectTo(p) },
                            live = isProfileLive(vpnState, p.id),
                            onPing = { pingOne(p) },
                            onRename = { renameTarget = p },
                            onCopyLink = { copyLink(p) },
                            onToggleFavorite = { scope.launch { app.profiles.toggleFavorite(p.id) } },
                            onToggleExcludeFromTest = { scope.launch { app.profiles.setExcludedFromTest(p.id, !p.excludedFromTest) } },
                            onEditAwg = { awgTarget = p },
                            liveDelayMs = liveDelays[p.id],
                            transfer = transferResults[p.id],
                            checkingTransfer = p.id in checkingTransferIds,
                            load = loadResults[p.id],
                        )
                    }
                }
                item(key = "sub-gap-${sub.id}", contentType = "gap") {
                    if (isSubExpanded(sub.id)) {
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

            if (store.subscriptions.isNotEmpty() || store.folders.isNotEmpty()) {
                item(key = "subs-label", contentType = "label") {
                    SectionLabelWithCollapse(
                        text = tr("Подписки"),
                        collapsed = allSubsCollapsed,
                        onToggle = ::toggleAllSubs,
                    )
                }

                folderViews.forEach { fv ->
                    item(key = "folder-${fv.folder.id}", contentType = "folder") {
                        FolderCard(
                            modifier = Modifier.animateItem(),
                            name = fv.folder.name,
                            count = fv.subs.size,
                            expanded = isFolderExpanded(fv.folder.id),
                            pinging = isGroupPinging(fv.folder.id),
                            onToggleExpanded = { toggleFolder(fv.folder.id) },
                            onPing = {
                                toggleGroupPing(
                                    fv.folder.id,
                                    fv.subs.flatMap { bySub[it.sub.id].orEmpty() },
                                )
                            },
                            onRename = { renameFolderTarget = fv.folder },
                            onDelete = { deleteFolderTarget = fv.folder },
                        )
                    }
                    if (isFolderExpanded(fv.folder.id)) {
                        fv.subs.forEach { subscriptionItems(it) }
                    }
                    item(key = "folder-gap-${fv.folder.id}", contentType = "gap") {
                        Spacer(Modifier.height(12.dp).animateItem())
                    }
                }

                looseSubViews.forEach { subscriptionItems(it) }
            }

            item(key = "add-sub", contentType = "add-row") {
                AddRow(tr("Добавить подписку")) {
                    addSubError = false
                    showAddSub = true
                }
                Spacer(Modifier.height(6.dp))
            }

            if (store.subscriptions.isNotEmpty()) {
                item(key = "add-folder", contentType = "add-row") {
                    AddRow(tr("Создать папку")) {
                        newFolderName = ""
                        showAddFolder = true
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            item(key = "manual-label", contentType = "label") { SectionLabel(tr("Свои серверы")) }
            if (manual.isEmpty()) {
                item(key = "manual-empty", contentType = "empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (store.profiles.isEmpty()) tr("Серверов нет — добавьте подписку или сервер.") else tr("Своих серверов нет."),
                            color = LeanColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                items(manual, key = { "manual/${it.id}" }, contentType = { "manual-server" }) { p ->
                    ServerRow(
                        probing = p.id in pingingIds,
                        profile = p,
                        selected = p.id == selectedId,
                        onClick = { selectServer(p.id) },
                        onConnect = { connectTo(p) },
                        live = isProfileLive(vpnState, p.id),
                        onDelete = { scope.launch { app.profiles.deleteProfile(p.id) } },
                        onPing = { pingOne(p) },
                        onRename = { renameTarget = p },
                        onCopyLink = { copyLink(p) },
                        onToggleFavorite = { scope.launch { app.profiles.toggleFavorite(p.id) } },
                        onToggleExcludeFromTest = { scope.launch { app.profiles.setExcludedFromTest(p.id, !p.excludedFromTest) } },
                        onEditAwg = { awgTarget = p },
                        liveDelayMs = liveDelays[p.id],
                        transfer = transferResults[p.id],
                        checkingTransfer = p.id in checkingTransferIds,
                        load = loadResults[p.id],
                    )
                    Spacer(Modifier.height(LeanMetrics.serverRowGap))
                }
            }

            item(key = "add-server", contentType = "add-row") {
                AddRow(tr("Добавить сервер вручную")) {
                    addServerError = false
                    showAddServer = true
                }
                Spacer(Modifier.height(6.dp))
                AddRow(tr("Создать сервер olcRTC")) { onNavigate(Routes.OLCRTC_NEW) }
                Spacer(Modifier.height(6.dp))
                AddRow(tr("Импорт из файла (.conf, .json, .yaml)")) {
                    importConfLauncher.launch(
                        arrayOf(
                            "application/octet-stream",
                            "application/json",
                            "text/plain",
                            "*/*",
                        ),
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showAddSub) {
        AddSubscriptionDialog(
            error = addSubError,
            onDismiss = {
                showAddSub = false
                addSubError = false
            },
            busy = addSubBusy,
            onConfirm = { name, url ->
                if (url.isBlank() || addSubBusy) return@AddSubscriptionDialog
                scope.launch {
                    addSubBusy = true
                    val result = try {
                        app.profiles.addSubscription(name, url)
                    } finally {
                        addSubBusy = false
                    }
                    showAddSub = false
                    addSubError = false
                    if (result.isSuccess) {
                        toast(tr("Добавлено серверов: %d").format(result.getOrDefault(0)))
                    } else if (result.exceptionOrNull() is SubscriptionHwidRequired) {
                        offerHwidRetry(url)
                    } else {
                        toast(tr("Не удалось получить подписку — добавили её, попробуйте обновить"))
                    }
                }
            },
        )
    }

    if (showAddServer) {
        AddServerDialog(
            error = addServerError,
            onDismiss = {
                showAddServer = false
                addServerError = false
            },
            busy = addServerBusy,
            onConfirm = { text ->
                if (text.isBlank() || addServerBusy) return@AddServerDialog
                scope.launch {
                    addServerBusy = true
                    val n = try {
                        app.profiles.importFromText(text)
                    } finally {
                        addServerBusy = false
                    }
                    if (n > 0) {
                        showAddServer = false
                        addServerError = false
                        toast(tr("Добавлено серверов: %d").format(n))
                    } else {
                        addServerError = true
                    }
                }
            },
        )
    }

    editSub?.let { sub ->
        EditSubscriptionDialog(
            initialName = if (sub.name == sub.url) "" else sub.name,
            initialUrl = sub.url,
            error = editSubError,
            onDismiss = {
                editSub = null
                editSubError = false
            },
            onConfirm = { name, url ->
                scope.launch {
                    val urlChanged = url.trim() != sub.url
                    val result = app.profiles.editSubscription(sub.id, name, url)
                    if (result.isSuccess) {
                        editSub = null
                        editSubError = false
                        if (urlChanged && app.settings.state.value.pingOnUpdate) {
                            pingProfiles(app.profiles.state.value.profiles.filter { it.subscriptionId == sub.id })
                        }
                    } else if (result.exceptionOrNull() is SubscriptionHwidRequired) {
                        editSub = null
                        editSubError = false
                        offerHwidRetry(url.trim())
                    } else {
                        editSubError = true
                    }
                }
            },
        )
    }

    deleteSub?.let { sub ->
        AlertDialog(
            onDismissRequest = { deleteSub = null },
            title = { Text(tr("Удалить подписку?")) },
            text = {
                Text(
                    tr("Подписка «%s» и все её серверы будут удалены.").format(sub.displayName),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteSub = null
                        scope.launch { app.profiles.deleteSubscription(sub.id) }
                    },
                ) { Text(tr("Удалить"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteSub = null }) { Text(tr("Отмена"), color = LeanColors.TextSecondary) } },
        )
    }

    if (showAddFolder) {
        FolderNameDialog(
            title = tr("Новая папка"),
            initialName = newFolderName,
            onDismiss = { showAddFolder = false },
            onConfirm = { name ->
                showAddFolder = false
                if (name.isNotBlank()) scope.launch { app.profiles.addFolder(name) }
            },
        )
    }

    renameFolderTarget?.let { folder ->
        FolderNameDialog(
            title = tr("Переименовать папку"),
            initialName = folder.name,
            onDismiss = { renameFolderTarget = null },
            onConfirm = { name ->
                renameFolderTarget = null
                if (name.isNotBlank()) scope.launch { app.profiles.renameFolder(folder.id, name) }
            },
        )
    }

    deleteFolderTarget?.let { folder ->
        AlertDialog(
            onDismissRequest = { deleteFolderTarget = null },
            title = { Text(tr("Удалить папку «%s»?").format(folder.name)) },
            text = { Text(tr("Подписки останутся — они вернутся в общий список.")) },
            confirmButton = {
                TextButton(onClick = {
                    deleteFolderTarget = null
                    scope.launch { app.profiles.deleteFolder(folder.id) }
                }) { Text(tr("Удалить"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteFolderTarget = null }) {
                    Text(tr("Отмена"), color = LeanColors.TextSecondary)
                }
            },
        )
    }

    moveSubTarget?.let { sub ->
        MoveToFolderDialog(
            folders = store.folders.sortedWith(compareBy({ it.order }, { it.name.lowercase() })),
            currentFolderId = sub.folderId,
            onDismiss = { moveSubTarget = null },
            onPick = { folderId ->
                moveSubTarget = null
                scope.launch { app.profiles.moveSubscriptionToFolder(sub.id, folderId) }
            },
            onCreateNew = {
                moveSubTarget = null
                newFolderName = ""
                showAddFolder = true
            },
        )
    }

    renameTarget?.let { p ->
        RenameServerDialog(
            initialName = p.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                renameTarget = null
                scope.launch { app.profiles.renameProfile(p.id, name) }
            },
        )
    }

    subscriptionDiff?.let { diff ->
        SubscriptionDiffSheet(
            diff = diff,
            onDismiss = { subscriptionDiff = null },
            onPingAdded = if (diff.added.isNotEmpty()) {
                {
                    val addedIds = diff.addedIds
                    val targets = app.profiles.state.value.profiles.filter { it.id in addedIds }
                    if (targets.isNotEmpty()) {
                        toggleGroupPing("added-${diff.subscriptionId}", targets)
                    }
                }
            } else {
                null
            },
        )
    }

    awgTarget?.let { p ->
        val wg = p.outbound as? com.th3web.lean.data.model.Outbound.WireGuard
        if (wg == null) {
            awgTarget = null
        } else {
            AwgTuneDialog(
                initial = wg.awg,
                onDismiss = { awgTarget = null },
                onApply = { params ->
                    awgTarget = null
                    scope.launch {
                        app.profiles.setAwgParams(p.id, params)
                        if (CoreManager.isActive && selectedId == p.id) {
                            CoreManager.connect(app, p.id, restart = true)
                        }
                    }
                },
            )
        }
    }
}

private data class SubView(
    val sub: Subscription,
    val servers: List<Profile>,
    val totalCount: Int,
)

private data class FolderView(
    val folder: Folder,
    val subs: List<SubView>,
)

private fun sortProfiles(list: List<Profile>, mode: String): List<Profile> {
    val fav = compareByDescending<Profile> { it.favorite }
    return when (mode) {
        "ping" -> list.sortedWith(
            compareBy<Profile> { it.latencyMs == null || it.latencyMs < 0 }
                .thenBy { it.latencyMs ?: Int.MAX_VALUE },
        )
        "name" -> list.sortedWith(fav.thenBy { it.name.lowercase() })
        else -> list.sortedWith(fav)
    }
}

@Composable
private fun SortChipsRow(current: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LeanIconImage(LeanIcon.Sort, tint = LeanColors.TextSecondary, modifier = Modifier.size(18.dp))
        listOf(
            "default" to tr("По умолчанию"),
            "ping" to tr("По пингу"),
            "name" to tr("По имени"),
        ).forEach { (mode, label) ->
            FilterChip(
                selected = current == mode,
                onClick = { onSelect(mode) },
                label = { Text(label) },
                leadingIcon = if (current == mode) {
                    { LeanIconImage(LeanIcon.Check, tint = LeanColors.Accent, modifier = Modifier.size(16.dp)) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun AddServerDialog(
    error: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val clipboard = rememberLeanClipboard()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LeanColors.Surface,
        titleContentColor = LeanColors.TextPrimary,
        textContentColor = LeanColors.TextSecondary,
        shape = LeanCorner.Sheet,
        title = { Text(tr("Добавить сервер")) },
        text = {
            Column {
                Text(
                    tr("Вставьте ссылку или несколько строк — можно и base64."),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    SUPPORTED_LINK_SCHEMES,
                    style = MaterialTheme.typography.labelSmall,
                    color = LeanColors.TextTertiary,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 5,
                    placeholder = { Text("vless://…", color = LeanColors.TextTertiary) },
                    shape = LeanCorner.Input,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LeanColors.Accent,
                        unfocusedBorderColor = LeanColors.Outline,
                        focusedTextColor = LeanColors.TextPrimary,
                        unfocusedTextColor = LeanColors.TextPrimary,
                        cursorColor = LeanColors.Accent,
                    ),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { clipboard.paste { pasted -> text = pasted } },
                    modifier = Modifier.fillMaxWidth(),
                    shape = LeanCorner.Button,
                    border = BorderStroke(1.dp, LeanColors.Outline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LeanColors.TextPrimary),
                ) { Text(tr("Вставить из буфера")) }
                if (error) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr("Не распознано ни одной ссылки."),
                        color = LeanColors.Error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = !busy) {
                Text(
                    if (busy) tr("Загрузка…") else tr("Добавить"),
                    color = if (busy) LeanColors.TextTertiary else LeanColors.Accent,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(tr("Отмена"), color = LeanColors.TextSecondary)
            }
        },
    )
}

private const val TOP_BUTTON_AFTER_ITEMS = 6

internal fun isProfileLive(vpnState: VpnState, profileId: String): Boolean =
    vpnState is VpnState.Connected && vpnState.profileId == profileId

@Composable
private fun ScrollTopButton(visible: Boolean, onClick: () -> Unit) {
    val animate = motionAllowed()
    AnimatedVisibility(
        visible = visible,
        enter = if (animate) {
            fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.85f)
        } else {
            fadeIn(snap())
        },
        exit = if (animate) {
            fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.85f)
        } else {
            fadeOut(snap())
        },
    ) {
        val shape = CircleShape
        val outline = LeanMetrics.outlineWidth
        val label = tr("Наверх")
        Box(
            modifier = Modifier
                .size(44.dp)
                .leanGlass(shape, MaterialTheme.colorScheme.surfaceContainer)
                .then(
                    if (outline > 0.dp) {
                        Modifier.border(outline, MaterialTheme.colorScheme.outlineVariant, shape)
                    } else {
                        Modifier
                    },
                )
                .clip(shape)
                .semantics {
                    role = Role.Button
                    contentDescription = label
                }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            LeanIconImage(
                LeanIcon.Chev,
                tint = LeanColors.TextSecondary,
                modifier = Modifier.size(20.dp).rotate(-90f),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        leanSectionText(text),
        color = LeanColors.Accent,
        style = leanSectionStyle(),
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp, bottom = 9.dp),
    )
}

@Composable
private fun SectionLabelWithCollapse(text: String, collapsed: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            leanSectionText(text),
            color = LeanColors.Accent,
            style = leanSectionStyle(),
            modifier = Modifier.weight(1f).padding(start = 4.dp, top = 6.dp, bottom = 9.dp),
        )
        IconButton(onClick = onToggle, modifier = Modifier.size(32.dp)) {
            LeanIconImage(
                LeanIcon.Chev,
                tint = LeanColors.TextTertiary,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(if (collapsed) -90f else 90f),
            )
        }
    }
}

@Composable
private fun AutoHero(
    selected: Boolean,
    bestName: String?,
    bestMs: Int?,
    onSelect: () -> Unit,
    onReping: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (selected) scheme.secondaryContainer else LeanColors.Surface,
        animationSpec = if (motionAllowed() && LeanOptions.colorCrossfade) {
            LeanMotion.tween<Color>(200)
        } else {
            snap<Color>()
        },
        label = "autoHeroContainer",
    )
    val autoShape = MaterialTheme.shapes.medium
    Card(
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth().leanGlass(autoShape, container),
        shape = autoShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeanBadge(LeanIcon.Pulse, tint = LeanColors.Accent, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    tr("Авто · быстрейший"),
                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else LeanColors.TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    LeanIconImage(LeanIcon.Check, tint = LeanColors.Accent, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(onClick = onReping) {
                    LeanIconImage(LeanIcon.Refresh, tint = LeanColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    bestName?.let { tr("Быстрейший по пингу: %s").format(it) } ?: tr("Нет данных о пинге"),
                    color = LeanColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                val (c, bars) = latencyTier(
                    ms = bestMs,
                    accent = scheme.primary,
                )
                LatencyMeter(bestMs, c, bars)
            }
            Spacer(Modifier.height(6.dp))
            Text(tr("Ядро само выберет лучший сервер по пингу при подключении"), color = LeanColors.TextTertiary, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun AddRow(label: String, onClick: () -> Unit) {
    val outline = LeanMetrics.outlineWidth
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = if (outline > 0.dp) BorderStroke(outline, MaterialTheme.colorScheme.outline) else null,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = LeanColors.TextSecondary),
        contentPadding = PaddingValues(vertical = 13.dp),
    ) {
        LeanIconImage(LeanIcon.Plus, tint = LeanColors.TextSecondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
private fun AddSubscriptionDialog(
    error: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    val clipboard = rememberLeanClipboard()
    val scheme = MaterialTheme.colorScheme

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val looksLikeLink = url.isBlank() || url.trim().let {
        it.startsWith("http://", true) || it.startsWith("https://", true) || it.startsWith("ss://", true) ||
            it.startsWith("vless://", true) || it.startsWith("vmess://", true) || it.startsWith("trojan://", true)
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(tr("Новая подписка")) },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    singleLine = true,
                    enabled = !busy,
                    isError = !looksLikeLink,
                    label = { Text(tr("Ссылка подписки")) },
                    placeholder = { Text("https://…", color = LeanColors.TextTertiary) },
                    shape = LeanCorner.Input,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    trailingIcon = {
                        IconButton(
                            onClick = { clipboard.paste { pasted -> url = pasted.trim() } },
                            enabled = !busy,
                        ) {
                            LeanIconImage(
                                LeanIcon.Layers,
                                tint = LeanColors.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )
                if (!looksLikeLink) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("Похоже, это не ссылка. Обычно она начинается с https://"),
                        color = LeanColors.TextTertiary,
                        style = LeanType.meta,
                    )
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !busy,
                    label = { Text(tr("Название")) },
                    placeholder = { Text(tr("Возьмётся из подписки"), color = LeanColors.TextTertiary) },
                    shape = LeanCorner.Input,
                )

                if (busy) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr("Загружаем список серверов…"),
                        color = LeanColors.TextSecondary,
                        style = LeanType.meta,
                    )
                }

                if (error) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        tr("Не удалось получить подписку. Проверьте ссылку и подключение к сети."),
                        color = scheme.error,
                        style = LeanType.meta,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, url) }, enabled = !busy && url.isNotBlank()) {
                Text(
                    tr("Добавить"),
                    color = if (busy || url.isBlank()) LeanColors.TextTertiary else LeanColors.Accent,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(tr("Отмена"), color = LeanColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun EditSubscriptionDialog(
    initialName: String,
    initialUrl: String,
    error: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Изменить подписку")) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(tr("Название (необязательно)"), color = LeanColors.TextTertiary) },
                    shape = LeanCorner.Input,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(tr("https://… ссылка подписки"), color = LeanColors.TextTertiary) },
                    shape = LeanCorner.Input,
                )
                if (error) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr("Не удалось загрузить подписку — изменения не сохранены."),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(name, url) }) { Text(tr("Сохранить"), color = LeanColors.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена"), color = LeanColors.TextSecondary) } },
    )
}

@Composable
private fun FolderNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(tr("Название папки"), color = LeanColors.TextTertiary) },
                shape = LeanCorner.Input,
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) {
                Text(tr("Сохранить"), color = LeanColors.Accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена"), color = LeanColors.TextSecondary) } },
    )
}

@Composable
private fun MoveToFolderDialog(
    folders: List<Folder>,
    currentFolderId: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onCreateNew: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Переместить в папку")) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                FolderPickRow(tr("Без папки"), selected = currentFolderId.isEmpty()) { onPick("") }
                folders.forEach { folder ->
                    FolderPickRow(folder.name, selected = folder.id == currentFolderId) { onPick(folder.id) }
                }
                TextButton(onClick = onCreateNew, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Создать папку"), color = LeanColors.Accent)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена"), color = LeanColors.TextSecondary) } },
    )
}

@Composable
private fun FolderPickRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Text(label, style = LeanType.rowTitle, color = LeanColors.TextPrimary, modifier = Modifier.weight(1f))
        if (selected) {
            LeanIconImage(LeanIcon.Check, tint = LeanColors.Accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun RenameServerDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Переименовать сервер")) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(tr("Название"), color = LeanColors.TextTertiary) },
                shape = LeanCorner.Input,
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }) { Text(tr("Сохранить"), color = LeanColors.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена"), color = LeanColors.TextSecondary) } },
    )
}

@Composable
private fun AwgTuneDialog(
    initial: com.th3web.lean.data.model.AmneziaParams?,
    onDismiss: () -> Unit,
    onApply: (com.th3web.lean.data.model.AmneziaParams?) -> Unit,
) {
    var on by remember { mutableStateOf(initial != null) }
    fun ns(i: Int) = if (i == 0) "" else i.toString()
    var jc by remember { mutableStateOf(ns(initial?.jc ?: 0)) }
    var jmin by remember { mutableStateOf(ns(initial?.jmin ?: 0)) }
    var jmax by remember { mutableStateOf(ns(initial?.jmax ?: 0)) }
    var s1 by remember { mutableStateOf(ns(initial?.s1 ?: 0)) }
    var s2 by remember { mutableStateOf(ns(initial?.s2 ?: 0)) }
    var h1 by remember { mutableStateOf(initial?.h1 ?: "") }
    var h2 by remember { mutableStateOf(initial?.h2 ?: "") }
    var h3 by remember { mutableStateOf(initial?.h3 ?: "") }
    var h4 by remember { mutableStateOf(initial?.h4 ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Настроить AmneziaWG")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Режим AmneziaWG"), modifier = Modifier.weight(1f), color = LeanColors.TextPrimary)
                    Switch(checked = on, onCheckedChange = { on = it })
                }
                Text(
                    tr(AWG_EDITOR_DESCRIPTION),
                    style = MaterialTheme.typography.bodySmall,
                    color = LeanColors.TextTertiary,
                )
                if (on) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { jc = "4"; jmin = "40"; jmax = "70" }) {
                        Text(tr("Пресет: обход DPI (junk)"), color = LeanColors.Accent)
                    }
                    AwgField("Jc", jc) { jc = it }
                    AwgField("Jmin", jmin) { jmin = it }
                    AwgField("Jmax", jmax) { jmax = it }
                    AwgField("S1", s1) { s1 = it }
                    AwgField("S2", s2) { s2 = it }
                    AwgField("H1", h1) { h1 = it }
                    AwgField("H2", h2) { h2 = it }
                    AwgField("H3", h3) { h3 = it }
                    AwgField("H4", h4) { h4 = it }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (!on) {
                    onApply(null)
                } else {
                    onApply(
                        com.th3web.lean.data.model.AmneziaParams(
                            jc = jc.toIntOrNull() ?: 0,
                            jmin = jmin.toIntOrNull() ?: 0,
                            jmax = jmax.toIntOrNull() ?: 0,
                            s1 = s1.toIntOrNull() ?: 0,
                            s2 = s2.toIntOrNull() ?: 0,
                            s3 = initial?.s3 ?: 0,
                            s4 = initial?.s4 ?: 0,
                            h1 = h1.trim(), h2 = h2.trim(), h3 = h3.trim(), h4 = h4.trim(),
                            i1 = initial?.i1 ?: "", i2 = initial?.i2 ?: "", i3 = initial?.i3 ?: "",
                            i4 = initial?.i4 ?: "", i5 = initial?.i5 ?: "",
                        ),
                    )
                }
            }) { Text(tr("Применить"), color = LeanColors.Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена"), color = LeanColors.TextSecondary) } },
    )
}

@Composable
private fun AwgField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        shape = LeanCorner.Input,
    )
}

@Composable
private fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
    )
}

private const val SUPPORTED_LINK_SCHEMES =
    "vless · vmess · trojan · ss · hysteria2 · tuic · naive · mieru · olcrtc"

private const val MAX_CONCURRENT_TRANSFERS = 3

@Composable
private fun FolderCard(
    modifier: Modifier = Modifier,
    name: String,
    count: Int,
    expanded: Boolean,
    pinging: Boolean,
    onToggleExpanded: () -> Unit,
    onPing: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onToggleExpanded)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        LeanIconImage(
            LeanIcon.Layers,
            tint = LeanColors.Accent,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = LeanType.rowTitle, color = LeanColors.TextPrimary)
            Text(
                tr("%d подписок").format(count),
                style = LeanType.meta,
                color = LeanColors.TextSecondary,
            )
        }
        IconButton(onClick = onPing) {
            PingGlyph(pinging)
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                LeanIconImage(LeanIcon.Dots, tint = LeanColors.TextSecondary, modifier = Modifier.size(20.dp))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(tr("Переименовать")) },
                    onClick = { menuOpen = false; onRename() },
                )
                DropdownMenuItem(
                    text = { Text(tr("Удалить папку"), color = scheme.error) },
                    onClick = { menuOpen = false; onDelete() },
                )
            }
        }
        val chevron by animateFloatAsState(
            targetValue = if (expanded) 90f else -90f,
            animationSpec = LeanMotion.tween(200),
            label = "folder-chevron",
        )
        LeanIconImage(
            LeanIcon.Chev,
            tint = LeanColors.TextTertiary,
            modifier = Modifier.size(16.dp).rotate(chevron),
        )
    }
}
