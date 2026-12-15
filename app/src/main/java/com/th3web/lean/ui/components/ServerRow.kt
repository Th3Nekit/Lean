package com.th3web.lean.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.th3web.lean.data.model.Outbound
import com.th3web.lean.data.model.Profile
import com.th3web.lean.data.net.LoadReading
import com.th3web.lean.data.net.TransferVerdict
import com.th3web.lean.data.parse.ShareLinks
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.icons.LeanIconImage
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanMetrics
import com.th3web.lean.ui.theme.LeanOptions
import com.th3web.lean.ui.theme.LeanPalette
import com.th3web.lean.ui.theme.LeanType
import com.th3web.lean.ui.theme.leanGlass
import com.th3web.lean.ui.theme.leanOutline
import com.th3web.lean.ui.theme.motionAllowed
import com.th3web.lean.ui.tr

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ServerRow(
    profile: Profile,
    selected: Boolean,
    onClick: () -> Unit,
    onConnect: (() -> Unit)? = null,
    live: Boolean = false,
    onDelete: (() -> Unit)? = null,
    nested: Boolean = false,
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
    val scheme = MaterialTheme.colorScheme
    val (latColor, bars) = remember(
        profile.latencyMs,
        scheme.primary,
        LeanColors.LatencyTier1,
        LeanColors.LatencyTier2,
        LeanColors.LatencyTier3,
        LeanColors.LatencyTier4,
        LeanColors.LatencyNone,
        LeanOptions.latT1,
        LeanOptions.latT2,
        LeanOptions.latT3,
    ) {
        latencyTier(profile.latencyMs, accent = scheme.primary)
    }
    val tags = remember(
        profile.outbound,
        LeanOptions.showTags,
        LeanOptions.serverTagKinds,
        LeanColors.Accent,
        LeanColors.Ember,
        LeanColors.Blue,
        LeanColors.TextSecondary,
    ) {
        if (LeanOptions.showTags) {
            tagsFor(profile.outbound).filter { it.kind in keptTagKinds(LeanOptions.serverTagKinds) }
        } else {
            emptyList()
        }
    }
    val displayName = remember(profile.name) { ShareLinks.dedupeFlags(profile.name) }
    val titleColor = if (selected) scheme.primary else LeanColors.TextPrimary
    val wash = LeanMetrics.selectionWash
    val rowShape = if (nested) LeanCorner.Button else LeanCorner.Row
    val outline = LeanMetrics.outlineWidth
    val titleLines = if (LeanOptions.textScale >= 110 || LeanOptions.serverRow == "detailed") 2 else 1

    val hasMenu = onConnect != null || onPing != null || onRename != null || onToggleFavorite != null ||
        onToggleExcludeFromTest != null || onCopyLink != null || onDelete != null ||
        (onEditAwg != null && profile.outbound is Outbound.WireGuard)
    var menuOpen by remember { mutableStateOf(false) }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = LeanMetrics.serverRowPadV),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        displayName,
                        modifier = Modifier.weight(1f, fill = false),
                        color = titleColor,
                        style = LeanType.rowTitle,
                        maxLines = titleLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (profile.favorite) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                val transferTag = transferBadge(transfer, checkingTransfer, scheme.primary, scheme.error)
                val loadTags = loadBadges(load, scheme.primary, scheme.error)
                if (tags.isNotEmpty() || transferTag != null || loadTags.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        tags.forEach { TagBadge(it.label, it.color) }
                        transferTag?.let { (label, color) -> TagBadge(label, color) }
                        loadTags.forEach { (label, color) -> TagBadge(label, color) }
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            val live = liveDelayMs
            when {
                live != null -> {
                    val works = live >= 0
                    val (lc, lb) = latencyTier(
                        ms = if (works) live else null,
                        accent = scheme.primary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (works) Icons.Filled.Check else Icons.Filled.Close,
                            contentDescription = null,
                            tint = if (works) scheme.primary else LeanColors.TextTertiary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        LatencyMeter(if (works) live else null, lc, lb)
                    }
                }
                profile.excludedFromTest -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Block,
                            contentDescription = null,
                            tint = LeanColors.TextTertiary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("—", color = LeanColors.TextTertiary, style = LeanType.msReadout)
                    }
                }
                else -> LatencyMeter(profile.latencyMs, latColor, bars, probing = probing)
            }
        }
    }

    val contextMenu: @Composable () -> Unit = {
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            onConnect?.let { cb ->
                DropdownMenuItem(
                    text = { Text(if (live) tr("Переподключиться") else tr("Подключиться")) },
                    leadingIcon = {
                        LeanIconImage(
                            LeanIcon.Power,
                            tint = scheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = {
                        menuOpen = false
                        cb()
                    },
                )
            }
            onPing?.let { cb ->
                DropdownMenuItem(
                    text = { Text(tr("Проверить пинг")) },
                    onClick = {
                        menuOpen = false
                        cb()
                    },
                )
            }
            onRename?.let { cb ->
                DropdownMenuItem(
                    text = { Text(tr("Переименовать")) },
                    onClick = {
                        menuOpen = false
                        cb()
                    },
                )
            }
            (profile.outbound as? Outbound.WireGuard)?.let { wg ->
                onEditAwg?.let { cb ->
                    DropdownMenuItem(
                        text = {
                            Text(if (wg.awg != null) tr("AmneziaWG: обфускация") else tr("Настроить AmneziaWG"))
                        },
                        onClick = {
                            menuOpen = false
                            cb()
                        },
                    )
                }
            }
            onToggleFavorite?.let { cb ->
                DropdownMenuItem(
                    text = {
                        Text(if (profile.favorite) tr("Убрать из избранного") else tr("В избранное"))
                    },
                    leadingIcon = {
                        Icon(
                            if (profile.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            tint = if (profile.favorite) scheme.primary else LeanColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = {
                        menuOpen = false
                        cb()
                    },
                )
            }
            onToggleExcludeFromTest?.let { cb ->
                DropdownMenuItem(
                    text = {
                        Text(
                            if (profile.excludedFromTest) tr("Вернуть в тест скорости")
                            else tr("Исключить из теста скорости"),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            if (profile.excludedFromTest) Icons.Filled.Speed else Icons.Outlined.Block,
                            contentDescription = null,
                            tint = LeanColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = {
                        menuOpen = false
                        cb()
                    },
                )
            }
            onCopyLink?.let { cb ->
                DropdownMenuItem(
                    text = { Text(tr("Скопировать ссылку")) },
                    onClick = {
                        menuOpen = false
                        cb()
                    },
                )
            }
            onDelete?.let { cb ->
                DropdownMenuItem(
                    text = { Text(tr("Удалить"), color = scheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = scheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = {
                        menuOpen = false
                        cb()
                    },
                )
            }
        }
    }

    if (nested) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .clip(rowShape)
                .then(
                    if (selected && wash > 0f) {
                        Modifier.background(scheme.primary.copy(alpha = wash))
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (selected) Modifier.leanOutline(rowShape, scheme.primary, outline) else Modifier,
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = if (hasMenu) ({ menuOpen = true }) else null,
                ),
        ) {
            if (selected) SelectionStripe()
            rowContent()
            if (menuOpen) contextMenu()
        }
    } else {
        val borderColor = if (selected) scheme.primary else scheme.outlineVariant
        val borderWidth = if (selected) outline * 1.5f else outline
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .leanGlass(rowShape, scheme.surfaceContainer)
                .then(
                    if (selected && wash > 0f) {
                        Modifier.background(scheme.primary.copy(alpha = wash))
                    } else {
                        Modifier
                    },
                )
                .leanOutline(rowShape, borderColor, borderWidth)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = if (hasMenu) ({ menuOpen = true }) else null,
                ),
        ) {
            if (selected) SelectionStripe()
            rowContent()
            if (menuOpen) contextMenu()
        }
    }
}

private fun transferBadge(
    verdict: TransferVerdict?,
    checking: Boolean,
    ok: Color,
    bad: Color,
): Pair<String, Color>? = when {
    checking -> tr("проверка…") to LeanColors.TextTertiary
    verdict is TransferVerdict.Passed -> tr("передаёт") to ok
    verdict == TransferVerdict.Cut -> tr("обрыв") to bad
    verdict == TransferVerdict.Failed -> tr("не передаёт") to bad
    verdict == TransferVerdict.Unchecked -> tr("не проверить") to LeanColors.TextTertiary
    else -> null
}

private fun loadBadges(reading: LoadReading?, ok: Color, bad: Color): List<Pair<String, Color>> {
    if (reading == null) return emptyList()
    val color = when (reading.hold) {
        LoadReading.Hold.Steady -> ok
        LoadReading.Hold.Slips -> LeanColors.Ember
        LoadReading.Hold.Collapses -> bad
    }
    val speed = if (reading.mbps >= 100) "%.0f".format(reading.mbps) else "%.1f".format(reading.mbps)
    val delay = if (reading.starved) tr("молчит") else "+%d %s".format(reading.deltaMs, tr("мс"))
    return listOf(
        "%s %s".format(speed, tr("Мбит/с")) to color,
        delay to color,
    )
}

@Composable
private fun BoxScope.SelectionStripe() {
    val width = LeanMetrics.selectionStripeWidth
    if (width <= 0.dp) return
    Box(
        Modifier
            .align(Alignment.CenterStart)
            .padding(vertical = 8.dp)
            .width(width)
            .height(LeanMetrics.selectionStripeHeight)
            .clip(LeanCorner.BarFill)
            .background(MaterialTheme.colorScheme.primary),
    )
}

@Composable
fun TagBadge(text: String, color: Color) {
    val ghost = color.alpha >= 0.7f
    Box(
        modifier = Modifier
            .clip(LeanCorner.Tag)
            .then(
                if (ghost) {
                    Modifier.background(LeanColors.TagGhost)
                } else {
                    Modifier.leanOutline(LeanCorner.Tag, LeanColors.Outline)
                },
            )
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text,
            color = color,
            style = LeanType.tagBadge,
            maxLines = if (LeanOptions.textScale >= 110) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LatencyMeter(latencyMs: Int?, color: Color?, bars: Int, probing: Boolean = false) {
    val mode = LeanOptions.latencyMeter
    val sweep = if (probing && motionAllowed()) {
        rememberInfiniteTransition(label = "probing").animateFloat(
            initialValue = 0f,
            targetValue = BarHeightsDp.size + 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "probingSweep",
        ).value
    } else {
        null
    }
    val showBars = mode != "ms"
    val showReadout = mode != "bars"
    val unreachable = latencyMs != null && latencyMs < 0
    val unlit = if (unreachable) lerp(LeanColors.BarUnlit, LeanColors.Error, 0.45f) else LeanColors.BarUnlit
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (showBars) {
            val litColor = color ?: unlit
            Canvas(Modifier.size(width = LatencyMeterWidth, height = MaxBarHeight)) {
                val barW = BarWidthDp.toPx()
                val gap = BarGapDp.toPx()
                val capPx = BarCapRadiusDp.dp.toPx()
                val capR = CornerRadius(capPx, capPx)
                val full = size.height
                BarHeightsDp.forEachIndexed { i, h ->
                    val barH = h.toPx()
                    val lit = if (sweep != null) i == sweep.toInt() else i < bars && color != null
                    drawRoundRect(
                        color = if (lit) litColor else unlit,
                        topLeft = Offset(i * (barW + gap), full - barH),
                        size = Size(barW, barH),
                        cornerRadius = capR,
                    )
                }
            }
            if (unreachable) {
                Spacer(Modifier.width(5.dp))
                Canvas(Modifier.size(CrossSizeDp)) {
                    val inset = CrossInsetDp.toPx()
                    val stroke = CrossStrokeDp.toPx()
                    val a = Offset(inset, inset)
                    val b = Offset(size.width - inset, size.height - inset)
                    drawLine(unlit, a, b, strokeWidth = stroke, cap = StrokeCap.Round)
                    drawLine(
                        unlit,
                        Offset(size.width - inset, inset),
                        Offset(inset, size.height - inset),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        if (showBars && showReadout) Spacer(Modifier.width(8.dp))
        if (showReadout) {
            val label = if (sweep != null) "…" else if (latencyMs == null || latencyMs < 0) "—" else "$latencyMs ms"
            Text(
                label,
                color = LeanColors.TextSecondary,
                style = LeanType.msReadout,
            )
        }
    }
}

private val BarHeightsDp = listOf(5.dp, 8.dp, 11.dp, 15.dp)
private val MaxBarHeight = 15.dp
private val BarWidthDp = 3.dp
private val BarGapDp = 3.dp
private val LatencyMeterWidth = 21.dp
private val CrossSizeDp = 11.dp
private val CrossInsetDp = 1.dp
private val CrossStrokeDp = 1.6.dp
private const val BarCapRadiusDp = 1.5f

fun latencyTier(
    ms: Int?,
    accent: Color = LeanColors.Accent,
    palette: LeanPalette? = null,
    t1: Int = LeanOptions.latT1,
    t2: Int = LeanOptions.latT2,
    t3: Int = LeanOptions.latT3,
): Pair<Color?, Int> {
    val tier1 = when {
        palette != null -> palette.latencyTier1
        LeanOptions.latencyPalette == "accent" -> accent
        else -> LeanColors.LatencyTier1
    }
    return when {
        ms == null || ms < 0 -> (palette?.latencyNone ?: LeanColors.LatencyNone) to 0
        ms <= t1 -> tier1 to 4
        ms <= t2 -> (palette?.latencyTier2 ?: LeanColors.LatencyTier2) to 3
        ms <= t3 -> (palette?.latencyTier3 ?: LeanColors.LatencyTier3) to 2
        else -> (palette?.latencyTier4 ?: LeanColors.LatencyTier4) to 1
    }
}

enum class TagKind { Protocol, Security, Transport }

fun keptTagKinds(flags: String): Set<TagKind> = buildSet {
    if ('p' in flags) add(TagKind.Protocol)
    if ('s' in flags) add(TagKind.Security)
    if ('t' in flags) add(TagKind.Transport)
}

data class ServerTag(val label: String, val kind: TagKind, val color: Color)

fun tagsFor(o: Outbound): List<ServerTag> {
    val isQuic = o is Outbound.Hysteria2 || o is Outbound.Hysteria || o is Outbound.Tuic
    val familyColor = if (isQuic) LeanColors.Ember else LeanColors.Blue
    val quiet = LeanColors.TextSecondary.copy(alpha = 0.6f)
    val tags = mutableListOf(ServerTag(o.protocol, TagKind.Protocol, familyColor))

    fun security(label: String) = tags.add(ServerTag(label, TagKind.Security, quiet))
    fun transport(label: String) = tags.add(ServerTag(label, TagKind.Transport, quiet))

    fun streamTransport(type: String?) = transport(
        when (type?.lowercase()) {
            null, "", "tcp" -> "TCP"
            "h2" -> "HTTP"
            "httpupgrade" -> "HTTPUPGRADE"
            else -> type.uppercase()
        },
    )

    when (o) {
        is Outbound.Vless -> {
            security(if (o.tls?.reality != null) "REALITY" else if (o.tls != null) "TLS" else "NONE")
            streamTransport(o.transport?.type)
        }
        is Outbound.Vmess -> {
            security(if (o.tls?.reality != null) "REALITY" else if (o.tls != null) "TLS" else "NONE")
            streamTransport(o.transport?.type)
        }
        is Outbound.Trojan -> {
            security("TLS")
            streamTransport(o.transport?.type)
        }
        is Outbound.Hysteria2 -> {
            security("TLS")
            transport(if (o.obfsType.isNotEmpty()) "QUIC · SALAMANDER" else "QUIC")
        }
        is Outbound.Hysteria -> {
            security("TLS")
            transport(if (o.obfs.isNotEmpty()) "QUIC · XPLUS" else "QUIC")
        }
        is Outbound.Tuic -> {
            security("TLS")
            transport("QUIC")
        }
        is Outbound.Shadowsocks -> {
            security(o.method.uppercase())
            transport(if (o.plugin.isNotEmpty()) "TCP · ${o.plugin.uppercase()}" else "TCP")
        }
        is Outbound.WireGuard -> {
            security("NOISE")
            transport(if (o.awg != null) "UDP · AWG" else "UDP")
        }
        is Outbound.Naive -> {
            security("TLS")
            transport(if (o.proto.equals("quic", ignoreCase = true)) "HTTP/3 · QUIC" else "HTTP/2")
        }
        is Outbound.Mieru -> {
            security("AEAD")
            transport(o.transport.uppercase())
        }
        is Outbound.Olcrtc -> {
            security("XChaCha20")
            transport(o.provider.replaceFirstChar(Char::titlecase))
        }
        is Outbound.Auto -> {
            tags[0] = ServerTag(tr("Авто"), TagKind.Protocol, LeanColors.Accent)
            security(tr("%d узлов").format(o.nodes.size))
            transport(
                when (o.strategy.lowercase()) {
                    "leastload" -> "LOAD"
                    "roundrobin" -> "RR"
                    "random" -> "RANDOM"
                    "fallback" -> "FALLBACK"
                    else -> "PING"
                },
            )
        }
    }
    return tags
}
