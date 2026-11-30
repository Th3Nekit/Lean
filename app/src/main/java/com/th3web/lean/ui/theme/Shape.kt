package com.th3web.lean.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private class CornerLadder(
    val sheet: Dp,
    val card: Dp,
    val topBar: Dp,
    val row: Dp,
    val input: Dp,
    val button: Dp,
    val badge: Dp,
    val valuePill: Dp,
    val tag: Dp,
    val barFill: Dp,
)

private val SharpLadder = CornerLadder(
    sheet = 12.dp,
    card = 10.dp,
    topBar = 10.dp,
    row = 8.dp,
    input = 8.dp,
    button = 6.dp,
    badge = 5.dp,
    valuePill = 4.dp,
    tag = 3.dp,
    barFill = 2.dp,
)

private val CrispLadder = CornerLadder(
    sheet = 18.dp,
    card = 14.dp,
    topBar = 13.dp,
    row = 11.dp,
    input = 10.dp,
    button = 9.dp,
    badge = 7.dp,
    valuePill = 6.dp,
    tag = 5.dp,
    barFill = 4.dp,
)

private val NormalLadder = CornerLadder(
    sheet = 28.dp,
    card = 22.dp,
    topBar = 20.dp,
    row = 16.dp,
    input = 15.dp,
    button = 13.dp,
    badge = 11.dp,
    valuePill = 9.dp,
    tag = 7.dp,
    barFill = 6.dp,
)

private val SoftLadder = CornerLadder(
    sheet = 32.dp,
    card = 26.dp,
    topBar = 24.dp,
    row = 20.dp,
    input = 18.dp,
    button = 16.dp,
    badge = 13.dp,
    valuePill = 11.dp,
    tag = 9.dp,
    barFill = 7.dp,
)

private val RoundLadder = CornerLadder(
    sheet = 36.dp,
    card = 30.dp,
    topBar = 28.dp,
    row = 24.dp,
    input = 22.dp,
    button = 20.dp,
    badge = 16.dp,
    valuePill = 13.dp,
    tag = 11.dp,
    barFill = 8.dp,
)

private fun ladderFor(style: String): CornerLadder = when (style) {
    "sharp" -> SharpLadder
    "crisp" -> CrispLadder
    "soft" -> SoftLadder
    "round" -> RoundLadder
    else -> NormalLadder
}

private fun topOnly(radius: Dp) = RoundedCornerShape(topStart = radius, topEnd = radius)

private fun bottomOnly(radius: Dp) = RoundedCornerShape(bottomStart = radius, bottomEnd = radius)

object LeanCorner {
    var Sheet by mutableStateOf(RoundedCornerShape(NormalLadder.sheet))
    var Card by mutableStateOf(RoundedCornerShape(NormalLadder.card))
    var TopBar by mutableStateOf(RoundedCornerShape(NormalLadder.topBar))
    var Row by mutableStateOf(RoundedCornerShape(NormalLadder.row))
    var Input by mutableStateOf(RoundedCornerShape(NormalLadder.input))
    var Button by mutableStateOf(RoundedCornerShape(NormalLadder.button))
    var Badge by mutableStateOf(RoundedCornerShape(NormalLadder.badge))
    var ValuePill by mutableStateOf(RoundedCornerShape(NormalLadder.valuePill))
    var Tag by mutableStateOf(RoundedCornerShape(NormalLadder.tag))
    var BarFill by mutableStateOf(RoundedCornerShape(NormalLadder.barFill))

    var CardRadius by mutableStateOf(NormalLadder.card)

    var CardTop by mutableStateOf(topOnly(NormalLadder.card))

    var CardBottom by mutableStateOf(bottomOnly(NormalLadder.card))

    val Pill = RoundedCornerShape(100)
}

internal fun LeanCorner.apply(style: String) {
    val ladder = ladderFor(style)
    Sheet = RoundedCornerShape(ladder.sheet)
    Card = RoundedCornerShape(ladder.card)
    TopBar = RoundedCornerShape(ladder.topBar)
    Row = RoundedCornerShape(ladder.row)
    Input = RoundedCornerShape(ladder.input)
    Button = RoundedCornerShape(ladder.button)
    Badge = RoundedCornerShape(ladder.badge)
    ValuePill = RoundedCornerShape(ladder.valuePill)
    Tag = RoundedCornerShape(ladder.tag)
    BarFill = RoundedCornerShape(ladder.barFill)
    CardRadius = ladder.card
    CardTop = topOnly(ladder.card)
    CardBottom = bottomOnly(ladder.card)
}

internal fun leanShapes(style: String): Shapes {
    val ladder = ladderFor(style)
    return Shapes(
        extraSmall = RoundedCornerShape(ladder.valuePill),
        small = RoundedCornerShape(ladder.button),
        medium = RoundedCornerShape(ladder.row),
        large = RoundedCornerShape(ladder.card),
        extraLarge = RoundedCornerShape(ladder.sheet),
    )
}
