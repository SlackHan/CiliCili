package com.lanhan.cilicili.ui.prism

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.min

/**
 * iOS 27 / FlClash inset grouped section (`listGroup = 26.dp` superellipse card).
 */
@Composable
fun PrismGroupedSection(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    footer: String? = null,
    shadowElevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = PrismTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null || trailing != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = PrismTypography.sectionHeader,
                        color = scheme.onSurfaceVariant,
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                trailing?.invoke()
            }
        }

        PrismCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = PrismShape.listGroup,
            shadowElevation = shadowElevation,
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }

        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = PrismTypography.footnote,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 7.dp),
            )
        }
    }
}

/**
 * Minimal two-tier settings icon with zero extra background plate:
 * high-contrast inverted glyph (`onSurface`) directly on the card surface.
 */
@Composable
fun PrismGlyphBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    iconSize: Dp = 21.dp,
) {
    val scheme = PrismTheme.colors
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = scheme.onSurface.copy(alpha = 0.90f),
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Standard grouped list row with optional leading badge/icon, title, subtitle, and trailing widget.
 */
@Composable
fun PrismListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = PrismTheme.colors.onSurface,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    minHeight: Dp = 52.dp,
    verticalPadding: Dp = 12.dp,
) {
    val scheme = PrismTheme.colors
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = scheme.onSurface.copy(alpha = if (scheme.isDark) 0.10f else 0.07f)),
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .then(clickMod)
            .padding(horizontal = 16.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = PrismTypography.bodyMedium,
                color = if (enabled) titleColor else scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = PrismTypography.footnote,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

/**
 * Centered empty state block following clean spacing without boxed borders.
 */
@Composable
fun PrismEmptyState(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val scheme = PrismTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(PrismShape.lg)
                    .background(LocalSurfaceLevel.current.next.colorOf(scheme)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant.copy(alpha = 0.85f),
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Text(
            text = title,
            style = PrismTypography.headline,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = PrismTypography.subheadline,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        action?.let {
            Spacer(Modifier.height(6.dp))
            it()
        }
    }
}
