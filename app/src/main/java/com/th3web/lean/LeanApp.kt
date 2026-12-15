package com.th3web.lean

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.th3web.lean.core.LeanForeground
import com.th3web.lean.core.LocalProxyAuth
import com.th3web.lean.core.SubscriptionRefreshWorker
import com.th3web.lean.data.ClientSpoof
import com.th3web.lean.data.HwId
import com.th3web.lean.data.ProfileRepository
import com.th3web.lean.data.SettingsRepository
import com.th3web.lean.ui.theme.LeanPower
import com.th3web.lean.data.net.CrashReporter
import com.th3web.lean.data.net.Http
import com.th3web.lean.data.net.UpdateChecker
import java.util.concurrent.TimeUnit

class LeanApp : Application() {
    val profiles: ProfileRepository by lazy { ProfileRepository(this) }
    val settings: SettingsRepository by lazy { SettingsRepository(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        instance = this
        LocalProxyAuth.install()
        CrashReporter.install(this)
        LeanPower.start(this)
        LeanForeground.track(this)
        com.th3web.lean.ui.NewFeatures.init(this)
        CrashReporter.setEnabled(this, settings.initial.crashReporting)
        Http.deviceLabel = HwId.deviceLabel()
        Http.appVersion = BuildConfig.VERSION_NAME
        val defaultUa = "Lean/${BuildConfig.VERSION_NAME}"
        applySpoof(settings.initial.userAgent, defaultUa)
        appScope.launch {
            settings.flow.collect {
                Http.sendHwid = it.sendHwid
                applySpoof(it.userAgent, defaultUa)
                CrashReporter.setEnabled(this@LeanApp, it.crashReporting)
            }
        }
        appScope.launch {
            if (settings.flow.first().checkAppUpdates) {
                runCatching { UpdateChecker.checkAndNotify(this@LeanApp, BuildConfig.VERSION_NAME) }
            }
        }
        appScope.launch {
            var firstEmission = true
            settings.flow.map { it.bgRefreshMinutes }.distinctUntilChanged().collect { minutes ->
                scheduleBackgroundRefresh(minutes, firstEmission)
                firstEmission = false
            }
        }
        prewarmColdStart()
    }

    private fun applySpoof(token: String, defaultUa: String) {
        val r = ClientSpoof.resolve(token, defaultUa, this)
        Http.userAgent = r.userAgent
        Http.hwid = r.hwid
        Http.extraHeaders = r.extraHeaders
    }

    private fun prewarmColdStart() {
        appScope.launch {
            runCatching {
                profiles.state.value
                settings.state.value
            }
        }
    }

    private fun scheduleBackgroundRefresh(minutes: Int, firstEmission: Boolean) {
        val wm = WorkManager.getInstance(this)
        if (minutes <= 0) {
            wm.cancelUniqueWork(SubscriptionRefreshWorker.WORK_NAME)
            return
        }
        if (!firstEmission) wm.cancelUniqueWork(SubscriptionRefreshWorker.WORK_NAME)
        val request = PeriodicWorkRequestBuilder<SubscriptionRefreshWorker>(
            minutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES,
        )
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .build()
        val policy = if (firstEmission) {
            ExistingPeriodicWorkPolicy.UPDATE
        } else {
            ExistingPeriodicWorkPolicy.KEEP
        }
        wm.enqueueUniquePeriodicWork(
            SubscriptionRefreshWorker.WORK_NAME,
            policy,
            request,
        )
    }

    companion object {
        lateinit var instance: LeanApp
            private set
    }
}
