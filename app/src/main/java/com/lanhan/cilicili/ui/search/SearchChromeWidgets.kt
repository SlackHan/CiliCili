package com.lanhan.cilicili.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.SiteExecutionState
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LiquidGlassKind
import com.lanhan.cilicili.ui.prism.LocalLiquidGlassEnabled
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismDropdownItem
import com.lanhan.cilicili.ui.prism.PrismDropdownMenu
import com.lanhan.cilicili.ui.prism.PrismGlassSurface
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismPopupAnchorState
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.prismElasticPress
import com.lanhan.cilicili.ui.prism.rememberPrismElasticPressState
import com.lanhan.cilicili.ui.theme.PrismTheme

/**
 * Minimal geometric horseshoe-magnet brand mark mirroring the launcher icon.
 * Shifts its vermilion pole tip gracefully to slate-indigo during stealth mode.
 */
@Composable
internal fun CiliBrandMark(
    stealth: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val scheme = PrismTheme.colors
    val bodyColor by animateColorAsState(
        targetValue = if (stealth) scheme.stealthInk else scheme.onSurface,
        animationSpec = spring(stiffness = 380f),
        label = "brandBody",
    )
    val accentColor by animateColorAsState(
        targetValue = if (stealth) scheme.stealthInk.copy(alpha = 0.55f) else Color(0xFFFF4F1F),
        animationSpec = spring(stiffness = 380f),
        label = "brandAccent",
    )

    Canvas(modifier = modifier.size(size)) {
        val unit = this.size.minDimension / 44f
        val strokeW = 6.2f * unit
        val half = this.size.minDimension * 0.5f

        rotate(degrees = 45f, pivot = Offset(half, half)) {
            val leftX = half - 8.5f * unit
            val rightX = half + 8.5f * unit
            val topY = half - 13.5f * unit
            val arcY = half + 3.5f * unit

            val path = Path().apply {
                moveTo(leftX, topY + 8.2f * unit)
                lineTo(leftX, arcY)
                arcTo(
                    rect = androidx.compose.ui.geometry.Rect(
                        left = leftX,
                        top = arcY - 8.5f * unit,
                        right = rightX,
                        bottom = arcY + 8.5f * unit,
                    ),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false,
                )
                lineTo(rightX, topY)
            }
            drawPath(
                path = path,
                color = bodyColor,
                style = Stroke(width = strokeW, cap = StrokeCap.Butt),
            )
            // Signature pole accent cap
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(leftX - strokeW * 0.5f, topY),
                size = Size(strokeW, 6.4f * unit),
                cornerRadius = CornerRadius(1.2f * unit, 1.2f * unit),
            )
        }
    }
}

@Composable
internal fun StealthModeBadge(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(200)) + expandHorizontally(tween(200)),
        exit = fadeOut(tween(180)) + shrinkHorizontally(tween(180)),
    ) {
        Row(
            modifier = Modifier
                .clip(PrismShape.full)
                .background(scheme.stealthChipBg)
                .padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = CiliIcons.Incognito,
                contentDescription = "无痕模式",
                modifier = Modifier.size(13.dp),
                tint = scheme.stealthInk,
            )
        }
    }
}

@Composable
internal fun BookmarksEntryBadge(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    val glassEnabled = LocalLiquidGlassEnabled.current
    val hasItems = count > 0
    val bg by animateColorAsState(
        targetValue = if (hasItems) scheme.primary else LocalSurfaceLevel.current.next.colorOf(scheme),
        animationSpec = spring(stiffness = 440f),
        label = "bookmarkBadgeBg",
    )
    val fg by animateColorAsState(
        targetValue = if (hasItems) scheme.onPrimary else scheme.onSurface,
        animationSpec = spring(stiffness = 440f),
        label = "bookmarkBadgeFg",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = rememberPrismElasticPressState()

    val badgeContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .height(40.dp)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = if (hasItems) 12.dp else 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (hasItems) CiliIcons.Bookmark else CiliIcons.BookmarkOutline,
                    contentDescription = "收藏",
                    tint = fg,
                    modifier = Modifier.size(16.dp),
                )
                if (hasItems) {
                    Text(
                        text = "$count",
                        style = PrismTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    if (glassEnabled) {
        PrismGlassSurface(
            modifier = modifier
                .height(40.dp)
                .prismElasticPress(
                    state = pressState,
                    maxGrowth = 12.dp,
                    pullEnabled = true,
                    enableGlow = true,
                ),
            shape = PrismShape.full,
            kind = if (hasItems) LiquidGlassKind.TintedPill else LiquidGlassKind.BarButton,
            useLiveBackdrop = true,
            tintOverride = if (hasItems) scheme.primary else null,
            shadowElevation = if (scheme.isDark) 5.dp else 4.dp,
            touchGlowCenter = pressState.glowCenter,
            touchGlowStrength = 0.14f * pressState.glow.value * pressState.glow.value,
            touchGlowReachPx = 76f * (1f + 3f * pressState.glowSpread.value),
        ) {
            badgeContent()
        }
    } else {
        Box(
            modifier = modifier
                .height(40.dp)
                .prismElasticPress(state = pressState, maxGrowth = 10.dp, pullEnabled = false)
                .clip(PrismShape.full)
                .background(bg),
            contentAlignment = Alignment.Center,
        ) {
            badgeContent()
        }
    }
}

@Composable
internal fun SearchLeadingGlyph(
    incognitoMode: Boolean,
    iconSize: Dp = 18.dp,
    label: String = "searchLeading",
) {
    val scheme = PrismTheme.colors
    Crossfade(
        targetState = incognitoMode,
        animationSpec = tween(200),
        label = label,
    ) { stealth ->
        Icon(
            imageVector = if (stealth) CiliIcons.Incognito else CiliIcons.Search,
            contentDescription = if (stealth) "无痕模式" else "搜索",
            modifier = Modifier.size(iconSize),
            tint = if (stealth) scheme.stealthInk else scheme.onSurfaceVariant,
        )
    }
}

private val TRAILING_SITE_SUFFIX_REGEX = Regex("\\s+(?:API|(?:磁力\\s*)?RSS)$", RegexOption.IGNORE_CASE)

/**
 * Inserts zero-width break hints after `.` and `_` in dot-separated release names so
 * Android's ICU line breaker does not yank a trailing Hanzi onto line 2 (e.g. `钢铁/侠`).
 * Preserves numeric decimals like `7.1`, `5.1`, and ellipsis `...` intact.
 */
internal fun formatWrappableTitle(raw: String): String {
    if (raw.length < 3) return raw
    val out = StringBuilder(raw.length + 12)
    for (i in raw.indices) {
        val ch = raw[i]
        out.append(ch)
        if ((ch == '.' || ch == '_') && i + 1 < raw.length) {
            val prev = if (i > 0) raw[i - 1] else ' '
            val next = raw[i + 1]
            val isNumericDecimal = prev.isDigit() && next.isDigit()
            val isRepeatedOrSpace = next.isWhitespace() || next == '.' || next == '_' || prev == '.' || prev == '_'
            if (!isNumericDecimal && !isRepeatedOrSpace) {
                out.append('\u200B')
            }
        }
    }
    return out.toString()
}

/**
 * Strips redundant trailing technical suffixes (`API`, `RSS`, `磁力 RSS`) from compact
 * result/chip labels while keeping the underlying site name untouched for filtering and diagnostics.
 */
internal fun formatSiteDisplayName(rawName: String): String {
    val trimmed = rawName.trim()
    val stripped = trimmed.replace(TRAILING_SITE_SUFFIX_REGEX, "").trim()
    return stripped.ifEmpty { trimmed }
}

/**
 * Filter strip shows only sites with hits (plus actively selected sites so users can
 * always deselect them), sorted by hit count descending then name ascending.
 */
internal fun filterAndSortSiteChips(
    siteStates: List<SiteExecutionState>,
    selectedSiteNames: Set<String>,
): List<SiteExecutionState> = siteStates
    .filter { st ->
        (st.status is SiteSearchStatus.Success && st.status.count > 0) ||
            st.site.name in selectedSiteNames
    }
    .sortedWith(
        compareByDescending<SiteExecutionState> { st ->
            (st.status as? SiteSearchStatus.Success)?.count ?: 0
        }.thenBy { it.site.name.lowercase() },
    )

internal fun filterAndSortSiteChips(
    siteStates: List<SiteExecutionState>,
    selectedSiteName: String?,
): List<SiteExecutionState> = filterAndSortSiteChips(
    siteStates = siteStates,
    selectedSiteNames = selectedSiteName?.let(::setOf).orEmpty(),
)

/**
 * Orders site diagnostics from most actionable/productive down to empty and failed sites.
 */
internal fun sortSiteStatesForDiagnostics(
    siteStates: List<SiteExecutionState>,
): List<SiteExecutionState> = siteStates.sortedWith(
    compareBy<SiteExecutionState>(
        { st ->
            when (val status = st.status) {
                is SiteSearchStatus.Success -> if (status.count > 0) 0 else 4
                is SiteSearchStatus.ChallengeRequired -> 1
                SiteSearchStatus.Running -> 2
                SiteSearchStatus.Pending -> 3
                is SiteSearchStatus.Failed -> 5
            }
        },
        { st -> -((st.status as? SiteSearchStatus.Success)?.count ?: 0) },
        { st ->
            when (val status = st.status) {
                is SiteSearchStatus.Success -> status.latencyMs
                is SiteSearchStatus.ChallengeRequired -> status.latencyMs
                is SiteSearchStatus.Failed -> status.latencyMs
                else -> Long.MAX_VALUE
            }
        },
        { it.site.name.lowercase() },
    ),
)

@Composable
internal fun SiteProgressFilterCapsule(
    siteState: SiteExecutionState,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = PrismTheme.colors
    val status = siteState.status
    val dotColor = when {
        isSelected -> scheme.onPrimary
        status is SiteSearchStatus.Success && status.count > 0 -> scheme.success
        status is SiteSearchStatus.Success -> scheme.onSurfaceVariant.copy(alpha = 0.65f)
        status is SiteSearchStatus.ChallengeRequired -> scheme.warning
        status is SiteSearchStatus.Running -> scheme.primary
        status is SiteSearchStatus.Pending -> scheme.onSurfaceVariant.copy(alpha = 0.35f)
        else -> scheme.error.copy(alpha = 0.78f)
    }
    val countSuffix = when (status) {
        is SiteSearchStatus.Success -> " · ${status.count}"
        is SiteSearchStatus.ChallengeRequired -> " · 盾"
        is SiteSearchStatus.Running -> " …"
        else -> ""
    }

    PrismPillChip(
        text = "${formatSiteDisplayName(siteState.site.name)}$countSuffix",
        selected = isSelected,
        onClick = onClick,
        leadingDotColor = dotColor,
        pulseDot = status is SiteSearchStatus.Running,
        height = 33.dp,
    )
}

/**
 * Compact Prism-styled sort dropdown menu.
 * Hides `做种` when no current result reports seeders (unless already selected).
 */
@Composable
internal fun SortDropdownMenu(
    expanded: Boolean,
    selected: SortOption,
    ascending: Boolean,
    onDismiss: () -> Unit,
    onSelectOrToggle: (SortOption) -> Unit,
    anchor: PrismPopupAnchorState? = null,
    alignEnd: Boolean = false,
    showSeedersOption: Boolean = true,
) {
    val scheme = PrismTheme.colors
    val visibleOptions = SortOption.entries.filter { option ->
        option != SortOption.SEEDERS_DESC || showSeedersOption || option == selected
    }
    PrismDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        anchor = anchor,
        alignEnd = alignEnd,
        anchorIcon = CiliIcons.Sort,
    ) {
        visibleOptions.forEach { option ->
            val isSelected = option == selected
            PrismDropdownItem(
                text = option.label,
                selected = isSelected,
                trailing = {
                    when {
                        isSelected && option.supportsDirection -> {
                            Text(
                                text = if (ascending) "↑" else "↓",
                                style = PrismTypography.calloutMedium.copy(fontWeight = FontWeight.Bold),
                                color = scheme.primary,
                            )
                        }
                        isSelected -> PrismSelectionCheck(selected = true)
                        else -> Unit
                    }
                },
                onClick = {
                    onSelectOrToggle(option)
                    onDismiss()
                },
            )
        }
    }
}

internal fun SortOption.displayLabel(ascending: Boolean): String = when {
    !supportsDirection -> label
    ascending -> "$label ↑"
    else -> "$label ↓"
}
