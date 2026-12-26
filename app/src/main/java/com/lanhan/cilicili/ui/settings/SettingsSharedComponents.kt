package com.lanhan.cilicili.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSlider
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

/**
 * Top-bar Reset action pill shown on every settings sub-page:
 * muted when all settings match defaults, primary-accented once any item is modified.
 */
@Composable
internal fun SettingsResetTopBarButton(
    modifiedCount: Int,
    onClick: () -> Unit,
) {
    val scheme = PrismTheme.colors
    val hasChanges = modifiedCount > 0
    PrismTonalButton(
        text = "重置",
        onClick = onClick,
        enabled = hasChanges,
        height = 36.dp,
        contentColor = if (hasChanges) scheme.primary else scheme.onSurfaceVariant,
    )
}

/**
 * Compact badge indicating how many settings inside a collapsed section or advanced sub-page
 * deviate from defaults.
 */
@Composable
internal fun ModifiedCountBadge(count: Int) {
    if (count <= 0) return
    val scheme = PrismTheme.colors
    Box(
        modifier = Modifier
            .clip(PrismShape.full)
            .background(scheme.primary.copy(alpha = if (scheme.isDark) 0.22f else 0.12f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = "已改 $count",
            style = PrismTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
            color = scheme.primary,
            maxLines = 1,
        )
    }
}

/**
 * Disclosure row leading to a 3rd-level advanced sub-page (used for heavy modules: DNS, Engine).
 */
@Composable
internal fun AdvancedEntryRow(
    title: String,
    summary: String,
    modifiedCount: Int,
    onClick: () -> Unit,
) {
    PrismGroupedSection {
        PrismListRow(
            title = title,
            subtitle = summary,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ModifiedCountBadge(modifiedCount)
                    Icon(
                        imageVector = CiliIcons.ChevronRight,
                        contentDescription = null,
                        tint = PrismTheme.colors.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            },
            onClick = onClick,
        )
    }
}

/**
 * Inline accordion progressive-disclosure section (used for lighter modules).
 */
@Composable
internal fun CollapsibleAdvancedSection(
    title: String,
    summary: String,
    expanded: Boolean,
    modifiedCount: Int,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = PrismTheme.colors
    val chevronDeg by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "advancedChevron",
    )

    PrismGroupedSection {
        PrismListRow(
            title = title,
            subtitle = if (expanded) null else summary,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ModifiedCountBadge(modifiedCount)
                    Icon(
                        imageVector = CiliIcons.ChevronRight,
                        contentDescription = if (expanded) "收起" else "展开",
                        tint = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(chevronDeg),
                    )
                }
            },
            onClick = onToggle,
        )

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 420f)) + fadeIn(),
            exit = shrinkVertically(spring(dampingRatio = 0.90f, stiffness = 460f)) + fadeOut(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                content()
            }
        }
    }
}

/**
 * Slider enhanced with a quiet per-item "默认 X" revert chip whenever its value deviates from default.
 */
@Composable
internal fun DefaultablePrismSlider(
    label: String,
    valueText: String,
    value: Int,
    defaultValue: Int,
    defaultText: String,
    valueRange: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    val isModified = value != defaultValue
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PrismSlider(
            label = label,
            valueText = valueText,
            value = value,
            valueRange = valueRange,
            onValueChange = onValueChange,
        )
        if (isModified) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = "默认 $defaultText · 还原",
                    style = PrismTypography.caption2.copy(fontWeight = FontWeight.Medium),
                    color = scheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(PrismShape.full)
                        .background(scheme.primary.copy(alpha = if (scheme.isDark) 0.16f else 0.09f))
                        .clickable { onValueChange(defaultValue) }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/**
 * Reusable subtle row helper showing a value's default hint and one-tap revert action.
 */
@Composable
internal fun InlineDefaultResetChip(
    defaultText: String,
    visible: Boolean,
    onReset: () -> Unit,
) {
    if (!visible) return
    val scheme = PrismTheme.colors
    Text(
        text = "默认 $defaultText",
        style = PrismTypography.caption2.copy(fontWeight = FontWeight.Medium),
        color = scheme.primary,
        maxLines = 1,
        modifier = Modifier
            .clip(PrismShape.full)
            .background(scheme.primary.copy(alpha = if (scheme.isDark) 0.16f else 0.09f))
            .clickable(onClick = onReset)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}
