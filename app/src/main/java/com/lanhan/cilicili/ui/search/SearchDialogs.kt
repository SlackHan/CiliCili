package com.lanhan.cilicili.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.data.local.BookmarkEntity
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.SiteExecutionState
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismBottomSheet
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismEmptyState
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ResultActionBottomSheet(
    item: AggregatedMagnetItem,
    isBookmarked: Boolean,
    onDismiss: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCopyMagnet: () -> Unit,
    onOpenDownloader: () -> Unit,
) {
    PrismBottomSheet(onDismissRequest = onDismiss) {
        val scheme = PrismTheme.colors
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = item.title,
                    style = PrismTypography.headline,
                    color = scheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (isBookmarked) scheme.primary.copy(alpha = if (scheme.isDark) 0.22f else 0.14f)
                            else LocalSurfaceLevel.current.next.colorOf(scheme),
                        )
                        .clickable(onClick = onToggleBookmark),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isBookmarked) CiliIcons.Bookmark else CiliIcons.BookmarkOutline,
                        contentDescription = if (isBookmarked) "取消收藏" else "收藏",
                        tint = if (isBookmarked) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (item.sizeText.isNotBlank()) {
                    MetaPill(text = item.sizeText, textColor = scheme.onSurface)
                }
                item.seeders?.let { seeders ->
                    MetaPill(
                        text = "↑ $seeders",
                        textColor = if (seeders > 0) scheme.success else scheme.onSurfaceVariant,
                    )
                }
                if (item.dateText.isNotBlank()) {
                    MetaPill(text = item.dateText, textColor = scheme.onSurfaceVariant)
                }
                item.sources.forEach { src ->
                    MetaPill(
                        text = src.siteName,
                        textColor = if (item.sources.size > 1) scheme.primary else scheme.onSurfaceVariant,
                        backgroundColor = if (item.sources.size > 1) {
                            scheme.primary.copy(alpha = if (scheme.isDark) 0.18f else 0.11f)
                        } else {
                            null
                        },
                    )
                }
            }

            if (!item.infoHash.isNullOrBlank()) {
                PrismCard(
                    shape = PrismShape.md,
                    onClick = onCopyMagnet,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = item.infoHash,
                            style = PrismTypography.codeFootnote,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = CiliIcons.Copy,
                            contentDescription = "复制",
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrismTonalButton(
                    text = "复制磁力",
                    onClick = onCopyMagnet,
                    modifier = Modifier.weight(1f),
                    height = 50.dp,
                    leadingIcon = CiliIcons.Copy,
                )
                PrismFilledButton(
                    text = "唤起下载器",
                    onClick = onOpenDownloader,
                    modifier = Modifier.weight(1f),
                    height = 50.dp,
                    leadingIcon = CiliIcons.ExternalLink,
                )
            }
        }
    }
}

@Composable
private fun MetaPill(
    text: String,
    textColor: androidx.compose.ui.graphics.Color,
    backgroundColor: androidx.compose.ui.graphics.Color? = null,
) {
    val scheme = PrismTheme.colors
    Box(
        modifier = Modifier
            .clip(PrismShape.full)
            .background(backgroundColor ?: LocalSurfaceLevel.current.next.colorOf(scheme))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = PrismTypography.tabularFootnote.copy(fontWeight = FontWeight.Medium),
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SiteStatusBottomSheet(
    siteStates: List<SiteExecutionState>,
    selectedSiteName: String?,
    onDismiss: () -> Unit,
    onToggleSiteFilter: (String) -> Unit,
    onVerifyCf: (SiteExecutionState, String) -> Unit,
) {
    PrismBottomSheet(onDismissRequest = onDismiss) {
        val scheme = PrismTheme.colors
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "站点响应 (${siteStates.size})",
                    style = PrismTypography.title3,
                    color = scheme.onSurface,
                )
            }

            PrismCard(
                modifier = Modifier.fillMaxWidth(),
                shape = PrismShape.listGroup,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                ) {
                    itemsIndexed(siteStates, key = { _, st -> st.site.id }) { idx, siteState ->
                        if (idx > 0) {
                            PrismDivider(insetStart = 36.dp, insetEnd = 16.dp)
                        }
                        SiteExecutionRow(
                            siteState = siteState,
                            isSelected = selectedSiteName == siteState.site.name,
                            onToggleFilter = { onToggleSiteFilter(siteState.site.name) },
                            onVerifyCf = { challengeUrl -> onVerifyCf(siteState, challengeUrl) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SiteExecutionRow(
    siteState: SiteExecutionState,
    isSelected: Boolean,
    onToggleFilter: () -> Unit,
    onVerifyCf: (String) -> Unit,
) {
    val scheme = PrismTheme.colors
    val statusDotColor = when (siteState.status) {
        SiteSearchStatus.Pending -> scheme.onSurfaceVariant.copy(alpha = 0.35f)
        SiteSearchStatus.Running -> scheme.primary
        is SiteSearchStatus.Success -> scheme.delayColor(siteState.status.latencyMs)
        is SiteSearchStatus.ChallengeRequired -> scheme.warning
        is SiteSearchStatus.Failed -> scheme.error
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleFilter)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusDotColor),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = siteState.site.name,
                    style = PrismTypography.bodyMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val (statusText, statusColor) = when (val st = siteState.status) {
                    SiteSearchStatus.Pending -> "排队中…" to scheme.onSurfaceVariant
                    SiteSearchStatus.Running -> "请求中…" to scheme.primary
                    is SiteSearchStatus.Success -> "${st.count} 条 · ${st.latencyMs}ms" to scheme.delayColor(st.latencyMs)
                    is SiteSearchStatus.ChallengeRequired -> "过盾 · ${st.latencyMs}ms" to scheme.warning
                    is SiteSearchStatus.Failed -> "${st.reason} · ${st.latencyMs}ms" to scheme.error
                }
                Text(
                    text = statusText,
                    style = PrismTypography.tabularFootnote,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (siteState.status is SiteSearchStatus.ChallengeRequired) {
                PrismFilledButton(
                    text = "过盾",
                    onClick = { onVerifyCf(siteState.status.challengeUrl) },
                    containerColor = scheme.statusFills.warning,
                    contentColor = scheme.statusFills.onWarning,
                    height = 32.dp,
                )
            }
            PrismSelectionCheck(selected = isSelected)
        }
    }
}

@Composable
internal fun BookmarksBottomSheet(
    bookmarks: List<BookmarkEntity>,
    incognitoMode: Boolean,
    resolvingDedupKey: String?,
    onDismiss: () -> Unit,
    onCopyAllMagnets: () -> Unit,
    onClearAll: () -> Unit,
    onCopyBookmark: (BookmarkEntity) -> Unit,
    onDownloadBookmark: (BookmarkEntity) -> Unit,
    onRemoveBookmark: (String) -> Unit,
) {
    PrismBottomSheet(onDismissRequest = onDismiss) {
        val scheme = PrismTheme.colors
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "收藏 (${bookmarks.size})",
                    style = PrismTypography.title3,
                    color = scheme.onSurface,
                )
                StealthModeBadge(visible = incognitoMode)
            }

            if (bookmarks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrismFilledButton(
                        text = "复制全部 (${bookmarks.size})",
                        onClick = onCopyAllMagnets,
                        modifier = Modifier.weight(1f),
                        height = 42.dp,
                        leadingIcon = CiliIcons.Copy,
                    )
                    PrismTonalButton(
                        text = "清空",
                        onClick = onClearAll,
                        height = 42.dp,
                        contentColor = scheme.destructive,
                    )
                }
            }

            if (bookmarks.isEmpty()) {
                PrismEmptyState(
                    icon = CiliIcons.BookmarkOutline,
                    title = "暂无收藏",
                )
            } else {
                PrismCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = PrismShape.listGroup,
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                    ) {
                        itemsIndexed(bookmarks, key = { _, bm -> bm.dedupKey }) { idx, bookmark ->
                            if (idx > 0) {
                                PrismDivider(insetStart = 14.dp, insetEnd = 14.dp)
                            }
                            BookmarkGroupedRow(
                                bookmark = bookmark,
                                isResolving = resolvingDedupKey == bookmark.dedupKey,
                                onCopyClick = { onCopyBookmark(bookmark) },
                                onDownloadClick = { onDownloadBookmark(bookmark) },
                                onRemoveClick = { onRemoveBookmark(bookmark.dedupKey) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookmarkGroupedRow(
    bookmark: BookmarkEntity,
    isResolving: Boolean,
    onCopyClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    val scheme = PrismTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
            Text(
                text = bookmark.title,
                style = PrismTypography.calloutMedium,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                val allSites = bookmark.sourceNames
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                val siteLabel = when {
                    allSites.size > 1 -> "${allSites.first()} +${allSites.size - 1}"
                    allSites.size == 1 -> allSites.first()
                    else -> bookmark.primarySiteName
                }
                if (siteLabel.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(PrismShape.full)
                            .background(LocalSurfaceLevel.current.next.colorOf(scheme))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = siteLabel,
                            style = PrismTypography.caption1.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.onSurface,
                        )
                    }
                }
                if (bookmark.sizeText.isNotBlank()) {
                    Text(
                        text = bookmark.sizeText,
                        style = PrismTypography.tabularFootnote,
                        color = scheme.onSurface,
                    )
                }
                bookmark.seeders?.let { seeders ->
                    Text(
                        text = "↑ $seeders",
                        style = PrismTypography.tabularFootnote,
                        color = if (seeders > 0) scheme.success else scheme.onSurfaceVariant,
                    )
                }
                if (bookmark.dateText.isNotBlank()) {
                    Text(
                        text = bookmark.dateText,
                        style = PrismTypography.tabularFootnote,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val hashOrStatus = bookmark.infoHash?.take(8)?.uppercase()?.let { "#$it" }
                    ?: if (!bookmark.magnetUri.isNullOrBlank()) "MAGNET" else "待解析"
                Text(
                    text = hashOrStatus,
                    style = PrismTypography.codeFootnote,
                    color = scheme.onSurfaceVariant,
                )

                if (isResolving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = scheme.primary,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onCopyClick),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CiliIcons.Copy,
                                contentDescription = "复制",
                                tint = scheme.onSurface.copy(alpha = 0.80f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDownloadClick),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CiliIcons.ExternalLink,
                                contentDescription = "下载",
                                tint = scheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onRemoveClick),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CiliIcons.Trash,
                                contentDescription = "移除",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(15.5.dp),
                            )
                        }
                    }
                }
            }
    }
}
