package com.th3web.lean.ui.screen

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.th3web.lean.LeanApp
import com.th3web.lean.core.CoreManager
import com.th3web.lean.core.VpnState
import com.th3web.lean.core.VpnVisibility
import com.th3web.lean.data.PerAppMode
import com.th3web.lean.data.SettingsDefaults
import com.th3web.lean.ui.NewFeature
import com.th3web.lean.ui.Routes
import com.th3web.lean.ui.rememberNew
import com.th3web.lean.ui.components.LeanDivider
import com.th3web.lean.ui.components.LeanGroup
import com.th3web.lean.ui.components.LeanNavItem
import com.th3web.lean.ui.components.LeanSectionLabel
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.openUrl
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanOptions
import com.th3web.lean.ui.theme.LeanType
import com.th3web.lean.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HIDER_PROJECT_URL = "https://github.com/okhsunrog/vpnhide"

@Composable
fun VpnVisibilityScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val app = LeanApp.instance
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val state by CoreManager.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var installed by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(Unit) { installed = withContext(Dispatchers.IO) { installedPackages(context) } }
    val candidates = remember(installed) { VpnVisibility.installedCandidates(installed) }
    val rootLikely = remember(installed) { VpnVisibility.rootLikely(installed) }
    val hider = remember(installed) { VpnVisibility.hiderInstalled(installed) }
    val alreadyOut = candidates.isNotEmpty() &&
        settings.perAppMode == PerAppMode.EXCLUDE &&
        settings.perAppPackages.containsAll(candidates)
    val rootNew = rememberNew(NewFeature.ROOT_CAPTURE)
    val rootOn = settings.rootRedirect && settings.serviceMode != SettingsDefaults.SERVICE_MODE_PROXY

    HubScaffold(tr("Приложения видят VPN"), onBack) {
        Text(
            tr(
                "Пока Lean работает как VPN, Android сам сообщает каждому приложению, что " +
                    "сеть — VPN, и показывает интерфейс туннеля. Спрятать это изнутри VPN " +
                    "нельзя, зато с root можно обойтись без VPN совсем.",
            ),
            color = LeanColors.TextSecondary,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )

        LeanSectionLabel(tr("Без VPN"))
        LeanGroup { RootCaptureItem(isNew = rootNew) }

        LeanSectionLabel(tr("Как это работает"))
        HowItWorksCard(capturing = rootOn && state is VpnState.Connected)

        LeanSectionLabel(tr("Без root"))
        LeanGroup {
            LeanNavItem(
                LeanIcon.Apps,
                if (alreadyOut) LeanColors.Connected else LeanColors.Accent,
                tr("Вывести банки и госуслуги из туннеля"),
                when {
                    candidates.isEmpty() -> tr("Таких приложений на устройстве не нашлось")
                    alreadyOut -> tr("Уже выведены — проверить список")
                    rootOn -> tr("Их трафик пойдёт мимо Lean, прямо через оператора")
                    else -> tr("Их трафик пойдёт мимо VPN, и VPN они не увидят")
                },
                value = if (candidates.isEmpty()) null else candidates.size.toString(),
            ) {
                if (candidates.isEmpty()) {
                    onNavigate(Routes.PER_APP)
                    return@LeanNavItem
                }
                scope.launch {
                    val next = VpnVisibility.withExcluded(settings.perAppPackages, candidates)
                    app.settings.setPerAppPackages(next)
                    app.settings.setPerAppModeRemembering(PerAppMode.EXCLUDE)
                    val live = state
                    if (CoreManager.isActive && live is VpnState.Connected) {
                        CoreManager.connect(context, live.profileId, restart = true)
                    }
                    Toast.makeText(
                        context,
                        tr("Выведено приложений: %d").format(candidates.size),
                        Toast.LENGTH_SHORT,
                    ).show()
                    onNavigate(Routes.PER_APP)
                }
            }
            LeanDivider()
            LeanNavItem(
                LeanIcon.Split,
                LeanColors.Blue,
                tr("Раздельный туннель"),
                tr("Добавить или убрать приложения вручную"),
            ) { onNavigate(Routes.PER_APP) }
        }

        LeanSectionLabel(tr("Скрыть сам VPN"))
        LeanGroup {
            LeanNavItem(
                LeanIcon.Shield,
                if (hider) LeanColors.Connected else LeanColors.TextSecondary,
                tr("Системный модуль"),
                when {
                    hider -> tr("Модуль скрытия найден — настройте список приложений в нём")
                    rootLikely -> tr("Если нужен именно VPN: модуль Magisk/KernelSU прячет его от выбранных приложений")
                    else -> tr("Нужен root: модуль Magisk/KernelSU прячет VPN от выбранных приложений")
                },
            ) { context.openUrl(HIDER_PROJECT_URL) }
        }
        Text(
            tr(
                "Модуль подменяет ответы системы о сети для выбранных приложений. Он нужен, " +
                    "если оставаться VPN важно — например, ради UDP-звонков через туннель. " +
                    "Lean с ним не связан и ничего ему не передаёт.",
            ),
            color = LeanColors.TextSecondary,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun HowItWorksCard(capturing: Boolean) {
    val dot = if (capturing) LeanColors.Accent else LeanColors.TextTertiary
    val rail = if (capturing) LeanColors.Accent else LeanColors.Hairline
    LeanGroup {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)) {
            HowStep(
                tr("Lean не поднимает VPN"),
                tr("Ядро слушает два порта на самом телефоне: один для TCP, другой для DNS."),
                dot,
            )
            HowRail(rail)
            HowStep(
                tr("Система заворачивает трафик по приложению"),
                tr(
                    "Правила iptables от root отправляют на эти порты TCP и запросы DNS " +
                        "выбранных приложений. При отключении правила снимаются.",
                ),
                dot,
            )
            HowRail(rail)
            HowStep(
                tr("Для приложения ничего не меняется"),
                tr("Куда шло соединение, ядро узнаёт у системы, поэтому адрес и порт остаются прежними."),
                dot,
            )
            HowRail(rail)
            HowStep(
                tr("Признаков VPN не остаётся"),
                tr(
                    "Нет значка в строке состояния, нет интерфейса tun, сеть не помечена как " +
                        "VPN. Порты Lean закрыты для других приложений, поэтому их не найти и " +
                        "сканированием.",
                ),
                dot,
            )
        }
        CardRule()
        NoteBlock(
            tr("Старые соединения сбрасываются"),
            tr(
                "Когда VPN включается или выключается, Android сам обрывает соединения " +
                    "приложений, и они переподключаются уже через туннель. Правила iptables " +
                    "так не делают: соединение, открытое до них, остаётся на прямом пути, пока " +
                    "не закроется само. Мессенджеры держат свои соединения часами — поэтому " +
                    "Telegram продолжал идти напрямую, когда остальные приложения уже шли " +
                    "через Lean. Теперь при включении перехвата Lean сбрасывает такие " +
                    "соединения, и приложение переподключается через туннель сразу. Локальную " +
                    "сеть и приложения, выведенные из туннеля, сброс не трогает.",
            ),
        )
        CardRule()
        NoteBlock(
            tr("Что идёт мимо Lean"),
            tr(
                "QUIC у перехваченных приложений закрыт, чтобы браузеры и видео перешли на " +
                    "TCP. Остальной UDP — звонки и игры — идёт напрямую: прозрачно вести UDP " +
                    "без системных прав нельзя. Напрямую идут и выведенные из туннеля " +
                    "приложения, и собственные запросы Lean: подписки и обновления.",
            ),
        )
    }
}

@Composable
private fun HowStep(title: String, detail: String, dot: Color) {
    Row(Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.width(RailWidth).padding(top = 6.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.size(DotSize).clip(CircleShape).background(dot))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = LeanColors.TextPrimary, style = LeanType.rowTitle)
            Spacer(Modifier.height(2.dp))
            Text(detail, color = LeanColors.TextSecondary, style = LeanType.meta)
        }
    }
}

@Composable
private fun HowRail(rail: Color) {
    Box(
        modifier = Modifier.width(RailWidth).padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(1.dp).height(12.dp).background(rail))
    }
}

@Composable
private fun NoteBlock(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(title, color = LeanColors.TextPrimary, style = LeanType.rowTitle)
        Spacer(Modifier.height(4.dp))
        Text(body, color = LeanColors.TextSecondary, style = LeanType.meta)
    }
}

@Composable
private fun CardRule() {
    if (!LeanOptions.showDividers) {
        Spacer(Modifier.height(1.dp))
        return
    }
    HorizontalDivider(color = LeanColors.Hairline, thickness = 1.dp, modifier = Modifier.padding(start = 16.dp))
}

private val RailWidth = 18.dp
private val DotSize = 8.dp

private fun installedPackages(context: Context): Set<String> =
    runCatching {
        context.packageManager.getInstalledPackages(0).mapTo(HashSet()) { it.packageName }
    }.getOrDefault(emptySet())
