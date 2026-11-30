package com.th3web.lean.ui.screen

import com.th3web.lean.ui.NewFeature
import com.th3web.lean.ui.NewFeatures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.th3web.lean.ui.SettingsEntry
import com.th3web.lean.ui.SettingsIndex
import com.th3web.lean.ui.components.LeanBadge
import com.th3web.lean.ui.components.LeanDivider
import com.th3web.lean.ui.components.LeanGroup
import com.th3web.lean.ui.components.LeanSectionLabel
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.icons.LeanIconImage
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanType
import com.th3web.lean.ui.tr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSearchScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        NewFeatures.markSeen(NewFeature.SETTINGS_SEARCH)
    }
    val results = remember(query) { SettingsIndex.search(query) }

    Scaffold(
        containerColor = LeanColors.Background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        LeanIconImage(LeanIcon.Back, tint = LeanColors.TextPrimary, modifier = Modifier.size(22.dp))
                    }
                },
                title = {
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(tr("Найти настройку"), color = LeanColors.TextTertiary, style = LeanType.rowTitle)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = LeanType.rowTitle.copy(color = LeanColors.TextPrimary),
                            cursorBrush = SolidColor(LeanColors.Accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                },
                actions = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            LeanIconImage(
                                LeanIcon.Plus,
                                tint = LeanColors.TextSecondary,
                                modifier = Modifier.size(18.dp).rotate(45f),
                            )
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
        val shown = if (query.isBlank()) SettingsIndex.popular else results
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            LeanSectionLabel(if (query.isBlank()) tr("Часто ищут") else tr("Найдено"))
            if (query.isNotBlank() && results.isEmpty()) {
                Text(
                    tr("Ничего не нашлось. Попробуйте одно слово: «dns», «пинг», «обои»."),
                    color = LeanColors.TextSecondary,
                    style = LeanType.meta,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        LeanGroup {
                            shown.forEachIndexed { i, entry ->
                                if (i > 0) LeanDivider()
                                SearchRow(entry, query) {
                                    keyboard?.hide()
                                    onNavigate(entry.route)
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchRow(entry: SettingsEntry, query: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { LeanBadge(entry.icon, LeanColors.TextSecondary) },
        headlineContent = {
            Text(highlight(tr(entry.title), query), color = LeanColors.TextPrimary, style = LeanType.rowTitle)
        },
        supportingContent = {
            Text(
                entry.where.split(" · ").joinToString(" › ") { tr(it) },
                color = LeanColors.TextSecondary,
                style = LeanType.meta,
            )
        },
        trailingContent = {
            LeanIconImage(LeanIcon.Chev, tint = LeanColors.TextTertiary, modifier = Modifier.size(16.dp))
        },
    )
}

private fun highlight(title: String, query: String): AnnotatedString {
    val q = query.trim()
    if (q.isEmpty()) return AnnotatedString(title)
    val at = title.lowercase().replace('ё', 'е').indexOf(q.lowercase().replace('ё', 'е'))
    if (at < 0) return AnnotatedString(title)
    return buildAnnotatedString {
        append(title.substring(0, at))
        withStyle(SpanStyle(color = LeanColors.Accent)) { append(title.substring(at, at + q.length)) }
        append(title.substring(at + q.length))
    }
}
