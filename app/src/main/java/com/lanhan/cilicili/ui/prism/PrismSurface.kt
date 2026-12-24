package com.lanhan.cilicili.ui.prism

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.theme.LocalPrismColors
import com.lanhan.cilicili.ui.theme.PrismTheme

/**
 * Four-step surface ladder aligned with FlClash `.agents/surfaces.md`.
 * - Light: Page (94) -> Card (98) -> Block (94) -> Inset (89.5)
 * - Dark:  Page (6)  -> Card (15) -> Block (21) -> Inset (27)
 */
enum class SurfaceLevel {
    Page,
    Card,
    Block,
    Inset,
    ;

    val next: SurfaceLevel
        get() = when (this) {
            Page -> Card
            Card -> Block
            Block, Inset -> Inset
        }

    fun colorOf(scheme: PrismColorScheme): Color = when (this) {
        Page -> if (scheme.isDark) scheme.surface else scheme.surfaceContainer
        Card -> if (scheme.isDark) scheme.surfaceContainer else scheme.surfaceBright
        Block -> if (scheme.isDark) scheme.surfaceContainerHigh else scheme.surfaceContainer
        Inset -> scheme.surfaceContainerHighest
    }

    companion object {
        fun floatingOf(scheme: PrismColorScheme): SurfaceLevel =
            if (scheme.isDark) Block else Card
    }
}

val LocalSurfaceLevel = compositionLocalOf { SurfaceLevel.Page }

@Composable
fun SurfaceScope(
    level: SurfaceLevel,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalSurfaceLevel provides level, content = content)
}

/**
 * Elevates dark-mode surface tokens by one tier for modal bottom sheets, matching iOS sheets.
 */
@Composable
fun ElevatedSurfaceScope(
    content: @Composable () -> Unit,
) {
    val elevatedScheme = PrismTheme.colors.elevated()
    CompositionLocalProvider(
        LocalPrismColors provides elevatedScheme,
        LocalSurfaceLevel provides SurfaceLevel.Page,
        content = content,
    )
}

/**
 * Subtle Apple-inspired diffuse shadow modifier (light mode only so dark mode relies purely
 * on the four-tier surface ladder and stays crisp on OLED).
 */
fun Modifier.prismSoftShadow(
    elevation: Dp,
    shape: Shape,
    isDark: Boolean,
    ambientAlpha: Float = 0.07f,
    spotAlpha: Float = 0.09f,
): Modifier {
    if (elevation <= 0.dp || isDark) return this
    return this.shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = Color.Black.copy(alpha = ambientAlpha),
        spotColor = Color.Black.copy(alpha = spotAlpha),
    )
}

/**
 * Automatic depth-aware surface card with zero structural borders.
 * Reads [LocalSurfaceLevel], steps to [SurfaceLevel.next], and scopes children to that level.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PrismCard(
    modifier: Modifier = Modifier,
    shape: Shape = PrismShape.xl,
    colorOverride: Color? = null,
    shadowElevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = PrismTheme.colors
    val nextLevel = LocalSurfaceLevel.current.next
    val bgColor = colorOverride ?: nextLevel.colorOf(scheme)
    val rippleColor = scheme.onSurface.copy(alpha = if (scheme.isDark) 0.10f else 0.07f)

    val clickMod = when {
        onClick != null && onLongClick != null -> Modifier.combinedClickable(
            enabled = enabled,
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = rippleColor),
            onClick = onClick,
            onLongClick = onLongClick,
        )
        onClick != null -> Modifier.clickable(
            enabled = enabled,
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = rippleColor),
            onClick = onClick,
        )
        else -> Modifier
    }

    val shadowMod = Modifier.prismSoftShadow(
        elevation = shadowElevation,
        shape = shape,
        isDark = scheme.isDark,
    )

    Box(
        modifier = modifier
            .then(shadowMod)
            .clip(shape)
            .background(bgColor)
            .then(clickMod),
    ) {
        SurfaceScope(level = nextLevel) {
            content()
        }
    }
}

/**
 * Translucent hairline divider (`onSurface` at 14%) that maintains uniform contrast across
 * light/dark modes and any surface level without tinting from the seed hue.
 */
@Composable
fun PrismDivider(
    modifier: Modifier = Modifier,
    insetStart: Dp = 0.dp,
    insetEnd: Dp = 0.dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = insetStart, end = insetEnd)
            .height(0.5.dp)
            .background(PrismTheme.colors.divider),
    )
}
