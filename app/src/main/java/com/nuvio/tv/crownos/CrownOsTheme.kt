package com.nuvio.tv.crownos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/**
 * CROWN OS visual tokens matching the approved deep-slate TV aesthetic.
 * Zero live blur or GPU-heavy shaders: pure static gradients & high-contrast focus borders.
 */
object CrownColors {
    val BgTop = Color(0xFF0E1728)
    val BgMid = Color(0xFF090F1A)
    val BgBottom = Color(0xFF060A11)

    val Surface1 = Color(0xFF131D2E)
    val Surface2 = Color(0xFF182438)
    val Surface3 = Color(0xFF1E2D45)
    val SurfaceDark = Color(0xFF0D1422)

    val BorderSubtle = Color(0x18FFFFFF)
    val BorderMedium = Color(0x28FFFFFF)

    val AccentIce = Color(0xFF63C7FF)
    val AccentBlue = Color(0xFF3B82F6)
    val AccentDeepBlue = Color(0xFF1D4ED8)
    val AccentSoftBg = Color(0x2663C7FF)

    val TextPrimary = Color(0xFFF4F7FB)
    val TextSecondary = Color(0xFF9BB0C9)
    val TextMuted = Color(0xFF6D829C)

    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFF87171)
    val DangerBg = Color(0x2AEF4444)

    val ScreenBackgroundBrush = Brush.verticalGradient(
        colors = listOf(BgTop, BgMid, BgBottom)
    )

    val CardGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFF172235), Color(0xFF101826))
    )

    val HeroNuvioGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF1B2E49), Color(0xFF111C2E), Color(0xFF0C1421))
    )

    val HeroIptvGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF182436), Color(0xFF101927), Color(0xFF0C121D))
    )

    val PrimaryButtonBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFF2563EB), Color(0xFF1D4ED8))
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CrownFocusableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    backgroundBrush: Brush? = null,
    backgroundColor: Color = CrownColors.Surface1,
    focusedBackgroundColor: Color? = null,
    unfocusedBorderColor: Color = CrownColors.BorderSubtle,
    focusedBorderColor: Color = CrownColors.AccentIce,
    borderWidth: Dp = 1.5.dp,
    focusedBorderWidth: Dp = 2.5.dp,
    focusScale: Float = 1.045f,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.(isFocused: Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    if (isFocused && onFocused != null) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            onFocused()
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isFocused && enabled) focusScale else 1f,
        animationSpec = tween(durationMillis = 150),
        label = "crown_focus_scale"
    )

    val bgModifier = when {
        isFocused && focusedBackgroundColor != null -> Modifier.background(focusedBackgroundColor, shape)
        backgroundBrush != null -> Modifier.background(backgroundBrush, shape)
        else -> Modifier.background(backgroundColor, shape)
    }

    Box(
        modifier = modifier
            .zIndex(if (isFocused) 10f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(shape)
            .then(bgModifier)
            .border(
                width = if (isFocused && enabled) focusedBorderWidth else borderWidth,
                color = if (isFocused && enabled) focusedBorderColor else unfocusedBorderColor,
                shape = shape
            )
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        contentAlignment = contentAlignment
    ) {
        content(isFocused)
    }
}

@Composable
fun CrownButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    fontSize: TextUnit = 14.sp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 11.dp)
) {
    val shape = RoundedCornerShape(12.dp)
    val bgBrush = when {
        primary -> CrownColors.PrimaryButtonBrush
        else -> null
    }
    val bgColor = when {
        danger -> CrownColors.DangerBg
        else -> CrownColors.Surface2
    }
    val borderColor = when {
        primary -> Color(0x557DD3FC)
        danger -> Color(0x66F87171)
        else -> CrownColors.BorderMedium
    }
    val textColor = when {
        danger -> Color(0xFFFCA5A5)
        else -> CrownColors.TextPrimary
    }

    CrownFocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = shape,
        backgroundBrush = bgBrush,
        backgroundColor = bgColor,
        focusedBackgroundColor = if (primary) Color(0xFF2563EB) else if (danger) Color(0x44EF4444) else Color(0xFF243652),
        unfocusedBorderColor = borderColor,
        focusScale = 1.05f,
        enabled = enabled,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(contentPadding)
        )
    }
}

fun channelInitials(name: String): String {
    val cleaned = name.replace(Regex("""[^\p{L}\p{N}]"""), "")
    return cleaned.take(3).uppercase().ifBlank { "TV" }
}
