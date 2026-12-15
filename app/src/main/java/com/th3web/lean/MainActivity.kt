package com.th3web.lean

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import com.th3web.lean.core.Automation
import com.th3web.lean.core.CoreManager
import com.th3web.lean.core.ServerPing
import com.th3web.lean.data.net.BACKGROUND_FLUSH_MS
import com.th3web.lean.data.net.SubscriptionHwidRequired
import com.th3web.lean.data.net.runPingBurst
import com.th3web.lean.data.resolveProfileSelection
import com.th3web.lean.ui.LaunchScreen
import com.th3web.lean.ui.LeanRoot
import com.th3web.lean.ui.components.hwidRejectedMessage
import com.th3web.lean.ui.theme.LeanAppearance
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanOptions
import com.th3web.lean.ui.theme.LeanTheme
import com.th3web.lean.ui.theme.appearanceSpec
import com.th3web.lean.ui.theme.nightWindowNow
import com.th3web.lean.ui.theme.wallpaperSeedOrNull
import com.th3web.lean.ui.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var deepLinkVerb by mutableStateOf<String?>(null)

    private var deepLinkImport by mutableStateOf<ImportRequest?>(null)

    private data class ImportRequest(val url: String, val name: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        val initial = LeanApp.instance.settings.initial
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val spec = initial.appearanceSpec(
            systemDark = systemDark,
            nightNow = nightWindowNow(initial),
            wallpaperSeed = wallpaperSeedOrNull(this, initial),
        )
        if (spec.splashTheme) {
            setTheme(
                when (spec.mode) {
                    "light" -> R.style.Theme_Lean_Light
                    "amoled" -> R.style.Theme_Lean_Amoled
                    else -> R.style.Theme_Lean
                },
            )
        }
        applyEdgeToEdge(lightTheme = spec.light, ink = spec.sysbarInk)
        LeanAppearance.apply(spec)
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            deepLinkVerb = parseDeepLink(intent)
            deepLinkImport = parseImportLink(intent)
        }
        onBackPressedDispatcher.addCallback(this) { moveTaskToBack(true) }
        setContent {
            LeanTheme {
                val context = LocalContext.current
                var pendingProfileId by rememberSaveable { mutableStateOf<String?>(null) }

                val lightBars = LeanColors.light
                val barInk = LeanOptions.sysbarInk
                LaunchedEffect(lightBars, barInk) {
                    applyEdgeToEdge(lightTheme = lightBars, ink = barInk)
                }

                val vpnConsent = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult(),
                ) { result ->
                    if (result.resultCode == Activity.RESULT_OK) {
                        pendingProfileId?.let { CoreManager.connect(context, it) }
                    } else if (pendingProfileId != null) {
                        Toast.makeText(context, tr("Разрешение VPN не выдано"), Toast.LENGTH_SHORT).show()
                    }
                    pendingProfileId = null
                }

                val startConnect: (String) -> Unit = { profileId ->
                    val prepare = VpnService.prepare(context)
                    if (prepare != null) {
                        pendingProfileId = profileId
                        vpnConsent.launch(prepare)
                    } else {
                        CoreManager.connect(context, profileId)
                    }
                }

                val notifPermission = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                LaunchedEffect(Unit) {
                    val app = LeanApp.instance
                    val s = app.settings.flow.first()
                    if (s.pingOnLaunch) {
                        val targets = if (ServerPing.unavailableReason(app, s.pingProtocol) != null) {
                            emptyList()
                        } else {
                            app.profiles.state.value.profiles.filterNot { it.excludedFromTest }
                        }
                        if (targets.isNotEmpty()) {
                            val byId = targets.associateBy { it.id }
                            launch {
                                delay(LAUNCH_PING_SETTLE_MS)
                                runPingBurst(
                                    ids = targets.map { it.id },
                                    flushEveryMs = BACKGROUND_FLUSH_MS,
                                    measure = { id -> ServerPing.measure(app, byId.getValue(id).outbound, s) },
                                    publish = { app.profiles.updateLatencies(it) },
                                )
                                app.profiles.persistLatencies()
                            }
                        }
                    }
                    if (s.autoUpdate) {
                        val now = System.currentTimeMillis()
                        app.profiles.state.value.subscriptions.forEach { sub ->
                            val interval = sub.updateIntervalMs.takeIf { it > 0 }
                                ?.coerceAtLeast(900_000L)
                                ?.coerceAtMost(USAGE_STALE_MS)
                            if (interval == null || now - sub.lastUpdated >= interval) {
                                launch {
                                    val ok = app.profiles.updateSubscription(sub.id).isSuccess
                                    if (ok && s.pingOnUpdate &&
                                        ServerPing.unavailableReason(app, s.pingProtocol) == null
                                    ) {
                                        val subTargets = app.profiles.state.value.profiles
                                            .filter { it.subscriptionId == sub.id && !it.excludedFromTest }
                                        if (subTargets.isNotEmpty()) {
                                            val subById = subTargets.associateBy { it.id }
                                            runPingBurst(
                                                ids = subTargets.map { it.id },
                                                flushEveryMs = BACKGROUND_FLUSH_MS,
                                                measure = { id ->
                                                    ServerPing.measure(app, subById.getValue(id).outbound, s)
                                                },
                                                publish = { app.profiles.updateLatencies(it) },
                                            )
                                            app.profiles.persistLatencies()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (s.autoConnect && deepLinkVerb == null && !CoreManager.isActive) {
                        val pid = resolveProfileSelection(
                            savedId = s.selectedProfileId,
                            profiles = app.profiles.state.value.profiles,
                        )
                        if (pid != null && VpnService.prepare(context) == null) {
                            CoreManager.connect(context, pid)
                        }
                    }
                }

                val verb = deepLinkVerb
                LaunchedEffect(verb) {
                    if (verb == null) return@LaunchedEffect
                    when (verb) {
                        "disconnect" -> CoreManager.disconnect(context)
                        "connect" -> if (!CoreManager.isActive) {
                            Automation.resolveProfileId(LeanApp.instance)?.let(startConnect)
                        }
                        "toggle" -> if (CoreManager.isActive) {
                            CoreManager.disconnect(context)
                        } else {
                            Automation.resolveProfileId(LeanApp.instance)?.let(startConnect)
                        }
                    }
                    deepLinkVerb = null
                }

                val importReq = deepLinkImport
                if (importReq != null) {
                    val host = remember(importReq.url) {
                        runCatching { Uri.parse(importReq.url).host }.getOrNull().orEmpty()
                    }
                    val scope = rememberCoroutineScope()
                    AlertDialog(
                        onDismissRequest = { deepLinkImport = null },
                        title = { Text(tr("Добавить подписку?")) },
                        text = {
                            Text(
                                if (host.isBlank()) {
                                    tr("Ссылка получена из другого приложения.")
                                } else {
                                    tr("Ссылка получена из другого приложения.\n\nИсточник: %s").format(host)
                                },
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                deepLinkImport = null
                                scope.launch {
                                    val result = LeanApp.instance.profiles
                                        .addSubscription(importReq.name, importReq.url)
                                    val msg = result.fold(
                                        onSuccess = { count ->
                                            tr("Подписка добавлена: %d серверов").format(count)
                                        },
                                        onFailure = { error ->
                                            if (error is SubscriptionHwidRequired) {
                                                hwidRejectedMessage(LeanApp.instance.settings.state.value.sendHwid)
                                            } else {
                                                tr("Не удалось импортировать подписку")
                                            }
                                        },
                                    )
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            }) { Text(tr("Добавить")) }
                        },
                        dismissButton = {
                            TextButton(onClick = { deepLinkImport = null }) { Text(tr("Отмена")) }
                        },
                    )
                }

                Box {
                    LeanRoot(
                        onConnect = startConnect,
                        onDisconnect = { CoreManager.disconnect(context) },
                    )
                    LaunchScreen()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            val settings = LeanApp.instance.settings.state.value
            if (settings.autoUpdate) {
                LeanApp.instance.profiles.refreshStaleSubscriptions(USAGE_STALE_MS)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseDeepLink(intent)?.let { deepLinkVerb = it }
        parseImportLink(intent)?.let { deepLinkImport = it }
    }

    private fun applyEdgeToEdge(lightTheme: Boolean, ink: String = "auto") {
        val transparent = android.graphics.Color.TRANSPARENT
        val darkIcons = when (ink) {
            "light" -> false
            "dark" -> true
            else -> lightTheme
        }
        if (darkIcons) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(transparent, transparent),
                navigationBarStyle = SystemBarStyle.light(transparent, transparent),
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(transparent),
                navigationBarStyle = SystemBarStyle.dark(transparent),
            )
        }
    }

    private fun parseDeepLink(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (intent.action != Intent.ACTION_VIEW) return null
        if (!"lean".equals(data.scheme, ignoreCase = true)) return null
        return data.host?.lowercase()
            ?.takeIf { it == "connect" || it == "disconnect" || it == "toggle" }
    }

    private fun parseImportLink(intent: Intent?): ImportRequest? {
        val data = intent?.data ?: return null
        if (intent.action != Intent.ACTION_VIEW) return null
        if (!"lean".equals(data.scheme, ignoreCase = true)) return null
        val host = data.host?.lowercase()
        if (host != "import-sub" && host != "install-config") return null
        val url = data.getQueryParameter("url")?.trim().orEmpty()
        if (url.isBlank()) return null
        val name = data.getQueryParameter("name")?.trim().orEmpty()
        return ImportRequest(url = url, name = name)
    }
}

private const val LAUNCH_PING_SETTLE_MS = 900L

private const val USAGE_STALE_MS = 900_000L
