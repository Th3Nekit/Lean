package com.th3web.lean.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.th3web.lean.data.ServerDiffItem
import com.th3web.lean.data.ServerUpdateItem
import com.th3web.lean.data.SubscriptionDiff
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanOptions
import com.th3web.lean.ui.theme.LeanType
import com.th3web.lean.ui.tr

private const val FILTER_ALL = 0
private const val FILTER_ADDED = 1
private const val FILTER_UPDATED = 2
private const val FILTER_REMOVED = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionDiffSheet(
    diff: SubscriptionDiff,
    onDismiss: () -> Unit,
    onPingAdded: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filter by remember(diff) { mutableIntStateOf(FILTER_ALL) }
    val nonEmptyBuckets = listOf(diff.added.isNotEmpty(), diff.updated.isNotEmpty(), diff.removed.isNotEmpty()).count { it }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = LeanCorner.Sheet,
        containerColor = LeanColors.Surface,
        contentColor = LeanColors.TextPrimary,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.56f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
        ) {
            Text(
                text = tr("Подписка обновлена"),
                style = MaterialTheme.typography.labelMedium,
                color = LeanColors.Accent,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = diff.subscriptionName.ifBlank { tr("Подписка") },
                style = MaterialTheme.typography.titleLarge,
                color = LeanColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            val countLine = if (diff.previousCount == diff.currentCount) {
                if (diff.hasChanges) {
                    tr("Серверов: %d").format(diff.currentCount)
                } else {
                    tr("Серверов: %d · без изменений").format(diff.currentCount)
                }
            } else {
                tr("Серверов: %d → %d").format(diff.previousCount, diff.currentCount)
            }
            Text(
                text = countLine,
                style = LeanType.meta,
                color = LeanColors.TextSecondary,
            )

            Spacer(Modifier.height(16.dp))

            if (!diff.hasChanges) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(LeanCorner.Card)
                        .background(LeanColors.SurfaceElevated)
                        .border(1.dp, LeanColors.Outline, LeanCorner.Card)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LeanBadge(LeanIcon.Check, LeanColors.Connected, size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = tr("Подписка актуальна"),
                            style = LeanType.rowTitle,
                            color = LeanColors.TextPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tr("Состав и параметры серверов не изменились."),
                            style = LeanType.meta,
                            color = LeanColors.TextSecondary,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DiffStatTile(
                        prefix = "+",
                        count = diff.added.size,
                        label = tr("Появились"),
                        accent = LeanColors.Connected,
                    )
                    DiffStatTile(
                        prefix = "~",
                        count = diff.updated.size,
                        label = tr("Обновились"),
                        accent = LeanColors.Accent,
                    )
                    DiffStatTile(
                        prefix = "−",
                        count = diff.removed.size,
                        label = tr("Пропали"),
                        accent = LeanColors.Error,
                    )
                }

                if (nonEmptyBuckets > 1) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = filter == FILTER_ALL,
                            onClick = { filter = FILTER_ALL },
                            label = { Text(tr("Все")) },
                        )
                        if (diff.added.isNotEmpty()) {
                            FilterChip(
                                selected = filter == FILTER_ADDED,
                                onClick = { filter = FILTER_ADDED },
                                label = { Text("${tr("Появились")} (${diff.added.size})") },
                            )
                        }
                        if (diff.updated.isNotEmpty()) {
                            FilterChip(
                                selected = filter == FILTER_UPDATED,
                                onClick = { filter = FILTER_UPDATED },
                                label = { Text("${tr("Обновились")} (${diff.updated.size})") },
                            )
                        }
                        if (diff.removed.isNotEmpty()) {
                            FilterChip(
                                selected = filter == FILTER_REMOVED,
                                onClick = { filter = FILTER_REMOVED },
                                label = { Text("${tr("Пропали")} (${diff.removed.size})") },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 4.dp),
                ) {
                    if (diff.added.isNotEmpty() && (filter == FILTER_ALL || filter == FILTER_ADDED)) {
                        item(key = "sec-added") {
                            DiffSectionCard(
                                title = tr("Появились"),
                                count = diff.added.size,
                                tint = LeanColors.Connected,
                            ) {
                                diff.added.forEachIndexed { idx, item ->
                                    if (idx > 0) DiffRowDivider()
                                    DiffServerRow(
                                        symbol = "+",
                                        tint = LeanColors.Connected,
                                        item = item,
                                        muted = false,
                                    )
                                }
                            }
                        }
                    }
                    if (diff.updated.isNotEmpty() && (filter == FILTER_ALL || filter == FILTER_UPDATED)) {
                        item(key = "sec-updated") {
                            DiffSectionCard(
                                title = tr("Обновились"),
                                count = diff.updated.size,
                                tint = LeanColors.Accent,
                            ) {
                                diff.updated.forEachIndexed { idx, item ->
                                    if (idx > 0) DiffRowDivider()
                                    DiffUpdatedRow(item = item)
                                }
                            }
                        }
                    }
                    if (diff.removed.isNotEmpty() && (filter == FILTER_ALL || filter == FILTER_REMOVED)) {
                        item(key = "sec-removed") {
                            DiffSectionCard(
                                title = tr("Пропали"),
                                count = diff.removed.size,
                                tint = LeanColors.Error,
                            ) {
                                diff.removed.forEachIndexed { idx, item ->
                                    if (idx > 0) DiffRowDivider()
                                    DiffServerRow(
                                        symbol = "−",
                                        tint = LeanColors.Error,
                                        item = item,
                                        muted = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (diff.added.isNotEmpty() && onPingAdded != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onPingAdded()
                        },
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, LeanColors.Outline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LeanColors.TextPrimary),
                        contentPadding = PaddingValues(vertical = 12.dp),
                    ) {
                        Text(tr("Пинг новых"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(vertical = 12.dp),
                ) {
                    Text(tr("Готово"))
                }
            }
        }
    }
}

@Composable
private fun RowScope.DiffStatTile(
    prefix: String,
    count: Int,
    label: String,
    accent: Color,
) {
    val active = count > 0
    val numberColor = if (active) accent else LeanColors.TextTertiary
    val borderColor = if (active) accent.copy(alpha = 0.28f) else LeanColors.Outline
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(LeanCorner.Card)
            .background(LeanColors.SurfaceElevated)
            .border(1.dp, borderColor, LeanCorner.Card)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = if (active) "$prefix$count" else "0",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = numberColor,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LeanColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DiffSectionCard(
    title: String,
    count: Int,
    tint: Color,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(tint),
            )
            Text(
                text = leanSectionText("$title · $count"),
                style = leanSectionStyle(),
                color = LeanColors.TextSecondary,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LeanCorner.Card)
                .background(LeanColors.SurfaceElevated)
                .border(1.dp, LeanColors.Outline, LeanCorner.Card),
        ) {
            content()
        }
    }
}

@Composable
private fun DiffServerRow(
    symbol: String,
    tint: Color,
    item: ServerDiffItem,
    muted: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DiffSymbolBadge(symbol = symbol, tint = tint)
        Spacer(Modifier.width(10.dp))
        Text(
            text = item.name,
            style = LeanType.rowTitle,
            color = if (muted) LeanColors.TextSecondary else LeanColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        DiffProtocolTag(item.protocol)
    }
}

@Composable
private fun DiffUpdatedRow(item: ServerUpdateItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DiffSymbolBadge(symbol = "~", tint = LeanColors.Accent)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = LeanType.rowTitle,
                color = LeanColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            item.previousName?.let { prev ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tr("Было: %s").format(prev),
                    style = LeanType.meta,
                    color = LeanColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val summary = item.changes.joinToString(" · ") { tr(it) }
            if (summary.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = LeanColors.Accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        DiffProtocolTag(item.protocol)
    }
}

@Composable
private fun DiffSymbolBadge(symbol: String, tint: Color) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tint,
        )
    }
}

@Composable
private fun DiffRowDivider() {
    if (!LeanOptions.showDividers) {
        Spacer(Modifier.height(1.dp))
        return
    }
    HorizontalDivider(
        color = LeanColors.Hairline,
        thickness = 1.dp,
        modifier = Modifier.padding(start = 46.dp),
    )
}

@Composable
private fun DiffProtocolTag(protocol: String) {
    Box(
        modifier = Modifier
            .clip(LeanCorner.Tag)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = protocol.uppercase(),
            style = LeanType.tagBadge,
            color = LeanColors.TextSecondary,
            maxLines = 1,
        )
    }
}
