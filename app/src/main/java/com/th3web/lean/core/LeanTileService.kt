package com.th3web.lean.core

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.th3web.lean.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import com.th3web.lean.LeanApp
import com.th3web.lean.MainActivity
import com.th3web.lean.data.resolveProfileSelection
import com.th3web.lean.ui.tr

class LeanTileService : TileService() {
    private var scope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        scope?.cancel()
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { scope = it }
        s.launch { CoreManager.state.collect { render(it) } }
    }

    override fun onStopListening() {
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    private fun render(state: VpnState) {
        val tile = qsTile ?: return
        val active = state is VpnState.Connected || state is VpnState.Connecting ||
            state is VpnState.Stopping
        val hasProfiles = LeanApp.instance.profiles.state.value.profiles.isNotEmpty()
        tile.state = when {
            !active && !hasProfiles -> Tile.STATE_UNAVAILABLE
            active -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.label = "Lean VPN"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_mono_mark)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !active && !hasProfiles -> tr("Нет серверов")
                state is VpnState.Connected -> tr("Подключено")
                state is VpnState.Connecting -> tr("Подключение…")
                state is VpnState.Stopping -> tr("Отключение…")
                state is VpnState.Error -> tr("Ошибка")
                else -> tr("Отключено")
            }
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        when (CoreManager.state.value) {
            is VpnState.Connected, is VpnState.Connecting -> CoreManager.disconnect(this)
            is VpnState.Stopping -> {}
            else -> connect()
        }
    }

    private fun connect() {
        if (VpnService.prepare(this) != null) {
            openApp()
            return
        }
        val app = LeanApp.instance
        val id = resolveProfileSelection(
            savedId = app.settings.state.value.selectedProfileId,
            profiles = app.profiles.state.value.profiles,
        )
        if (id == null) {
            openApp()
            return
        }
        showConnectingOptimistically()
        CoreManager.connect(this, id)
    }

    private fun showConnectingOptimistically() {
        val tile = qsTile ?: return
        tile.state = Tile.STATE_ACTIVE
        tile.label = "Lean VPN"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_mono_mark)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = tr("Подключение…")
        }
        tile.updateTile()
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
