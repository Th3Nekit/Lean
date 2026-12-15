package com.th3web.lean.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.net.LoadReading
import com.th3web.lean.data.net.TransferVerdict
import com.th3web.lean.ui.formatBytes
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.icons.LeanIconImage
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanMetrics
import com.th3web.lean.ui.theme.LeanOptions
import com.th3web.lean.ui.theme.LeanType
import com.th3web.lean.ui.theme.depthShadow
import com.th3web.lean.ui.theme.leanGlass
import com.th3web.lean.ui.tr

@Composable
fun SubscriptionCard(
    name: String,
    meta: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    active: Boolean,
    isEmpty: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    announce: String = "",
    usedBytes: Long? = null,
    totalBytes: Long? = null,
    expireEpochSec: Long? = null,
    onEdit: (() -> Unit)? = null,
    onCopyUrl: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onMoveToFolder: (() -> Unit)? = null,
    refreshing: Boolean = false,
    onPing: (() -> Unit)? = null,
    excludedFromTest: Boolean = false,
    onToggleExcludedFromTest: (() -> Unit)? = null,
    pinging: Boolean = false,
    fetchFailed: Boolean = false,
    expandable: Boolean = true,
    attachedBelow: Boolean = expanded,
) {
    val scheme = MaterialTheme.colorScheme
    val outline = LeanMetrics.outlineWidth
    val chevRot by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "subChev",
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .depthShadow(LeanCorner.Card)
            .leanGlass(if (attachedBelow) LeanCorner.CardTop else LeanCorner.Card, scheme.surfaceContainer),
        shape = if (attachedBelow) LeanCorner.CardTop else MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = if (attachedBelow || outline <= 0.dp) {
            null
        } else {
            BorderStroke(
                outline,
                if (active) scheme.primary.copy(alpha = LeanMetrics.accentBorderAlpha) else scheme.outlineVariant,
            )
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (expandable) Modifier.clickable { onToggleExpanded() } else Modifier)
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            LeanBadge(LeanIcon.Cloud, tint = LeanColors.Accent)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    color = LeanColors.TextPrimary,
                    style = LeanType.cardName,
                    maxLines = if (LeanOptions.textScale >= 110) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    meta,
                    color = LeanColors.TextSecondary,
                    style = LeanType.meta,
                    softWrap = true,
                )
            }
            Spacer(Modifier.width(4.dp))
            onPing?.let { cb ->
                IconButton(onClick = cb) {
                    PingGlyph(pinging)
                }
            }
            IconButton(onClick = onRefresh, enabled = !refreshing) {
                RefreshGlyph(refreshing)
            }
            if (onEdit != null || onCopyUrl != null || onDelete != null ||
                onToggleExcludedFromTest != null || onMoveToFolder != null
            ) {
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        LeanIconImage(
                            LeanIcon.Dots,
                            tint = LeanColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        onEdit?.let { cb ->
                            DropdownMenuItem(
                                text = { Text(tr("Изменить")) },
                                onClick = {
                                    menuOpen = false
                                    cb()
                                },
                            )
                        }
                        onCopyUrl?.let { cb ->
                            DropdownMenuItem(
                                text = { Text(tr("Скопировать ссылку")) },
                                onClick = {
                                    menuOpen = false
                                    cb()
                                },
                            )
                        }
                        onToggleExcludedFromTest?.let { cb ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (excludedFromTest) {
                                            tr("Вернуть в тест скорости")
                                        } else {
                                            tr("Исключить из теста скорости")
                                        },
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    cb()
                                },
                            )
                        }
                        onMoveToFolder?.let { cb ->
                            DropdownMenuItem(
                                text = { Text(tr("Переместить в папку")) },
                                onClick = {
                                    menuOpen = false
                                    cb()
                                },
                            )
                        }
                        onDelete?.let { cb ->
                            DropdownMenuItem(
                                text = { Text(tr("Удалить"), color = scheme.error) },
                                onClick = {
                                    menuOpen = false
                                    cb()
                                },
                            )
                        }
                    }
                }
            }
            if (expandable) {
                LeanIconImage(
                    LeanIcon.Chev,
                    tint = LeanColors.TextTertiary,
                    modifier = Modifier
                        .padding(top = 16.dp)
                        .size(16.dp)
                        .rotate(chevRot),
                )
            }
        }
        if (announce.isNotBlank()) {
            LeanDivider()
            Text(
                announce.trim(),
                color = LeanColors.Accent,
                style = LeanType.meta,
                softWrap = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
            )
        }
        if ((totalBytes != null && totalBytes > 0L) || expireEpochSec != null || usedBytes != null) {
            LeanDivider()
            TrafficStrip(usedBytes, totalBytes, expireEpochSec)
        }
        if (expanded && isEmpty) {
            LeanDivider()
            Text(
                if (fetchFailed) {
                    tr("Не удалось получить эту подписку. Ссылка сохранена — попробуйте обновить её.")
                } else {
                    tr("Серверов нет — обновите подписку")
                },
                color = LeanColors.TextSecondary,
                style = LeanType.meta,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
internal fun PingGlyph(active: Boolean, size: Dp = 20.dp) {
    var scale = 1f
    var alpha = 1f
    if (active) {
        val pulse = rememberInfiniteTransition(label = "pingPulse")
        val pulseScale by pulse.animateFloat(
            initialValue = 1f,
            targetValue = 1.18f,
            animationSpec = infiniteRepeatable(tween(620, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "pingPulseScale",
        )
        val pulseAlpha by pulse.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(620, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "pingPulseAlpha",
        )
        scale = pulseScale
        alpha = pulseAlpha
    }
    LeanIconImage(
        LeanIcon.Pulse,
        tint = if (active) LeanColors.Accent else LeanColors.TextSecondary,
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            },
    )
}

@Composable
private fun RefreshGlyph(refreshing: Boolean) {
    val rot = if (refreshing) {
        val spin = rememberInfiniteTransition(label = "subRefreshSpin")
        val angle by spin.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "subRefreshAngle",
        )
        angle
    } else {
        0f
    }
    LeanIconImage(
        LeanIcon.Refresh,
        tint = LeanColors.TextSecondary,
        modifier = Modifier
            .size(20.dp)
            .graphicsLayer {
                scaleX = -1f
                rotationZ = rot
            },
    )
}

@Composable
fun SubscriptionServerRow(
    profile: Profile,
    selected: Boolean,
    onSelect: () -> Unit,
    onConnect: (() -> Unit)? = null,
    live: Boolean = false,
    onPing: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onCopyLink: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onToggleExcludeFromTest: (() -> Unit)? = null,
    onEditAwg: (() -> Unit)? = null,
    liveDelayMs: Int? = null,
    probing: Boolean = false,
    transfer: TransferVerdict? = null,
    checkingTransfer: Boolean = false,
    load: LoadReading? = null,
) {
    Column(Modifier.fillMaxWidth().leanGlass(RectangleShape, MaterialTheme.colorScheme.surfaceContainer)) {
        LeanDivider()
        ServerRow(
            probing = probing,
            profile = profile,
            selected = selected,
            onClick = onSelect,
            onConnect = onConnect,
            live = live,
            nested = true,
            onPing = onPing,
            onRename = onRename,
            onCopyLink = onCopyLink,
            onToggleFavorite = onToggleFavorite,
            onToggleExcludeFromTest = onToggleExcludeFromTest,
            onEditAwg = onEditAwg,
            liveDelayMs = liveDelayMs,
            transfer = transfer,
            checkingTransfer = checkingTransfer,
            load = load,
        )
    }
}

@Composable
private fun TrafficStrip(usedBytes: Long?, totalBytes: Long?, expireEpochSec: Long?) {
    val scheme = MaterialTheme.colorScheme
    val limited = totalBytes != null && totalBytes > 0L
    val expMs = expireEpochSec?.takeIf { it in 1L..32_000_000_000L }?.times(1000)
    val expired = expMs != null && expMs < System.currentTimeMillis()
    val daysLeft = expMs?.let {
        ((it - System.currentTimeMillis()).coerceAtLeast(0L) / 86_400_000L).toInt()
    }
    val fraction = if (usedBytes != null && totalBytes != null && totalBytes > 0L)
        (usedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else null
    val readout = when {
        usedBytes != null && totalBytes != null && totalBytes > 0L ->
            "${formatBytes(usedBytes)} / ${formatBytes(totalBytes)}"
        usedBytes != null -> formatBytes(usedBytes)
        else -> null
    }
    val warn = expired || (fraction ?: 0f) >= 0.9f

    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                leanSectionText(if (limited || usedBytes != null) tr("Трафик") else tr("Подписка")),
                color = LeanColors.TextSecondary,
                style = leanSectionStyle(),
                modifier = Modifier.weight(1f),
            )
            if (expireEpochSec != null) {
                val urgent = expired || (daysLeft ?: 99) <= 3
                Box(
                    Modifier
                        .clip(LeanCorner.ValuePill)
                        .background(if (urgent) scheme.errorContainer else LeanColors.SurfaceElevated)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        if (expired) tr("истекла") else tr("осталось %d дн.").format(daysLeft ?: 0),
                        color = if (urgent) scheme.onErrorContainer else LeanColors.TextSecondary,
                        style = LeanType.valuePill,
                    )
                }
            }
        }
        if (readout != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                readout,
                color = LeanColors.TextPrimary,
                style = LeanType.statValue,
            )
        }
        if (fraction != null) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(LeanCorner.BarFill)
                    .background(LeanColors.BarUnlit),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp)
                        .clip(LeanCorner.BarFill)
                        .background(if (warn) LeanColors.Error else LeanColors.Accent),
                )
            }
        }
    }
}
