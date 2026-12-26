package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.theme.PrismTheme

private const val ButtonGlowPeak = 0.14f
private const val ButtonGlowGrowth = 3f
private val ButtonGlowReach = 32.dp

/**
 * Capsule primary filled action button with FlClash `ElasticPress` outward swell,
 * rubber-band finger pull, and optional live tinted Liquid Glass (`LiquidGlassStyle.tinted`).
 */
@Composable
fun PrismFilledButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = PrismTheme.colors.primary,
    contentColor: Color = PrismTheme.colors.onPrimary,
    height: Dp = 44.dp,
    leadingIcon: ImageVector? = null,
    useGlass: Boolean = false,
) {
    val scheme = PrismTheme.colors
    val density = LocalDensity.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressState = rememberPrismElasticPressState()
    val glowReachBasePx = with(density) { ButtonGlowReach.toPx() }
    val alpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.42f
            pressed && !useGlass -> 0.86f
            else -> 1f
        },
        animationSpec = spring(stiffness = 620f),
        label = "filledBtnAlpha",
    )

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .height(height)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = PrismTypography.subheadlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (useGlass && glassEnabled) {
        PrismGlassSurface(
            modifier = modifier
                .height(height)
                .alpha(if (enabled) 1f else 0.42f)
                .prismElasticPress(
                    state = pressState,
                    enabled = enabled,
                    maxGrowth = 12.dp,
                    pullEnabled = true,
                    enableGlow = true,
                ),
            shape = PrismShape.full,
            kind = LiquidGlassKind.TintedPill,
            useLiveBackdrop = true,
            tintOverride = containerColor,
            shadowElevation = if (scheme.isDark) 5.dp else 4.dp,
            touchGlowCenter = pressState.glowCenter,
            touchGlowStrength = ButtonGlowPeak * pressState.glow.value * pressState.glow.value,
            touchGlowReachPx = glowReachBasePx * (1f + ButtonGlowGrowth * pressState.glowSpread.value),
        ) {
            rowContent()
        }
    } else {
        Box(
            modifier = modifier
                .height(height)
                .prismElasticPress(
                    state = pressState,
                    enabled = enabled,
                    maxGrowth = 10.dp,
                    pullEnabled = false,
                )
                .alpha(alpha)
                .clip(PrismShape.full)
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            rowContent()
        }
    }
}

/**
 * Capsule neutral secondary button automatically stepping one level above its parent surface,
 * with FlClash outward elastic press feedback.
 */
@Composable
fun PrismTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = PrismTheme.colors.onSurface,
    containerColor: Color? = null,
    height: Dp = 44.dp,
    leadingIcon: ImageVector? = null,
) {
    val scheme = PrismTheme.colors
    val bg = containerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.42f
            pressed -> 0.84f
            else -> 1f
        },
        animationSpec = spring(stiffness = 620f),
        label = "tonalBtnAlpha",
    )

    Box(
        modifier = modifier
            .height(height)
            .prismElasticPress(
                enabled = enabled,
                maxGrowth = 10.dp,
                pullEnabled = false,
            )
            .alpha(alpha)
            .clip(PrismShape.full)
            .background(bg)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = PrismTypography.subheadlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Borderless capsule pill chip with fluid color transitions, outward elastic press swell
 * (scroll-safe: releases cleanly when an ancestor scroll consumes the gesture), and optional
 * subtle status dot breathing.
 */
@Composable
fun PrismPillChip(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null,
    pulseDot: Boolean = false,
    leadingIcon: ImageVector? = null,
    selectedContainerColor: Color = PrismTheme.colors.primary,
    selectedContentColor: Color = PrismTheme.colors.onPrimary,
    unselectedContainerColor: Color? = null,
    unselectedContentColor: Color = PrismTheme.colors.onSurface,
    height: Dp = 32.dp,
) {
    val scheme = PrismTheme.colors
    val targetBg = if (selected) {
        selectedContainerColor
    } else {
        unselectedContainerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
    }
    val targetFg = if (selected) selectedContentColor else unselectedContentColor
    val bg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = spring(stiffness = 440f),
        label = "chipBg",
    )
    val fg by animateColorAsState(
        targetValue = targetFg,
        animationSpec = spring(stiffness = 440f),
        label = "chipFg",
    )
    val interactionSource = remember { MutableInteractionSource() }

    val dotAlpha = if (pulseDot) {
        val transition = rememberInfiniteTransition(label = "chipDotPulse")
        val a by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(720, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dotAlpha",
        )
        a
    } else {
        1f
    }

    Box(
        modifier = modifier
            .height(height)
            .prismElasticPress(
                maxGrowth = 8.dp,
                pullEnabled = false,
            )
            .clip(PrismShape.full)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(dotAlpha)
                        .clip(CircleShape)
                        .background(leadingDotColor),
                )
            }
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text,
                style = PrismTypography.footnoteMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
