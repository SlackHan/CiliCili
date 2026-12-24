package com.lanhan.cilicili.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.SiteExecutionState
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismDropdownItem
import com.lanhan.cilicili.ui.prism.PrismDropdownMenu
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismPopupAnchorState
import com.lanhan.cilicili.ui.prism.PrismSearchField
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.SurfaceScope
import com.lanhan.cilicili.ui.prism.rememberPrismShimmerBrush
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
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "bookmarkBadgeScale",
    )

    Box(
        modifier = modifier
            .height(36.dp)
            .scale(scale)
            .clip(PrismShape.full)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = if (hasItems) 11.dp else 10.dp),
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

@Composable
internal fun NodeSignalBars(
    bars: List<SiteSignalBar>,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    if (bars.isEmpty()) return
    Row(
        modifier = modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEachIndexed { idx, bar ->
            val (targetHeight, color) = when (bar.status) {
                SiteHealthStatus.OK -> {
                    val ms = bar.latencyMs ?: 400L
                    val h = when {
                        ms < 300L -> 16.dp
                        ms < 800L -> 11.dp
                        else -> 7.5.dp
                    }
                    h to scheme.success
                }
                SiteHealthStatus.CF_CHALLENGE -> 8.dp to scheme.warning
                else -> 4.5.dp to scheme.onSurfaceVariant.copy(alpha = 0.25f)
            }
            val animatedH by animateDpAsState(
                targetValue = targetHeight,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                label = "signalBar_$idx",
            )
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(animatedH)
                    .clip(PrismShape.full)
                    .background(color),
            )
        }
    }
}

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
        is SiteSearchStatus.Success -> " ${status.count}"
        is SiteSearchStatus.ChallengeRequired -> " 盾"
        is SiteSearchStatus.Running -> " …"
        else -> ""
    }

    PrismPillChip(
        text = "${siteState.site.name}$countSuffix",
        selected = isSelected,
        onClick = onClick,
        leadingDotColor = dotColor,
        pulseDot = status is SiteSearchStatus.Running,
        height = 33.dp,
    )
}

@Composable
internal fun SecondaryFilterToolbar(
    secondaryQuery: String,
    selectedSiteName: String?,
    displayedCount: Int,
    totalCount: Int,
    onSecondaryQueryChange: (String) -> Unit,
    onClearSiteFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    val hasActiveFilter = secondaryQuery.isNotBlank() || !selectedSiteName.isNullOrBlank()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!selectedSiteName.isNullOrBlank()) {
            PrismPillChip(
                text = "$selectedSiteName ×",
                selected = true,
                onClick = onClearSiteFilter,
                height = 36.dp,
            )
        }

        PrismSearchField(
            value = secondaryQuery,
            onValueChange = onSecondaryQueryChange,
            placeholder = "筛选 / -排除",
            modifier = Modifier.weight(1f),
            height = 36.dp,
            containerColor = LocalSurfaceLevel.current.next.colorOf(scheme),
            leading = {
                Icon(
                    imageVector = CiliIcons.Filter,
                    contentDescription = null,
                    tint = if (secondaryQuery.isNotBlank()) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
            },
            imeAction = ImeAction.Done,
        )

        if (hasActiveFilter) {
            Text(
                text = "$displayedCount/$totalCount",
                style = PrismTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.primary,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

/**
 * Shimmer skeleton matching [CompactMagnetResultRow] geometry for zero-jump loading arrivals.
 */
@Composable
internal fun SearchResultsSkeletonGroup(
    rowCount: Int = 5,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    val cardLevel = LocalSurfaceLevel.current.next
    val cardBg = cardLevel.colorOf(scheme)
    val shimmer = rememberPrismShimmerBrush()
    val titleWidths = listOf(0.88f, 0.72f, 0.94f, 0.66f, 0.82f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(PrismShape.listGroup)
            .background(cardBg),
    ) {
        SurfaceScope(level = cardLevel) {
            repeat(rowCount) { idx ->
                if (idx > 0) {
                    PrismDivider(insetStart = 14.dp, insetEnd = 14.dp)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(titleWidths[idx % titleWidths.size])
                            .height(14.dp)
                            .clip(PrismShape.full)
                            .background(shimmer),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(52.dp)
                                    .height(16.dp)
                                    .clip(PrismShape.full)
                                    .background(shimmer),
                            )
                            Box(
                                modifier = Modifier
                                    .width(46.dp)
                                    .height(14.dp)
                                    .clip(PrismShape.full)
                                    .background(shimmer),
                            )
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(14.dp)
                                    .clip(PrismShape.full)
                                    .background(shimmer),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(shimmer),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact 2-row grouped list item (Scheme D):
 * - Top: crisp title (max 2 lines)
 * - Bottom: inline metadata (multi-source badges subtly accented) + 3 tactile action icons
 * - Full InfoHash lives in the tap-to-open detail sheet for calm high-density scanning.
 */
@Composable
internal fun CompactMagnetResultRow(
    item: AggregatedMagnetItem,
    isBookmarked: Boolean,
    isResolving: Boolean,
    positionShape: Shape,
    showTopDivider: Boolean,
    onRowClick: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCopyClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onSiteClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    val cardLevel = LocalSurfaceLevel.current.next
    val cardBg = cardLevel.colorOf(scheme)
    val chipBg = cardLevel.next.colorOf(scheme)
    val isMultiSource = item.sources.size > 1

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(positionShape)
            .background(cardBg),
    ) {
        SurfaceScope(level = cardLevel) {
            if (showTopDivider) {
                PrismDivider(insetStart = 14.dp, insetEnd = 14.dp)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isResolving, onClick = onRowClick)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = item.title,
                    style = PrismTypography.calloutMedium.copy(
                        lineHeight = 19.5.sp,
                        letterSpacing = (-0.08).sp,
                    ),
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val sourceLabel = if (isMultiSource) {
                            "${item.primarySource.siteName} +${item.sources.size - 1}"
                        } else {
                            item.primarySource.siteName
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(PrismShape.full)
                                .background(
                                    if (isMultiSource) {
                                        scheme.primary.copy(alpha = if (scheme.isDark) 0.18f else 0.11f)
                                    } else {
                                        chipBg
                                    },
                                )
                                .let { mod ->
                                    if (onSiteClick != null) {
                                        mod.clickable { onSiteClick(item.primarySource.siteName) }
                                    } else {
                                        mod
                                    }
                                }
                                .padding(horizontal = 7.5.dp, vertical = 2.5.dp),
                        ) {
                            Text(
                                text = sourceLabel,
                                style = PrismTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isMultiSource) scheme.primary else scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (item.sizeText.isNotBlank()) {
                            Text(
                                text = item.sizeText,
                                style = PrismTypography.tabularFootnote.copy(fontWeight = FontWeight.Medium),
                                color = scheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        val seeders = item.seeders
                        if (seeders != null) {
                            Text(
                                text = "↑$seeders",
                                style = PrismTypography.tabularFootnote.copy(fontWeight = FontWeight.SemiBold),
                                color = if (seeders > 0) scheme.success else scheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        } else if (item.dateText.isNotBlank()) {
                            // Show date only when seeders are absent so compact rows never crush into a lone dot.
                            Text(
                                text = item.dateText,
                                style = PrismTypography.tabularCaption,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    if (isResolving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = scheme.primary,
                        )
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CompactActionIcon(
                                icon = if (isBookmarked) CiliIcons.Bookmark else CiliIcons.BookmarkOutline,
                                contentDescription = if (isBookmarked) "取消收藏" else "收藏",
                                tint = if (isBookmarked) scheme.primary else scheme.onSurfaceVariant,
                                backgroundColor = if (isBookmarked) {
                                    scheme.primary.copy(alpha = if (scheme.isDark) 0.20f else 0.12f)
                                } else {
                                    Color.Transparent
                                },
                                onClick = onToggleBookmark,
                            )
                            CompactActionIcon(
                                icon = CiliIcons.Copy,
                                contentDescription = "复制",
                                tint = scheme.onSurface.copy(alpha = 0.78f),
                                backgroundColor = Color.Transparent,
                                onClick = onCopyClick,
                            )
                            CompactActionIcon(
                                icon = CiliIcons.ExternalLink,
                                contentDescription = "下载",
                                tint = scheme.primary,
                                backgroundColor = Color.Transparent,
                                onClick = onDownloadClick,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactActionIcon(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    backgroundColor: Color,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 580f),
        label = "rowActionScale",
    )
    val bg by animateColorAsState(
        targetValue = backgroundColor,
        animationSpec = spring(stiffness = 460f),
        label = "rowActionBg",
    )

    Box(
        modifier = Modifier
            .size(30.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * Compact 4-item Prism-styled sort dropdown menu.
 * Tapping an already selected directional item (做种 / 体积 / 时间) flips ascending <-> descending.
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
) {
    val scheme = PrismTheme.colors
    PrismDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        anchor = anchor,
        alignEnd = alignEnd,
        anchorIcon = CiliIcons.Sort,
    ) {
        SortOption.entries.forEach { option ->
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
