package com.th3web.lean.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.th3web.lean.R
import com.th3web.lean.ui.icons.LeanIcon
import com.th3web.lean.ui.icons.LeanIconImage
import com.th3web.lean.ui.screen.TELEGRAM_BOT_BODY
import com.th3web.lean.ui.screen.TELEGRAM_BOT_CTA
import com.th3web.lean.ui.screen.TELEGRAM_BOT_TITLE
import androidx.compose.ui.graphics.Color
import com.th3web.lean.ui.theme.LeanColors
import com.th3web.lean.ui.theme.LeanCorner
import com.th3web.lean.ui.theme.LeanMotion
import com.th3web.lean.ui.theme.LeanOptions
import com.th3web.lean.BuildConfig
import com.th3web.lean.ui.theme.LeanType
import com.th3web.lean.ui.theme.leanGlass
import com.th3web.lean.ui.theme.motionAllowed
import com.th3web.lean.ui.tr

@Composable
fun TelegramPromoBanner(onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (!BuildConfig.SHOWS_PROMO) return
    if (!LeanOptions.showBannerBlock) return
    val animate = motionAllowed() && LeanOptions.bannerSheen
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().leanGlass(LeanCorner.Card, LeanColors.Surface),
        shape = LeanCorner.Card,
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .iridescentSheen(animate)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.lean_vpn_bot_avatar),
                contentDescription = null,
                modifier = Modifier
                    .size(48.dp)
                    .clip(LeanCorner.Badge),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr(TELEGRAM_BOT_TITLE),
                    color = LeanColors.TextPrimary,
                    style = LeanType.cardName,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = tr(TELEGRAM_BOT_BODY),
                    color = LeanColors.TextSecondary,
                    style = LeanType.meta,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            val cta = tr(TELEGRAM_BOT_CTA)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .semantics { contentDescription = cta },
                    contentAlignment = Alignment.Center,
                ) {
                    LeanIconImage(
                        LeanIcon.Chev,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Modifier.iridescentSheen(animate: Boolean): Modifier {
    val scheme = MaterialTheme.colorScheme
    val phase = if (animate) {
        val transition = rememberInfiniteTransition(label = "promoSheen")
        val drift by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = LeanMotion.loop(5_200, LinearEasing),
            label = "promoSheenPhase",
        )
        drift
    } else {
        0f
    }
    val bands = listOf(
        scheme.primary.copy(alpha = 0f),
        scheme.primary.copy(alpha = 0.22f),
        scheme.tertiary.copy(alpha = 0.20f),
        scheme.secondary.copy(alpha = 0.14f),
        scheme.primary.copy(alpha = 0f),
    )
    return drawBehind {
        val span = size.width * 1.5f
        val head = phase * (size.width + span) - span
        drawRect(
            brush = Brush.linearGradient(
                colors = bands,
                start = Offset(head, 0f),
                end = Offset(head + span, size.height),
            ),
        )
    }
}
