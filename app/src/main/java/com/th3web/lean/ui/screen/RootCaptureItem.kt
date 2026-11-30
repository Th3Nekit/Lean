package com.th3web.lean.ui.screen

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.th3web.lean.LeanApp
import com.th3web.lean.core.CoreManager
import com.th3web.lean.core.VpnState
import com.th3web.lean.core.root.RootShell
import com.th3web.lean.data.SettingsDefaults
import com.th3web.lean.ui.components.LeanToggleItem
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RootCaptureItem(isNew: Boolean = false) {
    val context = LocalContext.current
    val app = LeanApp.instance
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val state by CoreManager.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }

    val proxyOnly = settings.serviceMode == SettingsDefaults.SERVICE_MODE_PROXY
    LeanToggleItem(
        LeanIcon.Shield,
        if (settings.rootRedirect && !proxyOnly) LeanColors.Connected else LeanColors.Violet,
        tr("Без VPN через root"),
        when {
            checking -> tr("Ждём ответа root-менеджера…")
            settings.rootRedirect && proxyOnly -> tr("В режиме «Прокси» не действует — перехватывать нечего")
            settings.rootRedirect -> tr("Системного VPN нет: трафик приложений перехватывает iptables")
            else -> tr("Нужен root: Lean работает без VPN, и приложениям нечего найти")
        },
        settings.rootRedirect,
        isNew = isNew,
    ) { on ->
        if (checking) return@LeanToggleItem
        scope.launch {
            if (on) {
                checking = true
                val granted = withContext(Dispatchers.IO) { RootShell.available() }
                checking = false
                if (!granted) {
                    Toast.makeText(
                        context,
                        tr("Root не выдан: разрешите Lean в Magisk, KernelSU или APatch"),
                        Toast.LENGTH_LONG,
                    ).show()
                    return@launch
                }
            }
            app.settings.setRootRedirect(on)
            val live = state
            if (CoreManager.isActive && live is VpnState.Connected) {
                CoreManager.connect(context, live.profileId, restart = true)
            }
        }
    }
}
