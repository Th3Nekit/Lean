package com.th3web.lean.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import com.th3web.lean.BuildConfig
import com.th3web.lean.core.LocalProxyAuth
import com.th3web.lean.data.net.CrashReporter

@JvmInline
internal value class SelectedProfileWriteToken(val revision: Long)

private val selectedProfileRevisionKey = longPreferencesKey("internal_selected_profile_revision")

@Serializable
enum class RoutingMode { RULE, GLOBAL, SELECTIVE }

@Serializable
enum class PerAppMode { OFF, INCLUDE, EXCLUDE }

@Serializable
data class Settings(
    val selectedProfileId: String? = null,
    val routingMode: RoutingMode = RoutingMode.RULE,
    val bypassLan: Boolean = true,
    val proxyIpAddresses: List<String> = BuildConfig.DEFAULT_PROXY_IP_ADDRESSES
        .split(",").map { it.trim() }.filter { it.isNotEmpty() },
    val ipv6: Boolean = SettingsDefaults.IPV6,
    val allowInsecure: Boolean = SettingsDefaults.ALLOW_INSECURE,
    val remoteDns: String = SettingsDefaults.REMOTE_DNS,
    val directDns: String = SettingsDefaults.DIRECT_DNS,
    val accentColor: Long = SettingsDefaults.ACCENT_LEGACY_DEFAULT,
    val themeMode: String = "dark",
    val language: String = "system",
    val perAppMode: PerAppMode = PerAppMode.OFF,
    val perAppPackages: Set<String> = emptySet(),
    @SerialName("per_app_resume") val perAppResume: PerAppMode = PerAppMode.EXCLUDE,
    val autoConnect: Boolean = false,
    @SerialName("auto_failover") val autoFailover: Boolean = false,
    val logLevel: String = SettingsDefaults.LOG_LEVEL,
    val killSwitch: Boolean = false,
    val dozePause: Boolean = false,
    val wakeLock: Boolean = true,
    val autoRecover: Boolean = true,
    val batteryWarningHidden: Boolean = false,
    val hwidHintHidden: Boolean = false,
    val mux: Boolean = false,
    val fragment: Boolean = false,
    val autoUpdate: Boolean = false,
    val checkAppUpdates: Boolean = BuildConfig.UPDATE_CHECK_DEFAULT,
    val sendHwid: Boolean = false,
    val pingProtocol: String = SettingsDefaults.PING_PROTOCOL,
    val pingUrl: String = SettingsDefaults.TEST_URL,
    val pingTimeoutMs: Int = SettingsDefaults.PROFILE_TEST_TIMEOUT_MS,
    val ipStrategy: String = SettingsDefaults.SERVER_DOMAIN_STRATEGY,
    val serverSort: String = "default",
    val pingOnLaunch: Boolean = true,
    val pingOnUpdate: Boolean = true,
    val bgRefreshMinutes: Int = 0,
    val showSpeedInNotification: Boolean = true,
    val userAgent: String = "",
    val wgMtu: Int = SettingsDefaults.WG_MTU,
    val appIcon: String = "default",
    val crashReporting: Boolean = false,
    val tcpFastOpen: Boolean = false,
    val utlsFingerprint: String = "chrome",
    val sniOverride: String = "",
    val ruDirect: Boolean = false,
    val customRuleSets: List<String> = emptyList(),
    @SerialName("service_mode") val serviceMode: String = SettingsDefaults.SERVICE_MODE,
    @SerialName("proxy_port") val proxyPort: Int = SettingsDefaults.PROXY_PORT,
    @SerialName("proxy_allow_lan") val proxyAllowLan: Boolean = SettingsDefaults.PROXY_ALLOW_LAN,
    @SerialName("proxy_auth") val proxyAuth: Boolean = SettingsDefaults.PROXY_AUTH,
    @SerialName("proxy_user") val proxyUser: String = SettingsDefaults.PROXY_USER,
    @SerialName("proxy_password") val proxyPassword: String = "",
    @SerialName("tun_stack") val tunStack: String = SettingsDefaults.TUN_STACK,
    @SerialName("tun_mtu") val tunMtu: Int = SettingsDefaults.TUN_MTU,
    @SerialName("sniff_enabled") val sniffEnabled: Boolean = SettingsDefaults.SNIFF_ENABLED,
    @SerialName("sniff_override_destination") val sniffOverrideDestination: Boolean = SettingsDefaults.SNIFF_OVERRIDE_DESTINATION,
    @SerialName("sniff_resolve_destination") val sniffResolveDestination: Boolean = SettingsDefaults.SNIFF_RESOLVE_DESTINATION,
    @SerialName("dns_routing") val dnsRouting: Boolean = SettingsDefaults.DNS_ROUTING,
    @SerialName("fake_dns") val fakeDns: Boolean = SettingsDefaults.FAKE_DNS,
    @SerialName("reset_connections_on_network_change") val resetConnectionsOnNetworkChange: Boolean = SettingsDefaults.RESET_CONNECTIONS_ON_NETWORK_CHANGE,
    @SerialName("network_rules") val networkRules: Boolean = SettingsDefaults.NETWORK_RULES,
    @SerialName("travel_mode") val travelMode: Boolean = SettingsDefaults.TRAVEL_MODE,
    @SerialName("wifi_profile_id") val wifiProfileId: String = SettingsDefaults.WIFI_PROFILE_ID,
    @SerialName("mobile_profile_id") val mobileProfileId: String = SettingsDefaults.MOBILE_PROFILE_ID,
    @SerialName("active_connection_test_timeout") val activeConnectionTestTimeoutMs: Int = SettingsDefaults.ACTIVE_CONNECTION_TEST_TIMEOUT_MS,
    @SerialName("subscription_notes") val subscriptionNotes: Boolean = SettingsDefaults.SUBSCRIPTION_NOTES,
    @SerialName("root_redirect") val rootRedirect: Boolean = SettingsDefaults.ROOT_REDIRECT,
    val appearancePreview: Boolean = true,
    val appearancePreset: String = "custom",
    val customPresets: List<NamedAppearance> = emptyList(),
    val accentRecent: List<Long> = emptyList(),
    val themeSchedule: Boolean = false,
    val themeSchedFrom: Int = SettingsDefaults.THEME_SCHED_FROM,
    val themeSchedTo: Int = SettingsDefaults.THEME_SCHED_TO,
    val themeSchedMode: String = "amoled",
    val contrastLevel: Int = 0,
    val amoledDepth: String = "absolute",
    val amoledTint: Boolean = false,
    val accentSource: String = "preset",
    val accentChroma: Int = SettingsDefaults.ACCENT_CHROMA,
    val surfaceTint: Int = SettingsDefaults.SURFACE_TINT,
    val connectedMode: String = "sage",
    val errorColor: String = "coral",
    val wordmarkAccent: Boolean = true,
    val roleOverrides: Map<String, Long> = emptyMap(),
    val fontDisplay: String = "unbounded",
    val fontBody: String = "onest",
    val textScale: Int = 100,
    val fontWeightDelta: Int = 0,
    val tabularNums: Boolean = true,
    val sectionCaps: Boolean = true,
    val cornerStyle: String = "normal",
    val uiDensity: String = "normal",
    val outlineWeight: String = "thin",
    val showDividers: Boolean = true,
    val dividerIndent: String = "inset",
    val cardShadow: String = "soft",
    val heroStyle: String = "ring",
    val heroSize: Int = 100,
    val heroGlyph: String = "power",
    val heroBreath: Boolean = true,
    val heroFloating: Boolean = false,
    val trafficRow: String = "large",
    val quickPeek: Int = SettingsDefaults.QUICK_PEEK,
    val homeBlocks: Int = SettingsDefaults.HOME_BLOCKS,
    val currentServerLabel: String = "name",
    val latencyPalette: String = "accent",
    val latT1: Int = SettingsDefaults.LAT_T1,
    val latT2: Int = SettingsDefaults.LAT_T2,
    val latT3: Int = SettingsDefaults.LAT_T3,
    val latencyMeter: String = "bars_ms",
    val showTags: Boolean = true,
    val serverTagKinds: String = SettingsDefaults.SERVER_TAG_KINDS,
    val serverRow: String = "normal",
    val selectionCue: String = "both",
    val selectionWash: Int = SettingsDefaults.SELECTION_WASH,
    val motionLevel: String = "normal",
    val respectSystemAnimations: Boolean = true,
    val bannerSheen: Boolean = true,
    val colorCrossfade: String = "on",
    val haptics: String = "normal",
    val bgStyle: String = "flat",
    val bgImageDim: Int = SettingsDefaults.BG_IMAGE_DIM,
    val bgImageBlur: Int = SettingsDefaults.BG_IMAGE_BLUR,
    val bgImageSaturation: Int = SettingsDefaults.BG_IMAGE_SATURATION,
    val bgImageZoom: Int = SettingsDefaults.BG_IMAGE_ZOOM,
    val bgImageAlign: String = SettingsDefaults.BG_IMAGE_ALIGN,
    val glassPanels: Boolean = false,
    val glassTint: Int = SettingsDefaults.GLASS_TINT,
    val nySnow: Boolean = false,
    val nySnowDensity: Int = SettingsDefaults.NY_SNOW_DENSITY,
    val nySnowSize: Int = SettingsDefaults.NY_SNOW_SIZE,
    val nySnowSpeed: Int = SettingsDefaults.NY_SNOW_SPEED,
    val nySnowWind: Int = SettingsDefaults.NY_SNOW_WIND,
    val nyGarland: Boolean = false,
    val nyGarlandStyle: String = SettingsDefaults.NY_GARLAND_STYLE,
    val nyGarlandMode: String = SettingsDefaults.NY_GARLAND_MODE,
    val nyGarlandBrightness: Int = SettingsDefaults.NY_GARLAND_BRIGHTNESS,
    val nyFrost: Boolean = false,
    val sysbarInk: String = "auto",
    val splashTheme: Boolean = true,

    val wgDnsThroughTunnel: Boolean = true,
)

internal val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lean_settings",
    produceMigrations = { listOf(SettingsMigration) },
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsRepository(
    private val context: Context,
    private val store: DataStore<Preferences> = context.dataStore,
) {
    private val snapshotStore = SettingsSnapshotStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val upstream: Flow<Settings> = store.data
        .retryWhen { e, attempt ->
            if (e is java.io.IOException && attempt < 3) { delay(200L * (attempt + 1)); true } else false
        }
        .catch { e -> if (e is java.io.IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
        val latT1 = AppearanceNorm.latT1(p[SettingsKeys.LAT_T1])
        val latT2 = AppearanceNorm.latT2(p[SettingsKeys.LAT_T2], latT1)
        val latT3 = AppearanceNorm.latT3(p[SettingsKeys.LAT_T3], latT2)
        Settings(
            selectedProfileId = p[SettingsKeys.SELECTED],
            routingMode = p[SettingsKeys.ROUTING]?.let { runCatching { RoutingMode.valueOf(it) }.getOrNull() }
                ?: RoutingMode.RULE,
            bypassLan = p[SettingsKeys.BYPASS_LAN] ?: true,
            proxyIpAddresses = p[SettingsKeys.PROXY_IP_ADDRESSES]?.split("\n")
                ?: BuildConfig.DEFAULT_PROXY_IP_ADDRESSES.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            serviceMode = p[SettingsKeys.SERVICE_MODE] ?: SettingsDefaults.SERVICE_MODE,
            proxyPort = p[SettingsKeys.PROXY_PORT] ?: SettingsDefaults.PROXY_PORT,
            proxyAllowLan = p[SettingsKeys.PROXY_ALLOW_LAN] ?: SettingsDefaults.PROXY_ALLOW_LAN,
            proxyAuth = p[SettingsKeys.PROXY_AUTH] ?: SettingsDefaults.PROXY_AUTH,
            proxyUser = p[SettingsKeys.PROXY_USER] ?: SettingsDefaults.PROXY_USER,
            proxyPassword = p[SettingsKeys.PROXY_PASSWORD] ?: "",
            ipv6 = p[SettingsKeys.IPV6] ?: SettingsDefaults.IPV6,
            tunStack = p[SettingsKeys.TUN_STACK] ?: SettingsDefaults.TUN_STACK,
            tunMtu = p[SettingsKeys.TUN_MTU] ?: SettingsDefaults.TUN_MTU,
            wgMtu = p[SettingsKeys.WG_MTU] ?: SettingsDefaults.WG_MTU,
            sniffEnabled = p[SettingsKeys.SNIFF_ENABLED] ?: SettingsDefaults.SNIFF_ENABLED,
            sniffOverrideDestination = p[SettingsKeys.SNIFF_OVERRIDE_DESTINATION] ?: SettingsDefaults.SNIFF_OVERRIDE_DESTINATION,
            sniffResolveDestination = p[SettingsKeys.SNIFF_RESOLVE_DESTINATION] ?: SettingsDefaults.SNIFF_RESOLVE_DESTINATION,
            dnsRouting = p[SettingsKeys.DNS_ROUTING] ?: SettingsDefaults.DNS_ROUTING,
            fakeDns = p[SettingsKeys.FAKE_DNS] ?: SettingsDefaults.FAKE_DNS,
            resetConnectionsOnNetworkChange = p[SettingsKeys.RESET_CONNECTIONS_ON_NETWORK_CHANGE] ?: SettingsDefaults.RESET_CONNECTIONS_ON_NETWORK_CHANGE,
            networkRules = p[SettingsKeys.NETWORK_RULES] ?: SettingsDefaults.NETWORK_RULES,
            travelMode = p[SettingsKeys.TRAVEL_MODE] ?: SettingsDefaults.TRAVEL_MODE,
            wifiProfileId = p[SettingsKeys.WIFI_PROFILE_ID] ?: SettingsDefaults.WIFI_PROFILE_ID,
            mobileProfileId = p[SettingsKeys.MOBILE_PROFILE_ID] ?: SettingsDefaults.MOBILE_PROFILE_ID,
            subscriptionNotes = p[SettingsKeys.SUBSCRIPTION_NOTES] ?: SettingsDefaults.SUBSCRIPTION_NOTES,
            rootRedirect = p[SettingsKeys.ROOT_REDIRECT] ?: SettingsDefaults.ROOT_REDIRECT,
            autoFailover = p[SettingsKeys.AUTO_FAILOVER] ?: false,
            allowInsecure = p[SettingsKeys.ALLOW_INSECURE] ?: SettingsDefaults.ALLOW_INSECURE,
            remoteDns = p[SettingsKeys.REMOTE_DNS] ?: SettingsDefaults.REMOTE_DNS,
            directDns = p[SettingsKeys.DIRECT_DNS] ?: SettingsDefaults.DIRECT_DNS,
            accentColor = p[SettingsKeys.ACCENT] ?: SettingsDefaults.ACCENT_LEGACY_DEFAULT,
            themeMode = AppearanceNorm.themeMode(p[SettingsKeys.THEME_MODE]),
            language = p[SettingsKeys.LANGUAGE] ?: "system",
            perAppMode = p[SettingsKeys.PERAPP_MODE]?.let { runCatching { PerAppMode.valueOf(it) }.getOrNull() }
                ?: PerAppMode.OFF,
            perAppPackages = p[SettingsKeys.PERAPP_PKGS] ?: emptySet(),
            perAppResume = p[SettingsKeys.PERAPP_RESUME]?.let { runCatching { PerAppMode.valueOf(it) }.getOrNull() }
                ?.takeIf { it != PerAppMode.OFF } ?: PerAppMode.EXCLUDE,
            autoConnect = p[SettingsKeys.AUTO_CONNECT] ?: false,
            logLevel = AppearanceNorm.logLevel(p[SettingsKeys.LOG_LEVEL]),
            killSwitch = p[SettingsKeys.KILL_SWITCH] ?: false,
            dozePause = p[SettingsKeys.DOZE_PAUSE] ?: false,
            wakeLock = p[SettingsKeys.WAKE_LOCK] ?: true,
            autoRecover = p[SettingsKeys.AUTO_RECOVER] ?: true,
            batteryWarningHidden = p[SettingsKeys.BATTERY_WARNING_HIDDEN] ?: false,
            hwidHintHidden = p[SettingsKeys.HWID_HINT_HIDDEN] ?: false,
            mux = p[SettingsKeys.MUX] ?: false,
            fragment = p[SettingsKeys.FRAGMENT] ?: false,
            autoUpdate = p[SettingsKeys.AUTO_UPDATE] ?: false,
            checkAppUpdates = p[SettingsKeys.CHECK_APP_UPDATES] ?: BuildConfig.UPDATE_CHECK_DEFAULT,
            sendHwid = p[SettingsKeys.SEND_HWID] ?: false,
            pingProtocol = p[SettingsKeys.PING_PROTOCOL] ?: SettingsDefaults.PING_PROTOCOL,
            pingUrl = p[SettingsKeys.PING_URL] ?: SettingsDefaults.TEST_URL,
            pingTimeoutMs = p[SettingsKeys.PING_TIMEOUT] ?: SettingsDefaults.PROFILE_TEST_TIMEOUT_MS,
            activeConnectionTestTimeoutMs = p[SettingsKeys.ACTIVE_CONNECTION_TEST_TIMEOUT] ?: SettingsDefaults.ACTIVE_CONNECTION_TEST_TIMEOUT_MS,
            ipStrategy = p[SettingsKeys.IP_STRATEGY] ?: SettingsDefaults.SERVER_DOMAIN_STRATEGY,
            serverSort = p[SettingsKeys.SERVER_SORT] ?: "default",
            pingOnLaunch = p[SettingsKeys.PING_ON_LAUNCH] ?: true,
            pingOnUpdate = p[SettingsKeys.PING_ON_UPDATE] ?: true,
            bgRefreshMinutes = p[SettingsKeys.BG_REFRESH_MIN] ?: 0,
            showSpeedInNotification = p[SettingsKeys.SHOW_SPEED_NOTIF] ?: true,
            userAgent = p[SettingsKeys.USER_AGENT] ?: "",
            appIcon = AppearanceNorm.appIcon(p[SettingsKeys.APP_ICON]),
            crashReporting = p[SettingsKeys.CRASH_REPORTING] ?: false,
            tcpFastOpen = p[SettingsKeys.TCP_FAST_OPEN] ?: false,
            utlsFingerprint = p[SettingsKeys.UTLS_FP] ?: "chrome",
            sniOverride = p[SettingsKeys.SNI_OVERRIDE] ?: "",
            ruDirect = p[SettingsKeys.RU_DIRECT] ?: false,
            customRuleSets = p[SettingsKeys.CUSTOM_RULE_SETS_STR]
                ?.lines()?.map { it.trim() }?.filter { it.startsWith("http") }
                ?: (p[SettingsKeys.CUSTOM_RULE_SETS] ?: emptySet()).map { it.trim() }.filter { it.startsWith("http") },
            appearancePreview = p[SettingsKeys.APPEARANCE_PREVIEW] ?: true,
            appearancePreset = p[SettingsKeys.APPEARANCE_PRESET]?.take(64) ?: "custom",
            customPresets = decodeCustomPresets(p[SettingsKeys.CUSTOM_PRESETS]),
            accentRecent = parseRecentAccents(p[SettingsKeys.ACCENT_RECENT]),
            themeSchedule = p[SettingsKeys.THEME_SCHEDULE] ?: false,
            themeSchedFrom = AppearanceNorm.minuteOfDay(p[SettingsKeys.THEME_SCHED_FROM], SettingsDefaults.THEME_SCHED_FROM),
            themeSchedTo = AppearanceNorm.minuteOfDay(p[SettingsKeys.THEME_SCHED_TO], SettingsDefaults.THEME_SCHED_TO),
            themeSchedMode = AppearanceNorm.themeSchedMode(p[SettingsKeys.THEME_SCHED_MODE]),
            contrastLevel = AppearanceNorm.contrastLevel(p[SettingsKeys.CONTRAST_LEVEL]),
            amoledDepth = AppearanceNorm.amoledDepth(p[SettingsKeys.AMOLED_DEPTH]),
            amoledTint = p[SettingsKeys.AMOLED_TINT] ?: false,
            accentSource = AppearanceNorm.accentSource(p[SettingsKeys.ACCENT_SOURCE]),
            accentChroma = AppearanceNorm.accentChroma(p[SettingsKeys.ACCENT_CHROMA]),
            surfaceTint = AppearanceNorm.surfaceTint(p[SettingsKeys.SURFACE_TINT]),
            connectedMode = AppearanceNorm.connectedMode(p[SettingsKeys.CONNECTED_MODE]),
            errorColor = AppearanceNorm.errorColor(p[SettingsKeys.ERROR_COLOR]),
            wordmarkAccent = p[SettingsKeys.WORDMARK_ACCENT] ?: true,
            roleOverrides = decodeRoleOverrides(p[SettingsKeys.ROLE_OVERRIDES]),
            fontDisplay = AppearanceNorm.fontFamily(p[SettingsKeys.FONT_DISPLAY], "unbounded"),
            fontBody = AppearanceNorm.fontFamily(p[SettingsKeys.FONT_BODY], "onest"),
            textScale = AppearanceNorm.textScale(p[SettingsKeys.TEXT_SCALE]),
            fontWeightDelta = AppearanceNorm.fontWeightDelta(p[SettingsKeys.FONT_WEIGHT_DELTA]),
            tabularNums = p[SettingsKeys.TABULAR_NUMS] ?: true,
            sectionCaps = p[SettingsKeys.SECTION_CAPS] ?: true,
            cornerStyle = AppearanceNorm.cornerStyle(p[SettingsKeys.CORNER_STYLE]),
            uiDensity = AppearanceNorm.uiDensity(p[SettingsKeys.UI_DENSITY]),
            outlineWeight = AppearanceNorm.outlineWeight(p[SettingsKeys.OUTLINE_WEIGHT]),
            showDividers = p[SettingsKeys.SHOW_DIVIDERS] ?: true,
            dividerIndent = AppearanceNorm.dividerIndent(p[SettingsKeys.DIVIDER_INDENT]),
            cardShadow = AppearanceNorm.cardShadow(p[SettingsKeys.CARD_SHADOW]),
            heroStyle = AppearanceNorm.heroStyle(p[SettingsKeys.HERO_STYLE]),
            heroSize = AppearanceNorm.heroSize(p[SettingsKeys.HERO_SIZE]),
            heroGlyph = AppearanceNorm.heroGlyph(p[SettingsKeys.HERO_GLYPH]),
            heroBreath = p[SettingsKeys.HERO_BREATH] ?: true,
            heroFloating = p[SettingsKeys.HERO_FLOATING] ?: false,
            trafficRow = AppearanceNorm.trafficRow(p[SettingsKeys.TRAFFIC_ROW]),
            quickPeek = AppearanceNorm.quickPeek(p[SettingsKeys.QUICK_PEEK]),
            homeBlocks = AppearanceNorm.homeBlocks(p[SettingsKeys.HOME_BLOCKS]),
            currentServerLabel = AppearanceNorm.currentServerLabel(p[SettingsKeys.CUR_SRV_LABEL]),
            latencyPalette = AppearanceNorm.latencyPalette(p[SettingsKeys.LATENCY_PALETTE]),
            latT1 = latT1,
            latT2 = latT2,
            latT3 = latT3,
            latencyMeter = AppearanceNorm.latencyMeter(p[SettingsKeys.LATENCY_METER]),
            showTags = p[SettingsKeys.SHOW_TAGS] ?: true,
            serverTagKinds = AppearanceNorm.serverTagKinds(p[SettingsKeys.SERVER_TAG_KINDS]),
            serverRow = AppearanceNorm.serverRow(p[SettingsKeys.SERVER_ROW]),
            selectionCue = AppearanceNorm.selectionCue(p[SettingsKeys.SELECTION_CUE]),
            selectionWash = AppearanceNorm.selectionWash(p[SettingsKeys.SELECTION_WASH]),
            motionLevel = AppearanceNorm.motionLevel(p[SettingsKeys.MOTION_LEVEL]),
            respectSystemAnimations = p[SettingsKeys.RESPECT_SYS_ANIM] ?: true,
            bannerSheen = p[SettingsKeys.BANNER_SHEEN] ?: true,
            colorCrossfade = AppearanceNorm.colorCrossfade(p[SettingsKeys.COLOR_CROSSFADE]),
            haptics = AppearanceNorm.haptics(p[SettingsKeys.HAPTICS]),
            bgStyle = AppearanceNorm.bgStyle(p[SettingsKeys.BG_STYLE]),
            bgImageDim = AppearanceNorm.bgImageDim(p[SettingsKeys.BG_IMAGE_DIM]),
            bgImageBlur = AppearanceNorm.bgImageBlur(p[SettingsKeys.BG_IMAGE_BLUR]),
            bgImageSaturation = AppearanceNorm.bgImageSaturation(p[SettingsKeys.BG_IMAGE_SATURATION]),
            bgImageZoom = AppearanceNorm.bgImageZoom(p[SettingsKeys.BG_IMAGE_ZOOM]),
            bgImageAlign = AppearanceNorm.bgImageAlign(p[SettingsKeys.BG_IMAGE_ALIGN]),
            glassPanels = p[SettingsKeys.GLASS_PANELS] ?: false,
            glassTint = AppearanceNorm.glassTint(p[SettingsKeys.GLASS_TINT]),
            nySnow = p[SettingsKeys.NY_SNOW] ?: (AppearanceNorm.bgStyle(p[SettingsKeys.BG_STYLE]) == "snow"),
            nySnowDensity = AppearanceNorm.nySnowDensity(p[SettingsKeys.NY_SNOW_DENSITY]),
            nySnowSize = AppearanceNorm.nySnowSize(p[SettingsKeys.NY_SNOW_SIZE]),
            nySnowSpeed = AppearanceNorm.nySnowSpeed(p[SettingsKeys.NY_SNOW_SPEED]),
            nySnowWind = AppearanceNorm.nySnowWind(p[SettingsKeys.NY_SNOW_WIND]),
            nyGarland = p[SettingsKeys.NY_GARLAND] ?: false,
            nyGarlandStyle = AppearanceNorm.nyGarlandStyle(p[SettingsKeys.NY_GARLAND_STYLE]),
            nyGarlandMode = AppearanceNorm.nyGarlandMode(p[SettingsKeys.NY_GARLAND_MODE]),
            nyGarlandBrightness = AppearanceNorm.nyGarlandBrightness(p[SettingsKeys.NY_GARLAND_BRIGHTNESS]),
            nyFrost = p[SettingsKeys.NY_FROST] ?: false,
            sysbarInk = AppearanceNorm.sysbarInk(p[SettingsKeys.SYSBAR_INK]),
            splashTheme = p[SettingsKeys.SPLASH_THEME] ?: true,
            wgDnsThroughTunnel = p[SettingsKeys.WG_DNS_TUNNEL] ?: true,
        )
    }

    val initial: Settings = snapshotStore.load()

    val state: StateFlow<Settings> = upstream
        .onEach(snapshotStore::save)
        .stateIn(scope, SharingStarted.Eagerly, initial)

    val flow: Flow<Settings> = upstream

    suspend fun setSelectedProfile(id: String?) {
        store.edit { p ->
            p.writeSelectedProfile(id)
            p.advanceSelectedProfileRevision()
        }
    }

    internal suspend fun writeSelectedProfileOwned(id: String?): SelectedProfileWriteToken {
        var token: SelectedProfileWriteToken? = null
        store.edit { p ->
            p.writeSelectedProfile(id)
            token = SelectedProfileWriteToken(p.advanceSelectedProfileRevision())
        }
        return checkNotNull(token)
    }

    internal suspend fun restoreSelectedProfileIfOwned(
        token: SelectedProfileWriteToken,
        id: String?,
    ): Boolean {
        var restored = false
        store.edit { p ->
            if (p[selectedProfileRevisionKey] == token.revision) {
                p.writeSelectedProfile(id)
                p.advanceSelectedProfileRevision()
                restored = true
            }
        }
        return restored
    }

    suspend fun setRoutingMode(mode: RoutingMode) = edit { it[SettingsKeys.ROUTING] = mode.name }
    suspend fun setBypassLan(value: Boolean) = edit { it[SettingsKeys.BYPASS_LAN] = value }
    suspend fun setIpv6(value: Boolean) = edit { it[SettingsKeys.IPV6] = value }
    suspend fun setAllowInsecure(value: Boolean) = edit { it[SettingsKeys.ALLOW_INSECURE] = value }
    suspend fun setRemoteDns(value: String) = edit { it[SettingsKeys.REMOTE_DNS] = value }
    suspend fun setDirectDns(value: String) = edit { it[SettingsKeys.DIRECT_DNS] = value }

    suspend fun setWgDnsThroughTunnel(value: Boolean) = edit { it[SettingsKeys.WG_DNS_TUNNEL] = value }
    suspend fun setAccentColor(argb: Long) = edit { it[SettingsKeys.ACCENT] = argb }
    suspend fun setPerAppMode(mode: PerAppMode) = edit { it[SettingsKeys.PERAPP_MODE] = mode.name }

    suspend fun setPerAppModeRemembering(mode: PerAppMode) = edit {
        if (mode == PerAppMode.OFF) {
            val current = it[SettingsKeys.PERAPP_MODE]
            if (current != null && current != PerAppMode.OFF.name) {
                it[SettingsKeys.PERAPP_RESUME] = current
            }
        } else {
            it[SettingsKeys.PERAPP_RESUME] = mode.name
        }
        it[SettingsKeys.PERAPP_MODE] = mode.name
    }

    suspend fun setSubscriptionNotes(value: Boolean) = edit { it[SettingsKeys.SUBSCRIPTION_NOTES] = value }
    suspend fun setRootRedirect(value: Boolean) = edit { it[SettingsKeys.ROOT_REDIRECT] = value }
    suspend fun setPerAppPackages(pkgs: Set<String>) = edit { it[SettingsKeys.PERAPP_PKGS] = pkgs }

    suspend fun setNetworkRules(value: Boolean) = edit { it[SettingsKeys.NETWORK_RULES] = value }

    suspend fun setTravelMode(value: Boolean) = edit { it[SettingsKeys.TRAVEL_MODE] = value }

    suspend fun setWifiProfileId(id: String) = edit { it[SettingsKeys.WIFI_PROFILE_ID] = id }

    suspend fun setMobileProfileId(id: String) = edit { it[SettingsKeys.MOBILE_PROFILE_ID] = id }
    suspend fun setAutoConnect(value: Boolean) = edit { it[SettingsKeys.AUTO_CONNECT] = value }
    suspend fun setAutoFailover(value: Boolean) = edit { it[SettingsKeys.AUTO_FAILOVER] = value }
    suspend fun setLogLevel(value: String) = edit { it[SettingsKeys.LOG_LEVEL] = value }
    suspend fun setKillSwitch(value: Boolean) = edit { it[SettingsKeys.KILL_SWITCH] = value }
    suspend fun setDozePause(value: Boolean) = edit { it[SettingsKeys.DOZE_PAUSE] = value }
    suspend fun setWakeLock(value: Boolean) = edit { it[SettingsKeys.WAKE_LOCK] = value }
    suspend fun setAutoRecover(value: Boolean) = edit { it[SettingsKeys.AUTO_RECOVER] = value }
    suspend fun setBatteryWarningHidden(value: Boolean) =
        edit { it[SettingsKeys.BATTERY_WARNING_HIDDEN] = value }
    suspend fun setMux(value: Boolean) = edit { it[SettingsKeys.MUX] = value }
    suspend fun setFragment(value: Boolean) = edit { it[SettingsKeys.FRAGMENT] = value }
    suspend fun setAutoUpdate(value: Boolean) = edit { it[SettingsKeys.AUTO_UPDATE] = value }
    suspend fun setCheckAppUpdates(value: Boolean) = edit { it[SettingsKeys.CHECK_APP_UPDATES] = value }
    suspend fun setSendHwid(value: Boolean) = edit { it[SettingsKeys.SEND_HWID] = value }

    suspend fun setHwidHintHidden(value: Boolean) =
        edit { it[SettingsKeys.HWID_HINT_HIDDEN] = value }
    suspend fun setPingProtocol(value: String) = edit { it[SettingsKeys.PING_PROTOCOL] = value }
    suspend fun setPingUrl(value: String) = edit { it[SettingsKeys.PING_URL] = value }
    suspend fun setPingTimeout(value: Int) = edit { it[SettingsKeys.PING_TIMEOUT] = value }
    suspend fun setWgMtu(value: Int) = edit { it[SettingsKeys.WG_MTU] = value }
    suspend fun setIpStrategy(value: String) = edit { it[SettingsKeys.IP_STRATEGY] = value }
    suspend fun setTunStack(value: String) = edit { it[SettingsKeys.TUN_STACK] = value }
    suspend fun setServiceMode(value: String) = edit { it[SettingsKeys.SERVICE_MODE] = value }
    suspend fun setProxyPort(value: Int) = edit { it[SettingsKeys.PROXY_PORT] = value }
    suspend fun setProxyAllowLan(value: Boolean) = edit { it[SettingsKeys.PROXY_ALLOW_LAN] = value }
    suspend fun setProxyAuth(value: Boolean) = edit { it[SettingsKeys.PROXY_AUTH] = value }
    suspend fun setProxyUser(value: String) = edit { it[SettingsKeys.PROXY_USER] = value }
    suspend fun setProxyPassword(value: String) = edit { it[SettingsKeys.PROXY_PASSWORD] = value }
    suspend fun setThemeMode(value: String) = edit { it[SettingsKeys.THEME_MODE] = value }
    suspend fun setLanguage(value: String) = edit { it[SettingsKeys.LANGUAGE] = value }
    suspend fun setServerSort(value: String) = edit { it[SettingsKeys.SERVER_SORT] = value }
    suspend fun setPingOnLaunch(value: Boolean) = edit { it[SettingsKeys.PING_ON_LAUNCH] = value }
    suspend fun setPingOnUpdate(value: Boolean) = edit { it[SettingsKeys.PING_ON_UPDATE] = value }
    suspend fun setBgRefreshMinutes(value: Int) = edit { it[SettingsKeys.BG_REFRESH_MIN] = value }
    suspend fun setShowSpeedInNotification(value: Boolean) = edit { it[SettingsKeys.SHOW_SPEED_NOTIF] = value }
    suspend fun setUserAgent(value: String) = edit { it[SettingsKeys.USER_AGENT] = value }
    suspend fun setAppIcon(value: String) = edit { it[SettingsKeys.APP_ICON] = value }
    suspend fun setCrashReporting(value: Boolean) {
        if (!value) CrashReporter.setEnabled(context, false)
        edit { it[SettingsKeys.CRASH_REPORTING] = value }
        if (value) CrashReporter.setEnabled(context, true)
    }
    suspend fun setTcpFastOpen(value: Boolean) = edit { it[SettingsKeys.TCP_FAST_OPEN] = value }
    suspend fun setUtlsFingerprint(value: String) = edit { it[SettingsKeys.UTLS_FP] = value }
    suspend fun setSniOverride(value: String) = edit { it[SettingsKeys.SNI_OVERRIDE] = value.trim() }
    suspend fun setRuDirect(value: Boolean) = edit { it[SettingsKeys.RU_DIRECT] = value }
    suspend fun setCustomRuleSets(urls: List<String>) = edit { it[SettingsKeys.CUSTOM_RULE_SETS_STR] = urls.map { u -> u.trim() }.filter { u -> u.startsWith("http") }.joinToString("\n") }

    suspend fun setAppearancePreview(value: Boolean) = edit { it[SettingsKeys.APPEARANCE_PREVIEW] = value }
    suspend fun setAppearancePreset(value: String) = edit { it[SettingsKeys.APPEARANCE_PRESET] = value.take(64) }
    suspend fun setCustomPresets(presets: List<NamedAppearance>) = edit { it[SettingsKeys.CUSTOM_PRESETS] = encodeCustomPresets(presets) }
    suspend fun setAccentRecent(colors: List<Long>) = edit { it[SettingsKeys.ACCENT_RECENT] = formatRecentAccents(colors) }
    suspend fun setThemeSchedule(value: Boolean) = edit { it[SettingsKeys.THEME_SCHEDULE] = value }
    suspend fun setThemeSchedFrom(minutes: Int) = edit { it[SettingsKeys.THEME_SCHED_FROM] = minutes }
    suspend fun setThemeSchedTo(minutes: Int) = edit { it[SettingsKeys.THEME_SCHED_TO] = minutes }
    suspend fun setThemeSchedMode(value: String) = edit { it[SettingsKeys.THEME_SCHED_MODE] = value }
    suspend fun setContrastLevel(value: Int) = edit { it[SettingsKeys.CONTRAST_LEVEL] = value }
    suspend fun setAmoledDepth(value: String) = edit { it[SettingsKeys.AMOLED_DEPTH] = value }
    suspend fun setAmoledTint(value: Boolean) = edit { it[SettingsKeys.AMOLED_TINT] = value }
    suspend fun setAccentSource(value: String) = edit { it[SettingsKeys.ACCENT_SOURCE] = value }
    suspend fun setAccentChroma(value: Int) = edit { it[SettingsKeys.ACCENT_CHROMA] = value }
    suspend fun setSurfaceTint(value: Int) = edit { it[SettingsKeys.SURFACE_TINT] = value }
    suspend fun setConnectedMode(value: String) = edit { it[SettingsKeys.CONNECTED_MODE] = value }
    suspend fun setErrorColor(value: String) = edit { it[SettingsKeys.ERROR_COLOR] = value }
    suspend fun setWordmarkAccent(value: Boolean) = edit { it[SettingsKeys.WORDMARK_ACCENT] = value }
    suspend fun setRoleOverrides(overrides: Map<String, Long>) = edit { it[SettingsKeys.ROLE_OVERRIDES] = encodeRoleOverrides(overrides) }
    suspend fun setFontDisplay(value: String) = edit { it[SettingsKeys.FONT_DISPLAY] = value }
    suspend fun setFontBody(value: String) = edit { it[SettingsKeys.FONT_BODY] = value }
    suspend fun setTextScale(value: Int) = edit { it[SettingsKeys.TEXT_SCALE] = value }
    suspend fun setFontWeightDelta(value: Int) = edit { it[SettingsKeys.FONT_WEIGHT_DELTA] = value }
    suspend fun setTabularNums(value: Boolean) = edit { it[SettingsKeys.TABULAR_NUMS] = value }
    suspend fun setSectionCaps(value: Boolean) = edit { it[SettingsKeys.SECTION_CAPS] = value }
    suspend fun setCornerStyle(value: String) = edit { it[SettingsKeys.CORNER_STYLE] = value }
    suspend fun setUiDensity(value: String) = edit { it[SettingsKeys.UI_DENSITY] = value }
    suspend fun setOutlineWeight(value: String) = edit { it[SettingsKeys.OUTLINE_WEIGHT] = value }
    suspend fun setShowDividers(value: Boolean) = edit { it[SettingsKeys.SHOW_DIVIDERS] = value }
    suspend fun setDividerIndent(value: String) = edit { it[SettingsKeys.DIVIDER_INDENT] = value }
    suspend fun setCardShadow(value: String) = edit { it[SettingsKeys.CARD_SHADOW] = value }
    suspend fun setHeroStyle(value: String) = edit { it[SettingsKeys.HERO_STYLE] = value }
    suspend fun setHeroSize(value: Int) = edit { it[SettingsKeys.HERO_SIZE] = value }
    suspend fun setHeroGlyph(value: String) = edit { it[SettingsKeys.HERO_GLYPH] = value }
    suspend fun setHeroBreath(value: Boolean) = edit { it[SettingsKeys.HERO_BREATH] = value }
    suspend fun setHeroFloating(value: Boolean) = edit { it[SettingsKeys.HERO_FLOATING] = value }
    suspend fun setTrafficRow(value: String) = edit { it[SettingsKeys.TRAFFIC_ROW] = value }
    suspend fun setQuickPeek(value: Int) = edit { it[SettingsKeys.QUICK_PEEK] = value }
    suspend fun setHomeBlocks(mask: Int) = edit { it[SettingsKeys.HOME_BLOCKS] = mask }
    suspend fun setCurrentServerLabel(value: String) = edit { it[SettingsKeys.CUR_SRV_LABEL] = value }
    suspend fun setLatencyPalette(value: String) = edit { it[SettingsKeys.LATENCY_PALETTE] = value }
    suspend fun setLatencyThresholds(t1: Int, t2: Int, t3: Int) = edit {
        it[SettingsKeys.LAT_T1] = t1
        it[SettingsKeys.LAT_T2] = t2
        it[SettingsKeys.LAT_T3] = t3
    }
    suspend fun setLatencyMeter(value: String) = edit { it[SettingsKeys.LATENCY_METER] = value }
    suspend fun setShowTags(value: Boolean) = edit { it[SettingsKeys.SHOW_TAGS] = value }
    suspend fun setServerTagKinds(value: String) = edit { it[SettingsKeys.SERVER_TAG_KINDS] = value }
    suspend fun setServerRow(value: String) = edit { it[SettingsKeys.SERVER_ROW] = value }
    suspend fun setSelectionCue(value: String) = edit { it[SettingsKeys.SELECTION_CUE] = value }
    suspend fun setSelectionWash(value: Int) = edit { it[SettingsKeys.SELECTION_WASH] = value }
    suspend fun setMotionLevel(value: String) = edit { it[SettingsKeys.MOTION_LEVEL] = value }
    suspend fun setRespectSystemAnimations(value: Boolean) = edit { it[SettingsKeys.RESPECT_SYS_ANIM] = value }
    suspend fun setBannerSheen(value: Boolean) = edit { it[SettingsKeys.BANNER_SHEEN] = value }
    suspend fun setColorCrossfade(value: String) = edit { it[SettingsKeys.COLOR_CROSSFADE] = value }
    suspend fun setHaptics(value: String) = edit { it[SettingsKeys.HAPTICS] = value }
    suspend fun setBgStyle(value: String) = edit { it[SettingsKeys.BG_STYLE] = value }
    suspend fun setBgImageDim(value: Int) = edit { it[SettingsKeys.BG_IMAGE_DIM] = value }
    suspend fun setBgImageBlur(value: Int) = edit { it[SettingsKeys.BG_IMAGE_BLUR] = value }
    suspend fun setBgImageSaturation(value: Int) = edit { it[SettingsKeys.BG_IMAGE_SATURATION] = value }
    suspend fun setBgImageZoom(value: Int) = edit { it[SettingsKeys.BG_IMAGE_ZOOM] = value }
    suspend fun setBgImageAlign(value: String) = edit { it[SettingsKeys.BG_IMAGE_ALIGN] = value }
    suspend fun setGlassPanels(value: Boolean) = edit { it[SettingsKeys.GLASS_PANELS] = value }
    suspend fun setGlassTint(value: Int) = edit { it[SettingsKeys.GLASS_TINT] = value }
    suspend fun setNySnow(value: Boolean) = edit { it[SettingsKeys.NY_SNOW] = value }
    suspend fun setNySnowDensity(value: Int) = edit { it[SettingsKeys.NY_SNOW_DENSITY] = value }
    suspend fun setNySnowSize(value: Int) = edit { it[SettingsKeys.NY_SNOW_SIZE] = value }
    suspend fun setNySnowSpeed(value: Int) = edit { it[SettingsKeys.NY_SNOW_SPEED] = value }
    suspend fun setNySnowWind(value: Int) = edit { it[SettingsKeys.NY_SNOW_WIND] = value }
    suspend fun setNyGarland(value: Boolean) = edit { it[SettingsKeys.NY_GARLAND] = value }
    suspend fun setNyGarlandStyle(value: String) = edit { it[SettingsKeys.NY_GARLAND_STYLE] = value }
    suspend fun setNyGarlandMode(value: String) = edit { it[SettingsKeys.NY_GARLAND_MODE] = value }
    suspend fun setNyGarlandBrightness(value: Int) = edit { it[SettingsKeys.NY_GARLAND_BRIGHTNESS] = value }
    suspend fun setNyFrost(value: Boolean) = edit { it[SettingsKeys.NY_FROST] = value }
    suspend fun setSysbarInk(value: String) = edit { it[SettingsKeys.SYSBAR_INK] = value }
    suspend fun setSplashTheme(value: Boolean) = edit { it[SettingsKeys.SPLASH_THEME] = value }

    suspend fun applyAppearance(profile: AppearanceProfile, preset: String = "custom") {
        val p = profile.sanitized()
        edit { prefs ->
            prefs[SettingsKeys.APPEARANCE_PRESET] = preset.take(64)
            prefs[SettingsKeys.THEME_MODE] = p.themeMode
            prefs[SettingsKeys.THEME_SCHEDULE] = p.themeSchedule
            prefs[SettingsKeys.THEME_SCHED_FROM] = p.themeSchedFrom
            prefs[SettingsKeys.THEME_SCHED_TO] = p.themeSchedTo
            prefs[SettingsKeys.THEME_SCHED_MODE] = p.themeSchedMode
            prefs[SettingsKeys.CONTRAST_LEVEL] = p.contrastLevel
            prefs[SettingsKeys.AMOLED_DEPTH] = p.amoledDepth
            prefs[SettingsKeys.AMOLED_TINT] = p.amoledTint
            prefs[SettingsKeys.ACCENT_SOURCE] = p.accentSource
            prefs[SettingsKeys.ACCENT] = p.accentColor
            prefs[SettingsKeys.ACCENT_CHROMA] = p.accentChroma
            prefs[SettingsKeys.SURFACE_TINT] = p.surfaceTint
            prefs[SettingsKeys.CONNECTED_MODE] = p.connectedMode
            prefs[SettingsKeys.ERROR_COLOR] = p.errorColor
            prefs[SettingsKeys.WORDMARK_ACCENT] = p.wordmarkAccent
            prefs[SettingsKeys.ROLE_OVERRIDES] = encodeRoleOverrides(p.roleOverrides)
            prefs[SettingsKeys.FONT_DISPLAY] = p.fontDisplay
            prefs[SettingsKeys.FONT_BODY] = p.fontBody
            prefs[SettingsKeys.TEXT_SCALE] = p.textScale
            prefs[SettingsKeys.FONT_WEIGHT_DELTA] = p.fontWeightDelta
            prefs[SettingsKeys.TABULAR_NUMS] = p.tabularNums
            prefs[SettingsKeys.SECTION_CAPS] = p.sectionCaps
            prefs[SettingsKeys.CORNER_STYLE] = p.cornerStyle
            prefs[SettingsKeys.UI_DENSITY] = p.uiDensity
            prefs[SettingsKeys.OUTLINE_WEIGHT] = p.outlineWeight
            prefs[SettingsKeys.SHOW_DIVIDERS] = p.showDividers
            prefs[SettingsKeys.DIVIDER_INDENT] = p.dividerIndent
            prefs[SettingsKeys.CARD_SHADOW] = p.cardShadow
            prefs[SettingsKeys.HERO_STYLE] = p.heroStyle
            prefs[SettingsKeys.HERO_SIZE] = p.heroSize
            prefs[SettingsKeys.HERO_GLYPH] = p.heroGlyph
            prefs[SettingsKeys.HERO_BREATH] = p.heroBreath
            prefs[SettingsKeys.HERO_FLOATING] = p.heroFloating
            prefs[SettingsKeys.TRAFFIC_ROW] = p.trafficRow
            prefs[SettingsKeys.QUICK_PEEK] = p.quickPeek
            prefs[SettingsKeys.HOME_BLOCKS] = p.homeBlocks
            prefs[SettingsKeys.CUR_SRV_LABEL] = p.currentServerLabel
            prefs[SettingsKeys.LATENCY_PALETTE] = p.latencyPalette
            prefs[SettingsKeys.LAT_T1] = p.latT1
            prefs[SettingsKeys.LAT_T2] = p.latT2
            prefs[SettingsKeys.LAT_T3] = p.latT3
            prefs[SettingsKeys.LATENCY_METER] = p.latencyMeter
            prefs[SettingsKeys.SHOW_TAGS] = p.showTags
            prefs[SettingsKeys.SERVER_TAG_KINDS] = p.serverTagKinds
            prefs[SettingsKeys.SERVER_ROW] = p.serverRow
            prefs[SettingsKeys.SELECTION_CUE] = p.selectionCue
            prefs[SettingsKeys.SELECTION_WASH] = p.selectionWash
            prefs[SettingsKeys.MOTION_LEVEL] = p.motionLevel
            prefs[SettingsKeys.RESPECT_SYS_ANIM] = p.respectSystemAnimations
            prefs[SettingsKeys.BANNER_SHEEN] = p.bannerSheen
            prefs[SettingsKeys.COLOR_CROSSFADE] = p.colorCrossfade
            prefs[SettingsKeys.HAPTICS] = p.haptics
            prefs[SettingsKeys.BG_STYLE] = p.bgStyle
            prefs[SettingsKeys.BG_IMAGE_DIM] = p.bgImageDim
            prefs[SettingsKeys.BG_IMAGE_BLUR] = p.bgImageBlur
            prefs[SettingsKeys.BG_IMAGE_SATURATION] = p.bgImageSaturation
            prefs[SettingsKeys.BG_IMAGE_ZOOM] = p.bgImageZoom
            prefs[SettingsKeys.BG_IMAGE_ALIGN] = p.bgImageAlign
            prefs[SettingsKeys.GLASS_PANELS] = p.glassPanels
            prefs[SettingsKeys.GLASS_TINT] = p.glassTint
            prefs[SettingsKeys.NY_SNOW] = p.nySnow
            prefs[SettingsKeys.NY_SNOW_DENSITY] = p.nySnowDensity
            prefs[SettingsKeys.NY_SNOW_SIZE] = p.nySnowSize
            prefs[SettingsKeys.NY_SNOW_SPEED] = p.nySnowSpeed
            prefs[SettingsKeys.NY_SNOW_WIND] = p.nySnowWind
            prefs[SettingsKeys.NY_GARLAND] = p.nyGarland
            prefs[SettingsKeys.NY_GARLAND_STYLE] = p.nyGarlandStyle
            prefs[SettingsKeys.NY_GARLAND_MODE] = p.nyGarlandMode
            prefs[SettingsKeys.NY_GARLAND_BRIGHTNESS] = p.nyGarlandBrightness
            prefs[SettingsKeys.NY_FROST] = p.nyFrost
            prefs[SettingsKeys.SYSBAR_INK] = p.sysbarInk
            prefs[SettingsKeys.SPLASH_THEME] = p.splashTheme
        }
    }

    suspend fun setAll(imported: Settings, importedFields: Set<String>? = null) {
        val merged = SettingsRestore.merge(
            current = if (importedFields == null) imported else upstream.first(),
            imported = imported,
            importedFields = importedFields,
        )
        val s = if (merged.proxyAuth && merged.proxyPassword.isBlank()) {
            merged.copy(proxyPassword = LocalProxyAuth.newPassword())
        } else {
            merged
        }
        if (!s.crashReporting) CrashReporter.setEnabled(context, false)
        edit { p ->
            p[SettingsKeys.SCHEMA_VERSION] = SettingsDefaults.SCHEMA_VERSION
            p.writeSelectedProfile(s.selectedProfileId)
            p.advanceSelectedProfileRevision()
            p[SettingsKeys.ROUTING] = s.routingMode.name
            p[SettingsKeys.BYPASS_LAN] = s.bypassLan
            p[SettingsKeys.PROXY_IP_ADDRESSES] = s.proxyIpAddresses.joinToString("\n")
            p[SettingsKeys.SERVICE_MODE] = s.serviceMode
            p[SettingsKeys.PROXY_PORT] = s.proxyPort
            p[SettingsKeys.PROXY_ALLOW_LAN] = s.proxyAllowLan
            p[SettingsKeys.PROXY_AUTH] = s.proxyAuth
            p[SettingsKeys.PROXY_USER] = s.proxyUser
            p[SettingsKeys.PROXY_PASSWORD] = s.proxyPassword
            p[SettingsKeys.IPV6] = s.ipv6
            p[SettingsKeys.TUN_STACK] = s.tunStack
            p[SettingsKeys.TUN_MTU] = s.tunMtu
            p[SettingsKeys.ALLOW_INSECURE] = s.allowInsecure
            p[SettingsKeys.REMOTE_DNS] = s.remoteDns
            p[SettingsKeys.DIRECT_DNS] = s.directDns
            p[SettingsKeys.ACCENT] = s.accentColor
            p[SettingsKeys.THEME_MODE] = s.themeMode
            p[SettingsKeys.LANGUAGE] = s.language
            p[SettingsKeys.PERAPP_MODE] = s.perAppMode.name
            p[SettingsKeys.PERAPP_PKGS] = s.perAppPackages
            p[SettingsKeys.AUTO_CONNECT] = s.autoConnect
            p[SettingsKeys.LOG_LEVEL] = s.logLevel
            p[SettingsKeys.KILL_SWITCH] = s.killSwitch
            p[SettingsKeys.DOZE_PAUSE] = s.dozePause
            p[SettingsKeys.WAKE_LOCK] = s.wakeLock
            p[SettingsKeys.AUTO_RECOVER] = s.autoRecover
            p[SettingsKeys.BATTERY_WARNING_HIDDEN] = s.batteryWarningHidden
            p[SettingsKeys.HWID_HINT_HIDDEN] = s.hwidHintHidden
            p[SettingsKeys.MUX] = s.mux
            p[SettingsKeys.FRAGMENT] = s.fragment
            p[SettingsKeys.AUTO_UPDATE] = s.autoUpdate
            p[SettingsKeys.CHECK_APP_UPDATES] = s.checkAppUpdates
            p[SettingsKeys.SEND_HWID] = s.sendHwid
            p[SettingsKeys.PING_PROTOCOL] = s.pingProtocol
            p[SettingsKeys.PING_URL] = s.pingUrl
            p[SettingsKeys.PING_TIMEOUT] = s.pingTimeoutMs
            p[SettingsKeys.ACTIVE_CONNECTION_TEST_TIMEOUT] = s.activeConnectionTestTimeoutMs
            p[SettingsKeys.IP_STRATEGY] = s.ipStrategy
            p[SettingsKeys.SERVER_SORT] = s.serverSort
            p[SettingsKeys.PING_ON_LAUNCH] = s.pingOnLaunch
            p[SettingsKeys.PING_ON_UPDATE] = s.pingOnUpdate
            p[SettingsKeys.BG_REFRESH_MIN] = s.bgRefreshMinutes
            p[SettingsKeys.SHOW_SPEED_NOTIF] = s.showSpeedInNotification
            p[SettingsKeys.USER_AGENT] = s.userAgent
            p[SettingsKeys.WG_MTU] = s.wgMtu
            p[SettingsKeys.SNIFF_ENABLED] = s.sniffEnabled
            p[SettingsKeys.SNIFF_OVERRIDE_DESTINATION] = s.sniffOverrideDestination
            p[SettingsKeys.SNIFF_RESOLVE_DESTINATION] = s.sniffResolveDestination
            p[SettingsKeys.DNS_ROUTING] = s.dnsRouting
            p[SettingsKeys.FAKE_DNS] = s.fakeDns
            p[SettingsKeys.RESET_CONNECTIONS_ON_NETWORK_CHANGE] = s.resetConnectionsOnNetworkChange
            p[SettingsKeys.NETWORK_RULES] = s.networkRules
            p[SettingsKeys.TRAVEL_MODE] = s.travelMode
            p[SettingsKeys.WIFI_PROFILE_ID] = s.wifiProfileId
            p[SettingsKeys.MOBILE_PROFILE_ID] = s.mobileProfileId
            p[SettingsKeys.SUBSCRIPTION_NOTES] = s.subscriptionNotes
            p[SettingsKeys.ROOT_REDIRECT] = s.rootRedirect
            p[SettingsKeys.PERAPP_RESUME] = s.perAppResume.name
            p[SettingsKeys.AUTO_FAILOVER] = s.autoFailover
            p[SettingsKeys.APP_ICON] = s.appIcon
            p[SettingsKeys.CRASH_REPORTING] = s.crashReporting
            p[SettingsKeys.TCP_FAST_OPEN] = s.tcpFastOpen
            p[SettingsKeys.UTLS_FP] = s.utlsFingerprint
            p[SettingsKeys.SNI_OVERRIDE] = s.sniOverride
            p[SettingsKeys.RU_DIRECT] = s.ruDirect
            p[SettingsKeys.CUSTOM_RULE_SETS_STR] = s.customRuleSets.map { it.trim() }.filter { it.startsWith("http") }.joinToString("\n")
            p[SettingsKeys.APPEARANCE_PREVIEW] = s.appearancePreview
            p[SettingsKeys.APPEARANCE_PRESET] = s.appearancePreset
            p[SettingsKeys.CUSTOM_PRESETS] = encodeCustomPresets(s.customPresets)
            p[SettingsKeys.ACCENT_RECENT] = formatRecentAccents(s.accentRecent)
            p[SettingsKeys.THEME_SCHEDULE] = s.themeSchedule
            p[SettingsKeys.THEME_SCHED_FROM] = s.themeSchedFrom
            p[SettingsKeys.THEME_SCHED_TO] = s.themeSchedTo
            p[SettingsKeys.THEME_SCHED_MODE] = s.themeSchedMode
            p[SettingsKeys.CONTRAST_LEVEL] = s.contrastLevel
            p[SettingsKeys.AMOLED_DEPTH] = s.amoledDepth
            p[SettingsKeys.AMOLED_TINT] = s.amoledTint
            p[SettingsKeys.ACCENT_SOURCE] = s.accentSource
            p[SettingsKeys.ACCENT_CHROMA] = s.accentChroma
            p[SettingsKeys.SURFACE_TINT] = s.surfaceTint
            p[SettingsKeys.CONNECTED_MODE] = s.connectedMode
            p[SettingsKeys.ERROR_COLOR] = s.errorColor
            p[SettingsKeys.WORDMARK_ACCENT] = s.wordmarkAccent
            p[SettingsKeys.ROLE_OVERRIDES] = encodeRoleOverrides(s.roleOverrides)
            p[SettingsKeys.FONT_DISPLAY] = s.fontDisplay
            p[SettingsKeys.FONT_BODY] = s.fontBody
            p[SettingsKeys.TEXT_SCALE] = s.textScale
            p[SettingsKeys.FONT_WEIGHT_DELTA] = s.fontWeightDelta
            p[SettingsKeys.TABULAR_NUMS] = s.tabularNums
            p[SettingsKeys.SECTION_CAPS] = s.sectionCaps
            p[SettingsKeys.CORNER_STYLE] = s.cornerStyle
            p[SettingsKeys.UI_DENSITY] = s.uiDensity
            p[SettingsKeys.OUTLINE_WEIGHT] = s.outlineWeight
            p[SettingsKeys.SHOW_DIVIDERS] = s.showDividers
            p[SettingsKeys.DIVIDER_INDENT] = s.dividerIndent
            p[SettingsKeys.CARD_SHADOW] = s.cardShadow
            p[SettingsKeys.HERO_STYLE] = s.heroStyle
            p[SettingsKeys.HERO_SIZE] = s.heroSize
            p[SettingsKeys.HERO_GLYPH] = s.heroGlyph
            p[SettingsKeys.HERO_BREATH] = s.heroBreath
            p[SettingsKeys.HERO_FLOATING] = s.heroFloating
            p[SettingsKeys.TRAFFIC_ROW] = s.trafficRow
            p[SettingsKeys.QUICK_PEEK] = s.quickPeek
            p[SettingsKeys.HOME_BLOCKS] = s.homeBlocks
            p[SettingsKeys.CUR_SRV_LABEL] = s.currentServerLabel
            p[SettingsKeys.LATENCY_PALETTE] = s.latencyPalette
            p[SettingsKeys.LAT_T1] = s.latT1
            p[SettingsKeys.LAT_T2] = s.latT2
            p[SettingsKeys.LAT_T3] = s.latT3
            p[SettingsKeys.LATENCY_METER] = s.latencyMeter
            p[SettingsKeys.SHOW_TAGS] = s.showTags
            p[SettingsKeys.SERVER_TAG_KINDS] = s.serverTagKinds
            p[SettingsKeys.SERVER_ROW] = s.serverRow
            p[SettingsKeys.SELECTION_CUE] = s.selectionCue
            p[SettingsKeys.SELECTION_WASH] = s.selectionWash
            p[SettingsKeys.MOTION_LEVEL] = s.motionLevel
            p[SettingsKeys.RESPECT_SYS_ANIM] = s.respectSystemAnimations
            p[SettingsKeys.BANNER_SHEEN] = s.bannerSheen
            p[SettingsKeys.COLOR_CROSSFADE] = s.colorCrossfade
            p[SettingsKeys.HAPTICS] = s.haptics
            p[SettingsKeys.BG_STYLE] = s.bgStyle
            p[SettingsKeys.BG_IMAGE_DIM] = s.bgImageDim
            p[SettingsKeys.BG_IMAGE_BLUR] = s.bgImageBlur
            p[SettingsKeys.BG_IMAGE_SATURATION] = s.bgImageSaturation
            p[SettingsKeys.BG_IMAGE_ZOOM] = s.bgImageZoom
            p[SettingsKeys.BG_IMAGE_ALIGN] = s.bgImageAlign
            p[SettingsKeys.GLASS_PANELS] = s.glassPanels
            p[SettingsKeys.GLASS_TINT] = s.glassTint
            p[SettingsKeys.NY_SNOW] = s.nySnow
            p[SettingsKeys.NY_SNOW_DENSITY] = s.nySnowDensity
            p[SettingsKeys.NY_SNOW_SIZE] = s.nySnowSize
            p[SettingsKeys.NY_SNOW_SPEED] = s.nySnowSpeed
            p[SettingsKeys.NY_SNOW_WIND] = s.nySnowWind
            p[SettingsKeys.NY_GARLAND] = s.nyGarland
            p[SettingsKeys.NY_GARLAND_STYLE] = s.nyGarlandStyle
            p[SettingsKeys.NY_GARLAND_MODE] = s.nyGarlandMode
            p[SettingsKeys.NY_GARLAND_BRIGHTNESS] = s.nyGarlandBrightness
            p[SettingsKeys.NY_FROST] = s.nyFrost
            p[SettingsKeys.SYSBAR_INK] = s.sysbarInk
            p[SettingsKeys.SPLASH_THEME] = s.splashTheme
            p[SettingsKeys.WG_DNS_TUNNEL] = s.wgDnsThroughTunnel
        }
        if (s.crashReporting) CrashReporter.setEnabled(context, true)
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        store.edit(block)
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.writeSelectedProfile(
        id: String?,
    ) {
        if (id == null) remove(SettingsKeys.SELECTED) else this[SettingsKeys.SELECTED] = id
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.advanceSelectedProfileRevision(): Long {
        val revision = (this[selectedProfileRevisionKey] ?: 0L) + 1L
        this[selectedProfileRevisionKey] = revision
        return revision
    }
}
