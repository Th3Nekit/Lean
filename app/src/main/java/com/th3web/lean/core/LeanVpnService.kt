package com.th3web.lean.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.Network
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.io.FileDescriptor
import java.io.IOException
import java.net.InetAddress
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import libcore.Libcore
import com.th3web.lean.LeanApp
import com.th3web.lean.MainActivity
import com.th3web.lean.R
import com.th3web.lean.awg.JniAmneziaWgNative
import com.th3web.lean.core.awg.AwgConfigAdapter
import com.th3web.lean.core.awg.AwgEngine
import com.th3web.lean.core.awg.AwgNativeLog
import com.th3web.lean.core.awg.AwgPublicationSnapshot
import com.th3web.lean.core.awg.AwgSessionObserver
import com.th3web.lean.core.awg.AwgTunnelSession
import com.th3web.lean.core.awg.EngineSelector
import com.th3web.lean.core.awg.GenerationGuardedAwgPublisher
import com.th3web.lean.core.awg.SelectedNetworkEndpointResolver
import com.th3web.lean.core.connection.ConnectionCommand
import com.th3web.lean.core.connection.ConnectionCoordinator
import com.th3web.lean.core.connection.DesiredConnection
import com.th3web.lean.core.connection.ServiceStatePublisher
import com.th3web.lean.core.connection.ServiceStateTarget
import com.th3web.lean.core.engine.ActiveNativeService
import com.th3web.lean.core.engine.EngineConfig
import com.th3web.lean.core.engine.LibcoreNekoCore
import com.th3web.lean.core.engine.NativeServiceBridge
import com.th3web.lean.core.engine.NekoEngine
import com.th3web.lean.core.engine.NekoNativeRuntime
import com.th3web.lean.core.engine.NekoSessionObserver
import com.th3web.lean.core.engine.NekoTunnelSession
import com.th3web.lean.core.engine.TrafficAccumulator
import com.th3web.lean.core.network.DefaultNetworkTransition
import com.th3web.lean.data.net.PhysicalNetwork
import com.th3web.lean.data.net.ProbeRoute
import com.th3web.lean.core.plugin.PluginBinding
import com.th3web.lean.core.plugin.PluginSession
import com.th3web.lean.core.root.RootCapture
import com.th3web.lean.core.tun.AwgTunSpec
import com.th3web.lean.core.tun.TunRuntimePolicy
import com.th3web.lean.core.tun.VpnTunController
import com.th3web.lean.data.Settings
import com.th3web.lean.data.AutoPick
import com.th3web.lean.data.SettingsDefaults
import com.th3web.lean.data.net.ConnectionChecker
import com.th3web.lean.data.net.ProbeRouteLost
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.resolveProfileSelection
import com.th3web.lean.ui.formatBytes
import com.th3web.lean.ui.tr

internal fun isExplicitVpnStartAction(action: String?): Boolean =
    action == LeanVpnService.ACTION_START

internal fun isSystemVpnStart(action: String?): Boolean = action !in LEAN_VPN_ACTIONS

private val LEAN_VPN_ACTIONS = setOf(
    LeanVpnService.ACTION_START,
    LeanVpnService.ACTION_STOP,
    LeanVpnService.ACTION_PAUSE,
)

class LeanVpnService : VpnService(), NativeServiceBridge {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val networkMonitor by lazy { DefaultNetworkMonitor(this) }
    private val tunController by lazy { VpnTunController(this) }

    @Volatile private var activeGeneration = 0L
    @Volatile private var activeSettings: Settings? = null

    @Volatile private var dozePauseEnabled: Boolean = false

    @Volatile private var wakeLockEnabled: Boolean = true

    @Volatile private var activeProxyPort: Int = 0

    private val dozePause = DozePause(
        box = { activeBox },
        enabled = { dozePauseEnabled },
        onWake = { onDeviceWake(fromDoze = true) },
    )

    private val tunnelWakeLock by lazy { TunnelWakeLock(this) { wakeLockEnabled } }

    private val outageLog by lazy { TunnelOutageLog(this, servicePrefs) }

    private var idleReceiver: BroadcastReceiver? = null
    private var removeForegroundListener: (() -> Unit)? = null
    @Volatile private var activeUsesNeko = false
    @Volatile private var statusClient: CoreStatusClient? = null

    @Volatile private var activeBox: com.th3web.lean.core.engine.NekoBox? = null

    private val servicePrefs by lazy {
        getSharedPreferences(SERVICE_PREFS, Context.MODE_PRIVATE)
    }
    @Volatile private var serviceDestroyed = false
    @Volatile private var lastStartId = 0
    @Volatile private var connectedName: String? = null

    @Volatile private var activeProfileId: String? = null
    @Volatile private var connectedAtMillis = 0L

    @Volatile private var connectRequestedAtMillis = 0L

    @Volatile private var stopRequestedAtMillis = 0L

    @Volatile private var configMs = 0L
    @Volatile private var tunMs = 0L
    @Volatile private var helpersMs = 0L
    @Volatile private var showSpeed = true
    @Volatile private var notifJob: Job? = null

    private val statePublisher by lazy {
        ServiceStatePublisher(
            object : ServiceStateTarget {
                override fun setState(state: VpnState) {
                    if (state is VpnState.Stopping) stopNotificationUpdates()
                    CoreManager.setState(state)
                }

                override fun clearTraffic() = CoreManager.setTraffic(TrafficStats())
                override fun clearGroups() = CoreManager.setGroups(emptyList())

                override fun showConnectingNotification() {
                    stopNotificationUpdates()
                    startForegroundCompat(notification(getString(R.string.notif_connecting)))
                }

                override fun showConnectedNotification(profileId: String) {
                    servicePrefs.edit().putInt(KEY_SYSTEM_START_STREAK, 0).apply()
                    startNotificationUpdates()
                }

                override fun removeForeground() {
                    stopNotificationUpdates()
                    if (failoverJob?.isActive == true) return
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    val id = lastStartId
                    if (id > 0) stopSelf(id) else stopSelf()
                }
            },
        )
    }

    private val awgNative = JniAmneziaWgNative()

    private val pluginSession by lazy {
        PluginSession(this, onPluginRestarted = ::onPluginProcessRestarted)
    }

    private val rootCapture by lazy { RootCapture.get(this) }
    @Volatile private var rootPorts: SingBoxConfig.RootPorts? = null

    private var pluginBindings: List<PluginBinding> = emptyList()

    private val tunnelSession = object : NekoTunnelSession {
        override fun begin(generation: Long, config: EngineConfig) {
            check(!serviceDestroyed) { "VPN service destroyed" }
            check(activeGeneration == 0L) { "Previous VPN generation is still active" }
            val policy = requireNotNull(config.tunnelPolicy)
            val beganAt = System.currentTimeMillis()
            try {
                tunController.begin(generation, policy)
                activeGeneration = generation
                activeUsesNeko = true
                ActiveNativeService.install(this@LeanVpnService)
                tunController.setUnderlyingNetwork(generation, networkMonitor.currentNetwork())
                tunMs = System.currentTimeMillis() - beganAt
                startPluginHelpers(generation, config)
                helpersMs = System.currentTimeMillis() - beganAt - tunMs
            } catch (error: Throwable) {
                runCatching { pluginSession.stopAll() }
                ActiveNativeService.uninstall(this@LeanVpnService)
                runCatching { tunController.closeGeneration(generation) }
                activeGeneration = 0L
                activeUsesNeko = false
                throw error
            }
        }

        override fun close(generation: Long) {
            if (activeGeneration != generation) return
            val enteredAt = System.currentTimeMillis()
            runCatching { pluginSession.stopAll() }
            val helpersTook = System.currentTimeMillis() - enteredAt
            ActiveNativeService.uninstall(this@LeanVpnService)
            activeGeneration = 0L
            activeUsesNeko = false
            tunController.closeGeneration(generation)
            val tunTook = System.currentTimeMillis() - enteredAt - helpersTook
            reportStopTiming(enteredAt, helpersTook, tunTook)
            activeSettings = null
            rootPorts = null
            connectedName = null
            CoreManager.setConnectedSince(0L)
            CoreManager.setProtectHook(null)
        }
    }

    private val awgTunnelSession = object : AwgTunnelSession {
        override fun prepareNetwork(
            generation: Long,
            policy: TunRuntimePolicy,
            networkToken: Any,
        ): Boolean {
            check(!serviceDestroyed) { "VPN service destroyed" }
            val network = networkToken as? Network
                ?: throw IllegalArgumentException("Некорректная физическая сеть AmneziaWG")
            try {
                return networkMonitor.withCurrentNetwork(network) {
                    check(activeGeneration == 0L) {
                        "Previous VPN generation is still active"
                    }
                    tunController.begin(generation, policy)
                    activeGeneration = generation
                    activeUsesNeko = false
                    tunController.setUnderlyingNetwork(generation, network)
                }
            } catch (error: Throwable) {
                if (activeGeneration == generation) {
                    runCatching { tunController.closeGeneration(generation) }
                    activeGeneration = 0L
                    activeUsesNeko = false
                }
                throw error
            }
        }

        override fun establishAndDetach(generation: Long, spec: AwgTunSpec): Int {
            check(activeGeneration == generation) { "AmneziaWG generation is stale" }
            return tunController.openAwgTun(generation, spec)
        }

        override fun closeDetachedFd(generation: Long, fd: Int) {
            tunController.closeDetachedFd(generation, fd)
        }

        override fun close(generation: Long) {
            if (activeGeneration != generation) return
            activeGeneration = 0L
            activeUsesNeko = false
            tunController.closeGeneration(generation)
            activeSettings = null
            connectedName = null
            CoreManager.setConnectedSince(0L)
            CoreManager.setProtectHook(null)
        }
    }

    private val coordinator: ConnectionCoordinator by lazy {
        val neko = NekoEngine(
            profileProvider = ::resolveProfiles,
            configProvider = ::buildEngineConfig,
            core = LibcoreNekoCore(this),
            generationIsCurrent = ::isGenerationCurrent,
            tunnel = tunnelSession,
            onStarted = ::onEngineStarted,
            discardCoreCache = ::discardCoreCache,
        )
        val awg = AwgEngine(
            policyProvider = ::loadTunPolicy,
            adapter = AwgConfigAdapter(),
            endpointResolver = SelectedNetworkEndpointResolver<Network>(
                networkProvider = ::awaitPhysicalNetwork,
                lookup = { network, host -> network.getAllByName(host).toList() },
                timeoutMs = AWG_NETWORK_TIMEOUT_MS,
            ),
            native = awgNative,
            generationIsCurrent = ::isGenerationCurrent,
            tunnel = awgTunnelSession,
            protectSocket = { fd -> protect(fd) },
            onStarted = ::onAwgStarted,
            onProgress = CoreManager::appendLog,
            nativeLog = AwgNativeLog()::tail,
        )
        ConnectionCoordinator(
            scope,
            EngineSelector(::resolveProfiles, neko, awg),
            statePublisher,
            ::logConnectionFailure,
        )
    }

    private val awgStartPublisher by lazy {
        val settingsRepository = LeanApp.instance.settings
        GenerationGuardedAwgPublisher(
            generationIsCurrent = coordinator::isCurrentGeneration,
            loadSnapshot = {
                val settings = settingsRepository.flow.first()
                AwgPublicationSnapshot(settings, settings.selectedProfileId)
            },
            writeSelectedProfileOwned = settingsRepository::writeSelectedProfileOwned,
            restoreSelectedProfileIfOwned = settingsRepository::restoreSelectedProfileIfOwned,
            commitIfCurrent = coordinator::commitIfCurrentGeneration,
        )
    }

    private fun reportStopTiming(enteredAt: Long, helpersTook: Long, tunTook: Long) {
        val requested = stopRequestedAtMillis
        if (requested == 0L) return
        stopRequestedAtMillis = 0L
        val total = System.currentTimeMillis() - requested
        CoreManager.appendLog(
            tr("  остановка заняла %s с (ядро %s · помощники %s · туннель %s)").format(
                seconds(total),
                seconds((enteredAt - requested).coerceAtLeast(0L)),
                seconds(helpersTook),
                seconds(tunTook),
            ),
        )
    }

    private fun seconds(millis: Long): String = "%.1f".format(millis / 1000.0)

    private fun isGenerationCurrent(generation: Long): Boolean =
        coordinator.isCurrentGeneration(generation)

    private val failoverRound = FailoverPolicy.Round()
    @Volatile private var requestedGeneration = 0L
    @Volatile private var failoverJob: Job? = null

    @Volatile private var networkRuleJob: Job? = null

    @Volatile private var recoveryRestUntil = 0L

    @Synchronized
    private fun resetFailover() {
        failoverJob?.cancel()
        failoverJob = null
        failoverRound.reset()
        recoveryRestUntil = 0L
    }

    @Synchronized
    private fun onConnectionFailed(allowRecovery: Boolean = false) {
        val currentSettings = LeanApp.instance.settings.state.value
        val autoFailover = currentSettings.autoFailover
        val autoRecover = currentSettings.autoRecover
        if (!autoFailover && !(allowRecovery && autoRecover)) return
        if (failoverJob?.isActive == true) return
        if (allowRecovery && SystemClock.elapsedRealtime() < recoveryRestUntil) return
        val current = activeProfileId ?: return
        val generation = requestedGeneration
        if (!coordinator.isCurrentGeneration(generation)) return
        val profiles = LeanApp.instance.profiles.state.value.profiles
        val move = failoverRound.next(current, if (autoFailover) profiles else emptyList())
        val wait = FailoverPolicy.delayMs(failoverRound.attempts)
        failoverJob = scope.launch {
            delay(wait)
            if (serviceDestroyed || !coordinator.isCurrentGeneration(generation)) return@launch
            val latestSettings = LeanApp.instance.settings.state.value
            val failoverEnabled = latestSettings.autoFailover
            val recoverEnabled = latestSettings.autoRecover
            if (!failoverEnabled && !(allowRecovery && recoverEnabled)) {
                if (CoreManager.state.value is VpnState.Error) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return@launch
            }
            when (move) {
                is FailoverPolicy.Move.Retry -> {
                    CoreManager.appendLog(tr("↻ повтор подключения после неудачной проверки"))
                    coordinator.submit(
                        DesiredConnection.Running(profileId = move.profileId, restart = true),
                    )
                }
                is FailoverPolicy.Move.Switch -> {
                    if (!failoverEnabled) return@launch
                    val name = profiles.firstOrNull { it.id == move.to }?.name.orEmpty()
                    CoreManager.appendLog(tr("↻ автопереключение: переход на «%s»").format(name))
                    coordinator.submit(DesiredConnection.Running(profileId = move.to))
                }
                FailoverPolicy.Move.Stop -> {
                    if (allowRecovery && recoverEnabled) {
                        CoreManager.appendLog(tr("⚠ восстановить пока не удалось — туннель оставлен, проверки продолжаются"))
                        recoveryRestUntil = SystemClock.elapsedRealtime() + RECOVERY_PAUSE_MS
                        failoverRound.reset()
                    } else {
                        CoreManager.appendLog(tr("✖ попытки восстановления закончились — выберите сервер вручную"))
                        resetFailover()
                        coordinator.submit(DesiredConnection.Stopped)
                    }
                }
            }
        }
    }

    private fun recoverUnhealthyProfile(generation: Long) {
        if (serviceDestroyed || !coordinator.isCurrentGeneration(generation)) return
        if (networkMonitor.currentNetwork() == null || dozePause.paused) return
        onConnectionFailed(allowRecovery = true)
    }

    private fun discardCoreCache(): Boolean {
        val removed = CORE_CACHE_FILES
            .map { java.io.File(filesDir, it) }
            .filter { it.exists() }
            .count { it.delete() }
        if (removed > 0) {
            Log.w(TAG, "Core cache looked corrupt; removed $removed file(s), retrying start")
            CoreManager.appendLog(tr("⚠ Кэш ядра был повреждён — очищен, повтор запуска"))
        }
        return removed > 0
    }

    private fun logConnectionFailure(error: Throwable) {
        CoreManager.appendLog(tr("✖ Ошибка подключения"))
        onConnectionFailed()
        NativeLogTail(java.io.File(cacheDir, "neko.log"))
            .readLastLines(MAX_CONNECTION_ERROR_LOG_LINES)
            .forEach(CoreManager::appendLog)
        error.stackTraceToString()
            .lineSequence()
            .take(MAX_CONNECTION_ERROR_LOG_LINES)
            .map(CoreStatusLogSanitizer::sanitize)
            .forEach(CoreManager::appendLog)
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { setShowBadge(false) }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        scope.launch(Dispatchers.IO) {
            runCatching { outageLog.reportPreviousOutage() }
            trimCoreLog()
        }
        networkMonitor.start { network, transition ->
            val generation = activeGeneration
            if (generation != 0L) handleDefaultNetwork(generation, network, transition)
        }
        startIdleWatch()
        removeForegroundListener = LeanForeground.addListener { visible ->
            if (visible && !serviceDestroyed) {
                refreshConnectedNotification()
                statusClient?.onForegroundResumed()
            }
        }
        scope.launch(Dispatchers.IO) { runCatching { rootCapture.clearStale() } }
        scope.launch {
            LeanApp.instance.settings.flow
                .map { it.dozePause }
                .distinctUntilChanged()
                .collect { enabled ->
                    dozePauseEnabled = enabled
                    dozePause.settingChanged()
                }
        }
        scope.launch {
            LeanApp.instance.settings.flow
                .map { it.wakeLock }
                .distinctUntilChanged()
                .collect { enabled ->
                    wakeLockEnabled = enabled
                    tunnelWakeLock.settingChanged()
                }
        }
    }

    private fun startIdleWatch() {
        if (idleReceiver != null) return
        val listener = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED -> {
                        val idle = deviceIsIdle()
                        val wasPaused = dozePause.paused
                        dozePause.idleChanged(idle)
                        if (!idle && !wasPaused) onDeviceWake(fromDoze = true)
                    }
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                        refreshConnectedNotification()
                        onDeviceWake(fromDoze = false)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
            }
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(listener, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(listener, filter)
            }
        }.onSuccess { idleReceiver = listener }
    }

    private fun onDeviceWake(fromDoze: Boolean) {
        val generation = activeGeneration
        if (serviceDestroyed || generation == 0L || !coordinator.isCurrentGeneration(generation)) return
        tunnelWakeLock.ensureHeld()
        scope.launch(Dispatchers.IO) {
            if (serviceDestroyed || activeGeneration != generation || !coordinator.isCurrentGeneration(generation)) {
                return@launch
            }
            runCatching { tunController.setUnderlyingNetwork(generation, networkMonitor.currentNetwork()) }
            statusClient?.onWakeFromIdle(forceProbe = fromDoze)
        }
    }

    private fun onPluginProcessRestarted() {
        val generation = activeGeneration
        if (serviceDestroyed || generation == 0L || !activeUsesNeko || !coordinator.isCurrentGeneration(generation)) {
            return
        }
        scope.launch(Dispatchers.IO) {
            if (serviceDestroyed || activeGeneration != generation || !activeUsesNeko) return@launch
            runCatching { activeBox?.resetNetwork() }
        }
    }

    private fun isDeviceInteractive(): Boolean = runCatching {
        getSystemService(PowerManager::class.java)?.isInteractive != false
    }.getOrDefault(true)

    private fun startForegroundCompat(notif: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    private fun deviceIsIdle(): Boolean = runCatching {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            getSystemService(PowerManager::class.java)?.isDeviceIdleMode == true
    }.getOrDefault(false)

    private fun trimCoreLog() {
        if (NekoNativeRuntime.isInitialized) return
        runCatching {
            val freed = NativeLogTail(java.io.File(cacheDir, "neko.log"))
                .trimTo(CORE_LOG_MAX_BYTES, CORE_LOG_KEEP_BYTES)
            if (freed > 0) Log.i(TAG, "Trimmed neko.log, reclaimed $freed bytes")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (serviceDestroyed) return START_NOT_STICKY
        lastStartId = startId
        val action = intent?.action
        if (isSystemVpnStart(action)) return startFromSystem()
        val desired = when {
            isExplicitVpnStartAction(action) -> {
                connectRequestedAtMillis = System.currentTimeMillis()
                CoreManager.appendLog(tr("… Запуск подключения"))
                resetFailover()
                DesiredConnection.Running(
                    profileId = resolveProfileSelection(
                        savedId = intent?.getStringExtra(EXTRA_PROFILE_ID)
                            ?: LeanApp.instance.settings.state.value.selectedProfileId,
                        profiles = LeanApp.instance.profiles.state.value.profiles,
                    )
                        ?: "",
                    restart = intent?.getBooleanExtra(EXTRA_RESTART, false) == true,
                )
            }
            action == ACTION_PAUSE -> {
                stopRequestedAtMillis = System.currentTimeMillis()
                CoreManager.appendLog(tr("⏸ приостановлено"))
                outageLog.sessionEndedCleanly()
                resetFailover()
                DesiredConnection.Stopped
            }
            else -> {
                stopRequestedAtMillis = System.currentTimeMillis()
                if (action == ACTION_STOP) CoreManager.appendLog(tr("■ Остановка подключения"))
                outageLog.sessionEndedCleanly()
                resetFailover()
                DesiredConnection.Stopped
            }
        }
        coordinator.submit(desired)
        return if (desired is DesiredConnection.Running) START_STICKY else START_NOT_STICKY
    }

    private fun startFromSystem(): Int {
        val now = System.currentTimeMillis()
        val previous = servicePrefs.getLong(KEY_LAST_SYSTEM_START, 0L)
        val streak = if (now - previous <= SYSTEM_START_WINDOW_MS) {
            servicePrefs.getInt(KEY_SYSTEM_START_STREAK, 0) + 1
        } else {
            1
        }
        servicePrefs.edit()
            .putLong(KEY_LAST_SYSTEM_START, now)
            .putInt(KEY_SYSTEM_START_STREAK, streak)
            .apply()
        if (streak > MAX_SYSTEM_START_STREAK_HARD) {
            CoreManager.appendLog(
                tr("✖ подключение падало %d раз подряд — автозапуск остановлен, включите вручную")
                    .format(streak - 1),
            )
            outageLog.sessionEndedCleanly()
            stopSelf()
            return START_NOT_STICKY
        }
        val backoffMs = if (streak > MAX_SYSTEM_START_STREAK) {
            SYSTEM_START_BACKOFF_BASE_MS shl (streak - MAX_SYSTEM_START_STREAK - 1).coerceAtMost(3)
        } else {
            0L
        }
        if (backoffMs > 0) {
            CoreManager.appendLog(
                tr("⚠ подключение падало %d раза подряд — повтор через %d с")
                    .format(streak - 1, backoffMs / 1_000),
            )
        }
        CoreManager.appendLog(tr("… Запуск подключения системой (always-on / восстановление)"))
        runCatching {
            startForegroundCompat(notification(getString(R.string.notif_connecting)))
        }.onFailure {
            CoreManager.appendLog(tr("✖ система не дала показать уведомление: %s").format(it.message.orEmpty()))
            stopSelf()
            return START_NOT_STICKY
        }
        resetFailover()
        scope.launch {
            if (backoffMs > 0) delay(backoffMs)
            if (serviceDestroyed) return@launch
            val settings = LeanApp.instance.settings.flow.first()
            val profiles = LeanApp.instance.profiles.state.value.profiles
            val profileId = resolveProfileSelection(settings.selectedProfileId, profiles)
            if (profileId.isNullOrEmpty()) {
                CoreManager.appendLog(tr("✖ нечего подключать: список серверов пуст"))
                coordinator.submit(DesiredConnection.Stopped)
                return@launch
            }
            coordinator.submit(DesiredConnection.Running(profileId = profileId))
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!serviceDestroyed && activeGeneration != 0L) {
            tunnelWakeLock.ensureHeld()
        }
    }

    override fun onRevoke() {
        CoreManager.appendLog(tr("⚠ VPN отозван системой"))
        CoreManager.appendLog(
            tr("  причина обычно одна: другое VPN-приложение заняло туннель или сменился always-on VPN"),
        )
        outageLog.sessionEndedCleanly()
        if (!serviceDestroyed) coordinator.submit(DesiredConnection.Stopped)
    }

    override fun onDestroy() {
        serviceDestroyed = true
        statePublisher.onDestroyed()
        val wasActive = ActiveNativeService.currentOrNull() === this
        ActiveNativeService.uninstall(this)
        val status = statusClient
        statusClient = null
        val portToUnregister = activeProxyPort
        activeProxyPort = 0
        if (portToUnregister != 0) LocalProxyAuth.unregisterPort(portToUnregister)
        val hadRootCapture = rootCapture.active
        if (wasActive || hadRootCapture) CoreManager.setTunnelProxy(null)
        idleReceiver?.let { receiver ->
            idleReceiver = null
            runCatching { unregisterReceiver(receiver) }
        }
        removeForegroundListener?.let { remove ->
            removeForegroundListener = null
            runCatching { remove() }
        }
        resetFailover()
        if (wasActive) {
            CoreManager.setConnectedSince(0L)
            CoreManager.setProtectHook(null)
        }
        runCatching { tunnelWakeLock.sessionStopped() }
        Thread({ releaseAfterDestroy(status, hadRootCapture) }, "lean-service-teardown").start()
        super.onDestroy()
    }

    private fun releaseAfterDestroy(status: CoreStatusClient?, hadRootCapture: Boolean) {
        runBlocking {
            withTimeoutOrNull(DESTROY_DRAIN_TIMEOUT_MS) {
                runCatching { coordinator.shutdown() }
            }
            withTimeoutOrNull(DESTROY_DRAIN_TIMEOUT_MS) {
                runCatching { status?.close() }
            }
        }
        runCatching { pluginSession.stopAll() }
        if (hadRootCapture) runCatching { rootCapture.stop() }
        runCatching { networkMonitor.close() }
        runCatching { tunController.close() }
        runCatching { tunnelWakeLock.sessionStopped() }
        scope.cancel()
    }

    override fun openTun(tunJson: String, platformOptionsJson: String): Long {
        val generation = activeGeneration
        check(generation != 0L && coordinator.isCurrentGeneration(generation)) {
            "Native TUN request belongs to a stale generation"
        }
        return tunController.openTun(generation, tunJson, platformOptionsJson)
    }

    override fun protectSocket(fd: Int) {
        val ok = runCatching { protect(fd) }.getOrDefault(false)
        if (ok) return
        if (!bindSocketToPhysical(fd)) {
            Log.d(TAG, "protect($fd) failed — socket stays on the tunnel")
        }
    }

    private fun bindSocketToPhysical(fd: Int): Boolean {
        val physical = networkMonitor.currentNetwork()
        if (physical != null) {
            val bound = runCatching {
                ParcelFileDescriptor.fromFd(fd).use { physical.bindSocket(it.fileDescriptor) }
                true
            }.getOrDefault(false)
            if (bound) return true
        }
        return ProbeRoute.bindPastVpn(this, fd)
    }

    override fun currentNetwork(): Network? = networkMonitor.currentNetwork()

    override fun selectorChanged(tag: String, selected: String) {
        statusClient?.selectorChanged(tag, selected)
    }

    private suspend fun resolveProfiles(profileId: String): List<Profile> {
        val all = LeanApp.instance.profiles.state.value.profiles
        val known = all.filter(AutoPick::isAutoCompatible).associateBy { it.outbound }
        if (profileId == CoreManager.AUTO_PROFILE_ID) {
            val direct = all.filter(AutoPick::isAutoCompatible)
            if (direct.isNotEmpty()) return direct
            return all.filter { it.outbound is Outbound.Auto }
                .flatMap { AutoPick.expandAutoProfile(it, known) }
                .distinctBy { it.outbound }
                .ifEmpty { error(getString(R.string.error_no_profile)) }
        }
        val found = LeanApp.instance.profiles.findProfile(profileId)
            ?: error(getString(R.string.error_no_profile))
        if (found.outbound is Outbound.Auto) {
            return AutoPick.expandAutoProfile(found, known)
                .ifEmpty { error(getString(R.string.error_no_profile)) }
        }
        return listOf(found)
    }

    private suspend fun resolveProfiles(command: ConnectionCommand): List<Profile> {
        val desired = command.desired as? DesiredConnection.Running
            ?: throw IllegalArgumentException("Нельзя выбрать профиль для команды остановки")
        requestedGeneration = command.generation
        activeProfileId = desired.profileId
        return resolveProfiles(desired.profileId)
    }

    private suspend fun loadTunPolicy(): TunRuntimePolicy {
        val settings = LeanApp.instance.settings.flow.first()
        return settings.toTunRuntimePolicy()
    }

    private suspend fun buildEngineConfig(profileId: String): EngineConfig {
        val startedAt = System.currentTimeMillis()
        val app = LeanApp.instance
        val settings = app.settings.flow.first()
        val selected = if (profileId == CoreManager.AUTO_PROFILE_ID) null else app.profiles.findProfile(profileId)
        val autoOutbound = selected?.outbound as? Outbound.Auto
        val profiles = resolveProfiles(profileId)
        require(profiles.none { (it.outbound as? Outbound.WireGuard)?.awg != null })
        val connectedId = when {
            profileId == CoreManager.AUTO_PROFILE_ID -> CoreManager.AUTO_PROFILE_ID
            selected != null -> selected.id
            else -> profiles.single().id
        }
        val isAutoGroup = connectedId == CoreManager.AUTO_PROFILE_ID || autoOutbound != null
        pluginBindings = pluginSession.plan(profiles.map { it.id to it.outbound })
        val ports = if (SingBoxConfig.usesRootRedirect(settings)) rootCapture.allocatePorts() else null
        rootPorts = ports
        val config = SingBoxConfig.buildJson(
            profiles,
            settings,
            plugins = pluginBindings.associate {
                it.profileId to SingBoxConfig.PluginPorts(it.localPort, it.mappingPort)
            },
            rootPorts = ports,
            autoUrl = autoOutbound?.probeUrl.orEmpty(),
            autoInterval = autoOutbound?.probeInterval.orEmpty(),
        )
        activeSettings = settings
        activeProfileId = connectedId
        showSpeed = settings.showSpeedInNotification
        val label = when {
            connectedId == CoreManager.AUTO_PROFILE_ID -> tr("Авто · быстрейший")
            selected != null -> selected.name
            else -> profiles.single().name
        }
        connectedName = label
        configMs = System.currentTimeMillis() - startedAt
        return EngineConfig(
            profileId = connectedId,
            profiles = profiles,
            json = config,
            tunnelPolicy = settings.toTunRuntimePolicy(),
            isAutoGroup = isAutoGroup,
            displayName = label,
        )
    }

    private fun startPluginHelpers(generation: Long, config: EngineConfig) {
        if (pluginBindings.isEmpty()) return
        val byId = config.profiles.associateBy { it.id }
        val pairs = pluginBindings.mapNotNull { binding ->
            byId[binding.profileId]?.outbound?.let { binding to it }
        }
        val settings = activeSettings ?: LeanApp.instance.settings.state.value
        val failures = pluginSession.startAll(pairs, settings) { !isGenerationCurrent(generation) }
        check(isGenerationCurrent(generation)) { "VPN generation cancelled while starting plugins" }
        if (failures.isEmpty()) return

        val deadIds = failures.map { it.profileId }.toSet()
        val survivors = config.profiles.count { it.id !in deadIds }
        failures.forEach { CoreManager.appendLog("✖ ${it.reason}") }
        if (survivors > 0) {
            CoreManager.appendLog(
                tr("⚠ серверов отключено: %d, продолжаем на остальных (%d)")
                    .format(failures.size, survivors),
            )
            return
        }
        error(
            failures.joinToString("; ") { it.reason } +
                ". " + tr("Подключение отменено, чтобы туннель не поднялся пустым."),
        )
    }

    private fun onEngineStarted(
        generation: Long,
        box: com.th3web.lean.core.engine.NekoBox,
        config: EngineConfig,
    ): NekoSessionObserver {
        check(coordinator.isCurrentGeneration(generation))
        val settings = activeSettings ?: LeanApp.instance.settings.state.value
        val capture = rootPorts?.let { ports ->
            val warnings = rootCapture.start(settings, ports)
            LocalProxyAuth.registerPort(ports.probe)
            activeProxyPort = ports.probe
            CoreManager.setTunnelProxy(
                java.net.Proxy(
                    java.net.Proxy.Type.HTTP,
                    java.net.InetSocketAddress(LocalProxyAuth.LOOPBACK, ports.probe),
                ),
            )
            CoreManager.appendLog(tr("▶ без VPN: трафик приложений перехватывает iptables (root)"))
            warnings.forEach { warning ->
                CoreManager.appendLog(
                    when (warning) {
                        "ipv6-refused" -> tr("  IPv6 этих приложений закрыт — они перейдут на IPv4")
                        "no-apps" -> tr("  ⚠ в списке «Только выбранные» нет установленных приложений")
                        else -> tr("  ⚠ часть правил не встала (%s) — ядро это не остановит").format(warning)
                    },
                )
            }
            ports
        }
        var registeredProxyPort = capture?.probe ?: 0
        val proxyOnlyMode = capture == null && settings.serviceMode == SettingsDefaults.SERVICE_MODE_PROXY
        if (proxyOnlyMode) {
            val port = settings.proxyPort
            if (settings.proxyAuth) {
                val user = settings.proxyUser.ifBlank { LocalProxyAuth.USER }
                val secret = settings.proxyPassword.ifBlank { LocalProxyAuth.password }
                LocalProxyAuth.registerPort(port, user, secret)
                registeredProxyPort = port
                activeProxyPort = port
            }
            CoreManager.setTunnelProxy(
                java.net.Proxy(
                    java.net.Proxy.Type.HTTP,
                    java.net.InetSocketAddress(LocalProxyAuth.LOOPBACK, port),
                ),
            )
        }
        val status = CoreStatusClient(
            parentScope = scope,
            generation = generation,
            isCurrent = coordinator::isCurrentGeneration,
            box = box,
            profiles = config.profiles,
            cacheDir = cacheDir,
            healthCheckEnabled = {
                val current = LeanApp.instance.settings.state.value
                (current.autoRecover || current.autoFailover) &&
                    networkMonitor.currentNetwork() != null
            },
            corePaused = { dozePause.paused },
            requestRestart = { recoverUnhealthyProfile(generation) },
            verifyTransfer = { verifySustainedTransfer() },
            onHealthy = { onHealthyConnection(generation) },
            probeUrls = { ConnectionChecker.probeUrls(LeanApp.instance.settings.state.value.pingUrl) },
            isAutoGroup = config.isAutoGroup,
        )
        dozePauseEnabled = settings.dozePause
        wakeLockEnabled = settings.wakeLock
        statusClient = status
        activeBox = box
        dozePause.coreStarted(deviceIdle = deviceIsIdle())
        status.start(config.profileId)
        connectedAtMillis = System.currentTimeMillis()
        CoreManager.setConnectedSince(connectedAtMillis)
        tunnelWakeLock.sessionStarted()
        outageLog.sessionStarted(connectedName)
        CoreManager.setProtectHook(::protectRawFd, ::resolveProbeHost, ::protect)
        scope.launch { LeanApp.instance.settings.setSelectedProfile(config.profileId) }
        val description = when {
            config.profileId == CoreManager.AUTO_PROFILE_ID ->
                tr("▶ Авто · быстрейший (%d серверов)").format(config.profiles.size)
            config.isAutoGroup ->
                tr("▶ %s (Авто · %d серверов)").format(config.displayName, config.profiles.size)
            else -> {
                val profile = config.profiles.single()
                "▶ ${profile.name} (${profile.outbound.protocol})"
            }
        }
        CoreManager.appendLog(description)
        val requestedAt = connectRequestedAtMillis
        if (requestedAt != 0L) {
            connectRequestedAtMillis = 0L
            val total = (connectedAtMillis - requestedAt).coerceAtLeast(0L)
            val core = (total - configMs - tunMs - helpersMs).coerceAtLeast(0L)
            CoreManager.appendLog(
                tr("  подключение заняло %s с (конфиг %s · туннель %s · помощники %s · ядро %s)").format(
                    seconds(total), seconds(configMs), seconds(tunMs), seconds(helpersMs), seconds(core),
                ),
            )
        }
        return NekoSessionObserver {
            if (registeredProxyPort != 0) {
                LocalProxyAuth.unregisterPort(registeredProxyPort)
                if (activeProxyPort == registeredProxyPort) activeProxyPort = 0
            }
            if (capture != null) {
                CoreManager.setTunnelProxy(null)
                kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { rootCapture.stop() } }
            } else if (proxyOnlyMode) {
                CoreManager.setTunnelProxy(null)
            }
            if (statusClient === status) statusClient = null
            if (activeBox === box) {
                activeBox = null
                dozePause.coreStopped()
                tunnelWakeLock.sessionStopped()
            }
            status.close()
        }
    }

    private suspend fun onAwgStarted(
        generation: Long,
        profile: Profile,
        handle: Int,
    ): AwgSessionObserver =
        awgStartPublisher.publish(generation, profile.id) { settings ->
            activeSettings = settings
            activeProfileId = profile.id
            showSpeed = settings.showSpeedInNotification
            connectedName = profile.name
            connectedAtMillis = System.currentTimeMillis()
            CoreManager.setConnectedSince(connectedAtMillis)
            CoreManager.setProtectHook(::protectRawFd, ::resolveProbeHost, ::protect)
            dozePauseEnabled = settings.dozePause
            wakeLockEnabled = settings.wakeLock
            CoreManager.appendLog("▶ ${profile.name} (AmneziaWG)")
            tunnelWakeLock.sessionStarted()
            outageLog.sessionStarted(profile.name)
            val traffic = scope.launch { pollAwgTraffic(generation, handle) }
            val health = scope.launch { checkAwgHealth(generation) }
            AwgSessionObserver {
                traffic.cancel()
                health.cancel()
                tunnelWakeLock.sessionStopped()
            }
        }

    @Synchronized
    private fun onHealthyConnection(generation: Long) {
        if (serviceDestroyed || activeGeneration != generation ||
            !coordinator.isCurrentGeneration(generation) || failoverJob?.isActive == true
        ) return
        failoverRound.reset()
    }

    private suspend fun verifySustainedTransfer(): Boolean? {
        val connection = CoreManager.tunnelConnectionFactory(this)
        return when (ConnectionChecker.sustainedCheck(openConnection = connection)) {
            is ConnectionChecker.SustainedResult.Survived -> true
            ConnectionChecker.SustainedResult.Failed -> null
            is ConnectionChecker.SustainedResult.Torn -> {
                delay(TORN_CONFIRM_DELAY_MS)
                when (ConnectionChecker.sustainedCheck(openConnection = connection)) {
                    is ConnectionChecker.SustainedResult.Survived -> true
                    ConnectionChecker.SustainedResult.Failed -> null
                    is ConnectionChecker.SustainedResult.Torn -> false
                }
            }
        }
    }

    private suspend fun checkAwgHealth(generation: Long) {
        val health = TunnelHealthCheck()
        delay(8_000L)
        while (activeGeneration == generation && coordinator.isCurrentGeneration(generation)) {
            val settings = LeanApp.instance.settings.state.value
            if ((!settings.autoRecover && !settings.autoFailover) ||
                networkMonitor.currentNetwork() == null || (dozePauseEnabled && deviceIsIdle())
            ) {
                health.reset()
                delay(20_000L)
                continue
            }
            val connection = CoreManager.tunnelConnectionFactory(this)
            val reachable = ConnectionChecker.checkAny(settings.pingUrl, openConnection = connection)
            val survived = if (reachable !is ConnectionChecker.CheckResult.Ok) false else verifySustainedTransfer()
            if (activeGeneration != generation || !coordinator.isCurrentGeneration(generation)) return
            if (networkMonitor.currentNetwork() == null) {
                health.reset()
                delay(20_000L)
                continue
            }
            if (survived == null) {
                onHealthyConnection(generation)
                health.reset()
                delay(TunnelHealthCheck.IDLE_BEFORE_PROBE_MS)
                continue
            }
            if (survived) onHealthyConnection(generation)
            when (health.onProbe(survived)) {
                TunnelHealthCheck.Action.Reset ->
                    CoreManager.appendLog(tr("⚠ WARP: проверка передачи не пройдена, повтор проверки"))
                TunnelHealthCheck.Action.Restart -> {
                    CoreManager.appendLog(tr("⚠ WARP: повторные ошибки передачи, восстановление подключения"))
                    recoverUnhealthyProfile(generation)
                }
                TunnelHealthCheck.Action.None -> Unit
            }
            delay(if (!survived) TunnelHealthCheck.RETRY_AFTER_FAILURE_MS else if (LeanForeground.visible) {
                TunnelHealthCheck.IDLE_BEFORE_PROBE_MS
            } else {
                TunnelHealthCheck.IDLE_BEFORE_PROBE_IDLE_MS
            })
        }
    }

    private suspend fun pollAwgTraffic(generation: Long, handle: Int) {
        val accumulator = TrafficAccumulator(System.nanoTime())
        var lastRx = -1L
        var lastTx = -1L
        val verdictAt = System.nanoTime() + AWG_VERDICT_DELAY_MS * 1_000_000L
        var verdictGiven = false
        val startedAt = System.nanoTime()
        var lastRxGrowth = startedAt
        var stallReported = false
        while (activeGeneration == generation && coordinator.isCurrentGeneration(generation)) {
            val dump = runCatching { awgNative.getConfig(handle) }.getOrNull()
            val rx = sumUapiCounter(dump, "rx_bytes=")
            val tx = sumUapiCounter(dump, "tx_bytes=")
            if (rx >= 0 && tx >= 0) {
                val upDelta = if (lastTx in 0..tx) tx - lastTx else 0
                val downDelta = if (lastRx in 0..rx) rx - lastRx else 0
                lastRx = rx
                lastTx = tx
                val now = System.nanoTime()
                if (downDelta > 0) lastRxGrowth = now
                if (!stallReported && verdictGiven && rx > 0 &&
                    now - lastRxGrowth >= AWG_STALL_AFTER_MS * 1_000_000L
                ) {
                    stallReported = true
                    CoreManager.appendLog(
                        "AmneziaWG: ⚠ приём встал на %d Б через %d с после подключения"
                            .format(rx, (lastRxGrowth - startedAt) / 1_000_000_000L),
                    )
                }
                if (!verdictGiven && System.nanoTime() >= verdictAt) {
                    verdictGiven = true
                    CoreManager.appendLog(
                        when {
                            rx > 0 && tx > 0 -> "AmneziaWG: обмен идёт (↑%d ↓%d Б)".format(tx, rx)
                            tx > 0 -> "AmneziaWG: ⚠ отправлено %d Б, с сервера НЕ пришло ничего"
                                .format(tx)
                            else -> "AmneziaWG: ⚠ в туннель не ушло ни байта"
                        },
                    )
                }
                val sample = accumulator.add(upDelta, downDelta, System.nanoTime())
                CoreManager.setTraffic(
                    TrafficStats(
                        uplink = sample.uplink,
                        downlink = sample.downlink,
                        uplinkTotal = sample.uplinkTotal,
                        downlinkTotal = sample.downlinkTotal,
                    ),
                )
            }
            delay(
                if (LeanForeground.visible) {
                    AWG_TRAFFIC_INTERVAL_MS
                } else {
                    AWG_TRAFFIC_IDLE_INTERVAL_MS
                },
            )
        }
    }

    private fun sumUapiCounter(dump: String?, key: String): Long {
        if (dump.isNullOrEmpty()) return -1
        var total = -1L
        dump.lineSequence().forEach { line ->
            if (line.startsWith(key)) {
                val value = line.substringAfter('=').trim().toLongOrNull() ?: return@forEach
                total = (if (total < 0) 0L else total) + value
            }
        }
        return total
    }

    private suspend fun awaitPhysicalNetwork(): Network {
        while (true) {
            networkMonitor.currentNetwork()?.let { return it }
            delay(PHYSICAL_NETWORK_POLL_MS)
        }
    }

    private fun handleDefaultNetwork(
        generation: Long,
        network: Network?,
        transition: DefaultNetworkTransition?,
    ) {
        if (activeGeneration != generation || !coordinator.isCurrentGeneration(generation)) return
        runCatching { tunController.setUnderlyingNetwork(generation, network) }
            .onFailure { error ->
                CoreManager.appendLog(
                    tr("⚠ смена сети: %s").format(error.message ?: error.javaClass.simpleName),
                )
            }
        if (transition is DefaultNetworkTransition.Handover) {
            if (network != null) {
                recoveryRestUntil = 0L
                failoverRound.reset()
                tunnelWakeLock.ensureHeld()
            }
            statusClient?.onNetworkHandover()
        }
        if (activeUsesNeko &&
            transition is DefaultNetworkTransition.Handover &&
            activeSettings?.resetConnectionsOnNetworkChange == true
        ) {
            resetConnections(generation)
        }
        if (transition is DefaultNetworkTransition.Handover) applyNetworkRule(generation)
    }

    private fun applyNetworkRule(generation: Long) {
        if (activeSettings?.networkRules != true) return
        networkRuleJob?.cancel()
        networkRuleJob = scope.launch {
            delay(NETWORK_RULE_SETTLE_MS)
            if (activeGeneration != generation || !coordinator.isCurrentGeneration(generation)) return@launch
            val settings = activeSettings ?: return@launch
            val link = PhysicalNetwork.kindOf(this@LeanVpnService, networkMonitor.currentNetwork())
            val running = (CoreManager.state.value as? VpnState.Connected)?.profileId
            when (val action = NetworkRule.decide(settings, link, running)) {
                NetworkRule.Action.Stay -> Unit
                NetworkRule.Action.Disconnect -> {
                    CoreManager.appendLog(
                        tr("↻ сеть: %s — туннель здесь выключен по правилу")
                            .format(PhysicalNetwork.describe(this@LeanVpnService, networkMonitor.currentNetwork())),
                    )
                    CoreManager.disconnect(this@LeanVpnService)
                }
                is NetworkRule.Action.Switch -> {
                    CoreManager.appendLog(
                        tr("↻ сеть: %s — переключаю сервер по правилу")
                            .format(PhysicalNetwork.describe(this@LeanVpnService, networkMonitor.currentNetwork())),
                    )
                    CoreManager.connect(this@LeanVpnService, action.profileId, restart = true)
                }
            }
        }
    }

    private fun resetConnections(generation: Long) {
        fun reset() = runCatching {
            activeBox?.resetNetwork() ?: Libcore.resetAllConnections(true)
        }
            .onFailure { error ->
                CoreManager.appendLog(
                    tr("⚠ сброс соединений: %s").format(error.message ?: error.javaClass.simpleName),
                )
            }
        reset()
        scope.launch {
            delay(NETWORK_SETTLE_RESET_MS)
            if (activeGeneration == generation &&
                activeUsesNeko &&
                coordinator.isCurrentGeneration(generation)
            ) {
                reset()
            }
        }
    }

    private fun protectRawFd(fd: FileDescriptor) {
        ParcelFileDescriptor.dup(fd).use { duplicate ->
            if (!protect(duplicate.fd)) throw ProbeRouteLost()
        }
    }

    private fun resolveProbeHost(host: String): InetAddress {
        val physical = networkMonitor.currentNetwork() ?: throw ProbeRouteLost()
        return physical.getAllByName(host).firstOrNull() ?: throw IOException("Probe address unavailable")
    }

    private fun notification(text: String): Notification = baseBuilder().setContentText(text).build()

    private fun baseBuilder(): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setSmallIcon(R.drawable.ic_mono_mark)
            .setOngoing(true)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
    }

    private fun notificationSpeedLine(traffic: TrafficStats): String? =
        if (showSpeed) {
            "↓ ${formatBytes(traffic.downlink)}/s · ↑ ${formatBytes(traffic.uplink)}/s"
        } else {
            null
        }

    private fun connectedNotification(traffic: TrafficStats): Notification {
        val builder = baseBuilder()
            .setContentTitle(getString(R.string.notif_connected, connectedName.orEmpty()))
            .setWhen(connectedAtMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
        notificationSpeedLine(traffic)?.let(builder::setContentText)
        builder.addAction(0, tr("Пауза"), servicePendingIntent(ACTION_PAUSE, REQ_PAUSE))
        builder.addAction(0, tr("Отключить"), servicePendingIntent(ACTION_STOP, REQ_STOP))
        return builder.build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, LeanVpnService::class.java).apply { this.action = action }
        return PendingIntent.getService(this, requestCode, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun refreshConnectedNotification() {
        val generation = activeGeneration
        if (serviceDestroyed || generation == 0L || CoreManager.state.value !is VpnState.Connected) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(NOTIFICATION_ID, connectedNotification(CoreManager.traffic.value)) }
    }

    private fun startNotificationUpdates() {
        stopNotificationUpdates()
        val generation = activeGeneration
        if (serviceDestroyed || generation == 0L) return
        val manager = getSystemService(NotificationManager::class.java)
        val first = CoreManager.traffic.value
        manager.notify(NOTIFICATION_ID, connectedNotification(first))
        var shown = notificationSpeedLine(first)
        notifJob = scope.launch {
            CoreManager.traffic.collect { traffic ->
                if (serviceDestroyed || activeGeneration != generation) return@collect
                if (!LeanForeground.visible && !isDeviceInteractive()) return@collect
                val line = notificationSpeedLine(traffic)
                if (line == shown) return@collect
                shown = line
                manager.notify(NOTIFICATION_ID, connectedNotification(traffic))
            }
        }
    }

    private fun stopNotificationUpdates() {
        notifJob?.cancel()
        notifJob = null
    }

    companion object {
        private const val TAG = "LeanVpnService"
        const val ACTION_START = "com.th3web.lean.action.START"
        const val ACTION_STOP = "com.th3web.lean.action.STOP"
        const val ACTION_PAUSE = "com.th3web.lean.action.PAUSE"
        const val EXTRA_PROFILE_ID = "profile_id"

        const val EXTRA_RESTART = "restart"
        private const val CHANNEL_ID = "lean_vpn"
        private const val NOTIFICATION_ID = 0x1EA4
        private const val REQ_STOP = 1
        private const val REQ_PAUSE = 2
        private const val AWG_NETWORK_TIMEOUT_MS = 10_000L
        private const val MAX_CONNECTION_ERROR_LOG_LINES = 96
        private const val PHYSICAL_NETWORK_POLL_MS = 25L

        private val CORE_CACHE_FILES = listOf("cache.db", "cache.db.lock", "cache.db-wal")

        private const val NETWORK_SETTLE_RESET_MS = 4_000L

        private const val NETWORK_RULE_SETTLE_MS = 3_000L

        private const val RECOVERY_PAUSE_MS = 5L * 60 * 1_000
        private const val TORN_CONFIRM_DELAY_MS = 1_200L

        private const val AWG_TRAFFIC_INTERVAL_MS = 1_000L
        private const val AWG_VERDICT_DELAY_MS = 8_000L
        private const val AWG_STALL_AFTER_MS = 15_000L
        private const val AWG_TRAFFIC_IDLE_INTERVAL_MS = 10_000L

        private const val DESTROY_DRAIN_TIMEOUT_MS = 2_000L

        private const val CORE_LOG_MAX_BYTES = 2L * 1024 * 1024
        private const val CORE_LOG_KEEP_BYTES = 512L * 1024

        private const val SERVICE_PREFS = "lean_service"
        private const val KEY_LAST_SYSTEM_START = "last_system_start"
        private const val KEY_SYSTEM_START_STREAK = "system_start_streak"

        private const val SYSTEM_START_WINDOW_MS = 90_000L

        private const val MAX_SYSTEM_START_STREAK = 3

        private const val MAX_SYSTEM_START_STREAK_HARD = 8

        private const val SYSTEM_START_BACKOFF_BASE_MS = 30_000L
    }
}
