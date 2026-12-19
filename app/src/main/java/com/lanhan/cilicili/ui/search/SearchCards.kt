package com.lanhan.cilicili.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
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
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismSearchField
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.SurfaceLevel
import com.lanhan.cilicili.ui.prism.SurfaceScope
import com.lanhan.cilicili.ui.theme.PrismTheme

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
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = CiliIcons.Incognito,
                contentDescription = "无痕模式",
                modifier = Modifier.size(14.dp),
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
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(PrismShape.full)
            .background(if (hasItems) scheme.primary else LocalSurfaceLevel.current.next.colorOf(scheme))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = (if (hasItems) scheme.onPrimary else scheme.onSurface).copy(alpha = 0.14f)),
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
                tint = if (hasItems) scheme.onPrimary else scheme.onSurface,
                modifier = Modifier.size(17.dp),
            )
            if (hasItems) {
                Text(
                    text = "$count",
                    style = PrismTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.onPrimary,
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
internal fun NodeSignalBars(bars: List<SiteSignalBar>) {
    val scheme = PrismTheme.colors
    if (bars.isEmpty()) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(22.dp),
    ) {
        bars.forEach { bar ->
            val (heightDp, color) = when (bar.status) {
                SiteHealthStatus.OK -> {
                    val ms = bar.latencyMs ?: 400L
                    val h = when {
                        ms < 300L -> 20.dp
                        ms < 800L -> 14.dp
                        else -> 10.dp
                    }
                    h to scheme.success
                }
                SiteHealthStatus.CF_CHALLENGE -> 9.dp to scheme.warning
                else -> 5.dp to scheme.onSurfaceVariant.copy(alpha = 0.28f)
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(heightDp)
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
        status is SiteSearchStatus.Success -> scheme.onSurfaceVariant
        status is SiteSearchStatus.ChallengeRequired -> scheme.warning
        status is SiteSearchStatus.Running || status is SiteSearchStatus.Pending -> scheme.onSurfaceVariant.copy(alpha = 0.5f)
        else -> scheme.error.copy(alpha = 0.7f)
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
        height = 32.dp,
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
                style = PrismTypography.tabularCaption,
                color = scheme.primary,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

/**
 * Compact 2-row grouped list item (Scheme D):
 * - Top: title (max 2 lines, tight line height)
 * - Bottom: left inline metadata + right 3 compact action icons (bookmark, copy, download)
 * - Full InfoHash moves inside the tap-to-open detail sheet for maximum scan density.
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
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = item.title,
                    style = PrismTypography.calloutMedium.copy(lineHeight = 19.sp),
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
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val sourceLabel = if (item.sources.size > 1) {
                            "${item.primarySource.siteName} +${item.sources.size - 1}"
                        } else {
                            item.primarySource.siteName
                        }
                        Box(
                            modifier = Modifier
                                .clip(PrismShape.full)
                                .background(chipBg)
                                .let { mod ->
                                    if (onSiteClick != null) {
                                        mod.clickable { onSiteClick(item.primarySource.siteName) }
                                    } else {
                                        mod
                                    }
                                }
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = sourceLabel,
                                style = PrismTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                                color = scheme.onSurface,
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
                            )
                        }
                        item.seeders?.let { seeders ->
                            Text(
                                text = "↑$seeders",
                                style = PrismTypography.tabularFootnote.copy(fontWeight = FontWeight.Medium),
                                color = if (seeders > 0) scheme.success else scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (item.dateText.isNotBlank()) {
                            Text(
                                text = item.dateText,
                                style = PrismTypography.tabularCaption,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CompactActionIcon(
                                icon = if (isBookmarked) CiliIcons.Bookmark else CiliIcons.BookmarkOutline,
                                contentDescription = if (isBookmarked) "取消收藏" else "收藏",
                                tint = if (isBookmarked) scheme.primary else scheme.onSurfaceVariant,
                                backgroundColor = if (isBookmarked) scheme.primary.copy(alpha = 0.16f) else chipBg,
                                onClick = onToggleBookmark,
                            )
                            CompactActionIcon(
                                icon = CiliIcons.Copy,
                                contentDescription = "复制",
                                tint = scheme.onSurface,
                                backgroundColor = chipBg,
                                onClick = onCopyClick,
                            )
                            CompactActionIcon(
                                icon = CiliIcons.ExternalLink,
                                contentDescription = "下载",
                                tint = scheme.primary,
                                backgroundColor = chipBg,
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
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
    backgroundColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(backgroundColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = tint.copy(alpha = 0.18f)),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(14.dp),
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
) {
    val scheme = PrismTheme.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = PrismShape.lg,
        containerColor = SurfaceLevel.floatingOf(scheme).colorOf(scheme),
        shadowElevation = if (scheme.isDark) 8.dp else 6.dp,
    ) {
        SortOption.entries.forEach { option ->
            val isSelected = option == selected
            DropdownMenuItem(
                text = {
                    Text(
                        text = option.label,
                        style = PrismTypography.calloutMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (isSelected) scheme.primary else scheme.onSurface,
                    )
                },
                trailingIcon = {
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
