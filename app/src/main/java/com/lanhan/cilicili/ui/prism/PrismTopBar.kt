package com.lanhan.cilicili.ui.prism

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.theme.PrismTheme

private const val BarGlowPeak = 0.14f
private const val BarGlowGrowth = 3f
private val BarGlowReach = 28.dp

/**
 * Floating-header page frame mirroring FlClash `prism_ui/lib/scaffold.dart`:
 * - Renders `content(topContentPadding)` full-bleed underneath the floating `topBar` and records
 *   it into a dedicated [LocalBarGlassBackdrop] so top-bar glass buttons sample scrolling content
 *   live with zero recursion.
 * - Adds a soft atmospheric fade strictly over the status bar & upper bar edge so scrolling
 *   text never collides harshly with system clock/battery glyphs while the lower bar stays clear.
 */
@Composable
fun PrismFloatingHeaderScaffold(
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    topOverlay: (@Composable BoxScope.() -> Unit)? = null,
    bottomOverlay: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable (topContentPadding: Dp) -> Unit,
) {
    val scheme = PrismTheme.colors
    val glassEnabled = LocalLiquidGlassEnabled.current
    val density = LocalDensity.current
    val barBackdrop = rememberLiquidGlassBackdropState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val defaultBarHeight = statusTop + 58.dp
    var measuredBarPx by remember { mutableIntStateOf(0) }
    val topContentPadding = if (measuredBarPx > 0) {
        with(density) { measuredBarPx.toDp() }
    } else {
        defaultBarHeight
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.pageBackground),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdropSource(
                    state = barBackdrop,
                    enabled = glassEnabled,
                ),
        ) {
            content(topContentPadding)
        }

        // Soft top-edge atmospheric fade matching FlClash FloatingHeader (status bar -> lower bar),
        // keeping titles legible while glass buttons still refract raw unfaded content from barBackdrop.
        val fadeHeight = topContentPadding + 20.dp
        val bg = scheme.pageBackground
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(fadeHeight)
                .background(
                    Brush.verticalGradient(
                        0.00f to bg.copy(alpha = 0.99f),
                        0.48f to bg.copy(alpha = 0.93f),
                        0.72f to bg.copy(alpha = 0.72f),
                        0.88f to bg.copy(alpha = 0.28f),
                        1.00f to Color.Transparent,
                    ),
                ),
        )

        CompositionLocalProvider(LocalBarGlassBackdrop provides barBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { if (it.height > 0) measuredBarPx = it.height },
                ) {
                    topBar()
                }
                if (topOverlay != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = topContentPadding),
                    ) {
                        topOverlay()
                    }
                }
            }

            if (bottomOverlay != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    content = bottomOverlay,
                )
            }
        }
    }
}

/**
 * Clean borderless top app bar with status bar safe-area insets.
 */
@Composable
fun PrismTopBar(
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    title: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(58.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            navigationIcon?.invoke()
            title()
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

/**
 * Unified Liquid Glass pill capsule hosting multiple top-bar icon actions, modeled directly
 * on FlClash `TonalButtonGroup`: one continuous glass pane, one shared [prismElasticPress]
 * spring swell & rubber-band drag, and moving fingertip radial glow across the whole pill.
 */
@Composable
fun PrismGlassButtonGroup(
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    useGlass: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = PrismTheme.colors
    val density = LocalDensity.current
    val pressState = rememberPrismElasticPressState()
    val glowReachBasePx = with(density) { BarGlowReach.toPx() }
    val horizontalPad = if (useGlass) 4.dp else 2.dp

    if (useGlass) {
        PrismGlassSurface(
            modifier = modifier
                .height(height)
                .prismElasticPress(
                    state = pressState,
                    maxGrowth = 14.dp,
                    pullEnabled = true,
                    enableGlow = true,
                ),
            shape = PrismShape.full,
            kind = LiquidGlassKind.BarButton,
            useLiveBackdrop = true,
            shadowElevation = if (scheme.isDark) 5.dp else 4.dp,
            touchGlowCenter = pressState.glowCenter,
            touchGlowStrength = BarGlowPeak * pressState.glow.value * pressState.glow.value,
            touchGlowReachPx = glowReachBasePx * (1f + BarGlowGrowth * pressState.glowSpread.value),
        ) {
            Row(
                modifier = Modifier
                    .height(height)
                    .padding(horizontal = horizontalPad),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    } else {
        val bg = LocalSurfaceLevel.current.next.colorOf(scheme)
        Row(
            modifier = modifier
                .height(height)
                .prismElasticPress(
                    state = pressState,
                    maxGrowth = 14.dp,
                    pullEnabled = true,
                )
                .clip(PrismShape.full)
                .background(bg)
                .padding(horizontal = horizontalPad),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * Bare icon action slot designed to sit inside [PrismGlassButtonGroup] without nested plates.
 */
@Composable
fun PrismGlassGroupIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    slotSize: Dp = 36.dp,
    iconSize: Dp = 20.dp,
    tint: Color = PrismTheme.colors.onSurface,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .requiredSize(slotSize)
            .clip(PrismShape.circle)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Circular action button using live Liquid Glass optics with FlClash outward elastic press,
 * rubber-band finger pull, and radial touch glow.
 */
@Composable
fun PrismIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    tint: Color = PrismTheme.colors.onSurface,
    containerColor: Color? = null,
    useGlass: Boolean = true,
) {
    val scheme = PrismTheme.colors
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = rememberPrismElasticPressState()
    val glowReachBasePx = with(density) { BarGlowReach.toPx() }

    if (useGlass) {
        PrismGlassSurface(
            modifier = modifier
                .size(size)
                .prismElasticPress(
                    state = pressState,
                    maxGrowth = 14.dp,
                    pullEnabled = true,
                    enableGlow = true,
                ),
            shape = PrismShape.circle,
            kind = LiquidGlassKind.BarButton,
            useLiveBackdrop = true,
            shadowElevation = if (scheme.isDark) 5.dp else 4.dp,
            touchGlowCenter = pressState.glowCenter,
            touchGlowStrength = BarGlowPeak * pressState.glow.value * pressState.glow.value,
            touchGlowReachPx = glowReachBasePx * (1f + BarGlowGrowth * pressState.glowSpread.value),
        ) {
            Box(
                modifier = Modifier
                    .size(size)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    } else {
        val bg = containerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
        Box(
            modifier = modifier
                .size(size)
                .prismElasticPress(
                    state = pressState,
                    maxGrowth = 14.dp,
                    pullEnabled = true,
                )
                .clip(PrismShape.circle)
                .background(bg)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = scheme.onSurface.copy(alpha = 0.10f)),
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
