package com.th3web.lean.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.th3web.lean.LeanApp
import com.th3web.lean.data.resolveProfileSelection

object Automation {
    private const val TAG = "Automation"

    const val ACTION_CONNECT = "com.th3web.lean.CONNECT"
    const val ACTION_DISCONNECT = "com.th3web.lean.DISCONNECT"
    const val ACTION_TOGGLE = "com.th3web.lean.TOGGLE"
    const val ACTION_STATUS = "com.th3web.lean.STATUS"
    const val ACTION_STATUS_RESULT = "com.th3web.lean.STATUS_RESULT"

    const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"

    const val EXTRA_STATUS = "status"

    fun statusName(state: VpnState): String = when (state) {
        is VpnState.Connected -> "CONNECTED"
        VpnState.Connecting -> "CONNECTING"
        VpnState.Stopping -> "DISCONNECTING"
        is VpnState.Error -> "ERROR"
        else -> "DISCONNECTED"
    }

    suspend fun resolveProfileId(app: LeanApp): String? = resolveProfileSelection(
        savedId = app.settings.flow.first().selectedProfileId,
        profiles = app.profiles.state.value.profiles,
    )

    suspend fun connectSilently(context: Context): Boolean {
        if (VpnService.prepare(context) != null) {
            Log.w(TAG, "connect skipped: VPN consent not granted yet (connect from the app once)")
            return false
        }
        val profileId = resolveProfileId(LeanApp.instance)
        if (profileId == null) {
            Log.w(TAG, "connect skipped: no saved profile to connect to")
            return false
        }
        CoreManager.connect(context, profileId)
        return true
    }

    suspend fun connectOnBoot(context: Context) {
        if (!LeanApp.instance.settings.flow.first().autoConnect) {
            Log.i(TAG, "boot connect skipped: autoConnect is off")
            return
        }
        if (CoreManager.isActive) return
        connectSilently(context)
    }
}

class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        when (intent.action) {
            Automation.ACTION_CONNECT -> goAsyncLaunch {
                Automation.connectSilently(appContext)
            }

            Automation.ACTION_DISCONNECT -> CoreManager.disconnect(appContext)

            Automation.ACTION_TOGGLE -> goAsyncLaunch {
                if (CoreManager.isActive) CoreManager.disconnect(appContext)
                else Automation.connectSilently(appContext)
            }

            Automation.ACTION_STATUS -> appContext.sendBroadcast(
                Intent(Automation.ACTION_STATUS_RESULT)
                    .putExtra(Automation.EXTRA_STATUS, Automation.statusName(CoreManager.state.value)),
            )

            Intent.ACTION_BOOT_COMPLETED,
            Automation.ACTION_QUICKBOOT_POWERON,
            -> goAsyncLaunch {
                Automation.connectOnBoot(appContext)
            }
        }
    }

    private fun goAsyncLaunch(block: suspend () -> Unit) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                block()
            } finally {
                pending.finish()
            }
        }
    }
}
