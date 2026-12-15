package com.th3web.lean.ui.screen

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.th3web.lean.LeanApp
import com.th3web.lean.core.VpnVisibility
import com.th3web.lean.data.PerAppMode
import com.th3web.lean.data.Settings
import com.th3web.lean.ui.components.SegmentedControl
import com.th3web.lean.ui.tr
import com.th3web.lean.ui.icons.AppIcon
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.icons.LeanIconImage
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.leanGlass
import com.th3web.lean.ui.theme.LeanType

private data class AppEntry(val pkg: String, val label: String, val system: Boolean)

private suspend fun loadAppEntries(context: Context): List<AppEntry> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val launcherPackages = pm.queryIntentActivities(intent, 0)
        .mapNotNull { it.activityInfo?.packageName }
        .toHashSet()
    pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        .asSequence()
        .filter { packageInfo ->
            val hasInternet =
                packageInfo.requestedPermissions?.contains(android.Manifest.permission.INTERNET) == true
            packageInfo.packageName != context.packageName &&
                (hasInternet || packageInfo.packageName in launcherPackages)
        }
        .map { packageInfo ->
            val applicationInfo = packageInfo.applicationInfo
            AppEntry(
                pkg = packageInfo.packageName,
                label = applicationInfo?.loadLabel(pm)?.toString() ?: packageInfo.packageName,
                system = applicationInfo != null &&
                    (applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            )
        }
        .distinctBy(AppEntry::pkg)
        .sortedBy { it.label.lowercase() }
        .toList()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerAppScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = LeanApp.instance.settings
    val settings by repo.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }

    var refreshTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshTick++ }

    var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
    LaunchedEffect(refreshTick) {
        apps = loadAppEntries(context.applicationContext)
    }

    val mode = settings.perAppMode
    val selected = settings.perAppPackages
    val modes = listOf(tr("Выкл"), tr("Только"), tr("Кроме"))
    val modeIndex = when (mode) {
        PerAppMode.OFF -> 0
        PerAppMode.INCLUDE -> 1
        PerAppMode.EXCLUDE -> 2
    }
    val filtered = apps.filter {
        query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true)
    }

    Scaffold(
        containerColor = LeanColors.Background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        LeanIconImage(LeanIcon.Back, tint = LeanColors.TextPrimary, modifier = Modifier.size(22.dp))
                    }
                },
                title = { Text(tr("Раздельный туннель")) },
                actions = {
                    if (mode != PerAppMode.OFF) {
                        TextButton(
                            onClick = {
                                val next = selected + filtered.map { it.pkg }
                                scope.launch { repo.setPerAppPackages(next) }
                            },
                            enabled = filtered.isNotEmpty(),
                        ) {
                            Text(tr("Выбрать все"), color = LeanColors.Accent)
                        }
                        val visible = remember(filtered) { filtered.map { it.pkg }.toSet() }
                        TextButton(
                            onClick = { scope.launch { repo.setPerAppPackages(selected - visible) } },
                            enabled = selected.any { it in visible },
                        ) {
                            Text(tr("Снять все"), color = LeanColors.TextSecondary)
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
        ) {
            SegmentedControl(modes, modeIndex, { i ->
                scope.launch {
                    repo.setPerAppModeRemembering(
                        when (i) {
                            1 -> PerAppMode.INCLUDE
                            2 -> PerAppMode.EXCLUDE
                            else -> PerAppMode.OFF
                        },
                    )
                }
            })
            Spacer(Modifier.height(10.dp))
            if (mode == PerAppMode.OFF) {
                Text(
                    tr("Весь трафик идёт через VPN. Выберите режим, чтобы настроить отдельные приложения."),
                    color = LeanColors.TextTertiary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                val hint = if (mode == PerAppMode.INCLUDE) tr("Через VPN пойдут только отмеченные приложения")
                else tr("Отмеченные приложения пойдут мимо VPN")
                Text(
                    hint + " · " + tr("выбрано: %d").format(selected.size),
                    color = LeanColors.TextSecondary,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                if (mode == PerAppMode.EXCLUDE && apps.isNotEmpty()) {
                    val installedSet = remember(apps) { apps.mapTo(HashSet()) { it.pkg } }
                    val bankCandidates = remember(installedSet) { VpnVisibility.installedCandidates(installedSet) }
                    val ruCandidates = remember(installedSet) { VpnVisibility.installedRuServices(installedSet) }
                    if (bankCandidates.isNotEmpty() || ruCandidates.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (bankCandidates.isNotEmpty()) {
                                val allBanksAdded = selected.containsAll(bankCandidates)
                                FilterChip(
                                    selected = allBanksAdded,
                                    onClick = {
                                        val next = if (allBanksAdded) selected - bankCandidates else selected + bankCandidates
                                        val delta = next.size - selected.size
                                        scope.launch { repo.setPerAppPackages(next) }
                                        if (delta > 0) {
                                            Toast.makeText(
                                                context,
                                                tr("Выведено приложений: %d").format(delta),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                    label = {
                                        Text("${tr("Банки и госуслуги")} (${bankCandidates.size})")
                                    },
                                    leadingIcon = if (allBanksAdded) {
                                        { LeanIconImage(LeanIcon.Check, tint = LeanColors.Accent, modifier = Modifier.size(16.dp)) }
                                    } else {
                                        null
                                    },
                                )
                            }
                            if (ruCandidates.isNotEmpty()) {
                                val allRuAdded = selected.containsAll(ruCandidates)
                                FilterChip(
                                    selected = allRuAdded,
                                    onClick = {
                                        val next = if (allRuAdded) selected - ruCandidates else selected + ruCandidates
                                        val delta = next.size - selected.size
                                        scope.launch { repo.setPerAppPackages(next) }
                                        if (delta > 0) {
                                            Toast.makeText(
                                                context,
                                                tr("Выведено приложений: %d").format(delta),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                    label = {
                                        Text("${tr("Сервисы РФ")} (${ruCandidates.size})")
                                    },
                                    leadingIcon = if (allRuAdded) {
                                        { LeanIconImage(LeanIcon.Check, tint = LeanColors.Accent, modifier = Modifier.size(16.dp)) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { LeanIconImage(LeanIcon.Search, tint = LeanColors.TextSecondary, modifier = Modifier.size(18.dp)) },
                    placeholder = { Text(tr("Поиск приложений…"), color = LeanColors.TextTertiary) },
                    shape = LeanCorner.Input,
                )
                Spacer(Modifier.height(10.dp))
                if (apps.isEmpty()) {
                    Text(tr("Загрузка списка приложений…"), color = LeanColors.TextTertiary, style = MaterialTheme.typography.bodyMedium)
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered.size, key = { filtered[it].pkg }) { idx ->
                        val a = filtered[idx]
                        AppRow(a.label, a.pkg, a.system, a.pkg in selected) {
                            val next = if (a.pkg in selected) selected - a.pkg else selected + a.pkg
                            scope.launch { repo.setPerAppPackages(next) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(label: String, pkg: String, system: Boolean, checked: Boolean, onToggle: () -> Unit) {
    val rowShape = MaterialTheme.shapes.medium
    Card(
        modifier = Modifier.fillMaxWidth().leanGlass(rowShape, LeanColors.Surface),
        shape = rowShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(pkg)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(label, color = LeanColors.TextPrimary, style = LeanType.rowTitle)
                Text(
                    if (system) pkg + " · " + tr("системное") else pkg,
                    color = LeanColors.TextTertiary,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Spacer(Modifier.width(10.dp))
            Checkbox(checked = checked, onCheckedChange = null)
        }
    }
}
