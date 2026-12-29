package com.lanhan.cilicili.ui.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.SurfaceScope
import com.lanhan.cilicili.ui.prism.rememberPrismShimmerBrush
import com.lanhan.cilicili.ui.theme.PrismTheme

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
    titleMaxLines: Int = 2,
    showDateAlways: Boolean = false,
    showInfoHash: Boolean = false,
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
                val displayTitle = remember(item.title) { formatWrappableTitle(item.title) }
                Text(
                    text = displayTitle,
                    style = PrismTypography.calloutMedium.copy(
                        lineHeight = 19.5.sp,
                        letterSpacing = (-0.08).sp,
                    ),
                    color = scheme.onSurface,
                    maxLines = titleMaxLines.coerceIn(1, 4),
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
                        val displaySite = formatSiteDisplayName(item.primarySource.siteName)
                        val sourceLabel = if (isMultiSource) {
                            "$displaySite +${item.sources.size - 1}"
                        } else {
                            displaySite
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

                        item.titleTags.badges.take(2).forEach { badge ->
                            Text(
                                text = badge,
                                style = PrismTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                                color = scheme.primary,
                                maxLines = 1,
                                softWrap = false,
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
                                tint = scheme.onSurface.copy(alpha = 0.78f),
                                backgroundColor = Color.Transparent,
                                onClick = onDownloadClick,
                            )
                        }
                    }
                }
                val extraDate = if (showDateAlways && item.seeders != null && item.dateText.isNotBlank()) item.dateText else null
                val extraHash = if (showInfoHash && !item.infoHash.isNullOrBlank()) "#${item.infoHash.take(8).uppercase()}" else null
                if (extraDate != null || extraHash != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        extraDate?.let {
                            Text(
                                text = it,
                                style = PrismTypography.tabularCaption,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        extraHash?.let {
                            Text(
                                text = it,
                                style = PrismTypography.codeFootnote,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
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
