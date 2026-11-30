package com.th3web.lean.core

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import com.th3web.lean.LeanApp
import com.th3web.lean.data.net.BACKGROUND_FLUSH_MS
import com.th3web.lean.data.net.runPingBurst

class SubscriptionRefreshWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as LeanApp
        val s = app.settings.flow.first()
        val subs = app.profiles.state.value.subscriptions
        if (subs.isEmpty()) return Result.success()

        var anySuccess = false
        for (sub in subs) {
            if (app.profiles.updateSubscription(sub.id).isFailure) continue
            anySuccess = true
            if (s.pingOnUpdate && ServerPing.unavailableReason(app, s.pingProtocol) == null) {
                val targets = app.profiles.state.value.profiles
                    .filter { it.subscriptionId == sub.id && !it.excludedFromTest }
                if (targets.isNotEmpty()) {
                    val byId = targets.associateBy { it.id }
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
        return when {
            anySuccess -> Result.success()
            runAttemptCount < MAX_ATTEMPTS -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        const val WORK_NAME = "subscription_refresh"
        private const val MAX_ATTEMPTS = 3
    }
}
