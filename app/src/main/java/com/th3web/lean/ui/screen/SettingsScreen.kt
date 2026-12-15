package com.th3web.lean.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.th3web.lean.ui.NewFeature
import com.th3web.lean.ui.NewFeatures
import com.th3web.lean.ui.Routes
import com.th3web.lean.ui.tr
import com.th3web.lean.ui.components.LeanBadge
import com.th3web.lean.ui.components.LeanSectionLabel
import com.th3web.lean.ui.components.NewTag
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.icons.LeanIconImage
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanMetrics
import com.th3web.lean.ui.theme.leanGlass

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onNavigate: (String) -> Unit, onBack: () -> Unit) {
    Scaffold(
        containerColor = LeanColors.Background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        LeanIconImage(LeanIcon.Back, tint = LeanColors.TextPrimary, modifier = Modifier.size(22.dp))
                    }
                },
                title = { Text(tr("Настройки")) },
                actions = {
                    IconButton(onClick = { onNavigate(Routes.SETTINGS_SEARCH) }) {
                        Box {
                            LeanIconImage(LeanIcon.Search, tint = LeanColors.TextSecondary, modifier = Modifier.size(20.dp))
                            if (NewFeatures.isNew(NewFeature.SETTINGS_SEARCH)) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(LeanColors.Accent),
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = LeanColors.Background,
                    scrolledContainerColor = LeanColors.Surface,
                    titleContentColor = LeanColors.TextPrimary,
                    navigationIconContentColor = LeanColors.TextPrimary,
                    actionIconContentColor = LeanColors.TextSecondary,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(2.dp))
            LeanSectionLabel(tr("Разделы"))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                HubTile(
                    LeanIcon.Palette,
                    LeanColors.Accent,
                    tr("Внешний вид"),
                    tr("Образы · Цвет · Шрифты"),
                    isNew = NewFeatures.anyNew(NewFeature.SUBSCRIPTION_NOTES, NewFeature.NEW_YEAR_THEME),
                ) { onNavigate(Routes.HUB_APPEARANCE) }
                HubTile(
                    LeanIcon.Cable,
                    LeanColors.Ember,
                    tr("Соединение"),
                    tr("Маршруты · Туннель · Защита"),
                    isNew = NewFeatures.anyNew(
                        NewFeature.ROUTING_MODE,
                        NewFeature.VPN_VISIBILITY,
                        NewFeature.ROOT_CAPTURE,
                        NewFeature.PROXY_AUTH,
                    ),
                ) { onNavigate(Routes.HUB_CONNECTION) }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                HubTile(LeanIcon.Cloud, LeanColors.Blue, tr("Провайдер и пинг"), tr("Подписка · Пинг · TCP")) { onNavigate(Routes.HUB_PROVIDER) }
                HubTile(LeanIcon.Info, LeanColors.EmberRed, tr("О Lean"), tr("Версия · Благодарности")) { onNavigate(Routes.HUB_ABOUT) }
            }

            Spacer(Modifier.height(2.dp))
            LeanSectionLabel(tr("Быстрый доступ"))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                QuickTile(LeanIcon.Apps, LeanColors.Violet, tr("Приложения")) { onNavigate(Routes.PER_APP) }
                QuickTile(LeanIcon.Lan, LeanColors.Blue, tr("DNS")) { onNavigate(Routes.DNS) }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                QuickTile(LeanIcon.Dots, LeanColors.TextSecondary, tr("Логи")) { onNavigate(Routes.LOGS) }
                QuickTile(LeanIcon.Lang, LeanColors.Ember, tr("Язык")) { onNavigate(Routes.LANGUAGE) }
            }
        }
    }
}

@Composable
private fun tileBorder(): BorderStroke? {
    val width = LeanMetrics.outlineWidth
    return if (width <= 0.dp) null else BorderStroke(width, LeanColors.Outline)
}

@Composable
private fun RowScope.QuickTile(icon: LeanIcon, accent: Color, title: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = LeanCorner.TopBar,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = tileBorder(),
        modifier = Modifier
            .weight(1f)
            .height(72.dp)
            .leanGlass(LeanCorner.TopBar, LeanColors.Surface),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LeanBadge(icon, accent, size = 32.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                title,
                color = LeanColors.TextPrimary,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun RowScope.HubTile(
    icon: LeanIcon,
    accent: Color,
    title: String,
    subtitle: String,
    isNew: Boolean = false,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = LeanCorner.TopBar,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = tileBorder(),
        modifier = Modifier
            .weight(1f)
            .height(150.dp)
            .leanGlass(LeanCorner.TopBar, LeanColors.Surface),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                LeanBadge(icon, accent, size = 42.dp)
                Spacer(Modifier.weight(1f))
                if (isNew) NewTag()
            }
            Column {
                Text(title, color = LeanColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = LeanColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
