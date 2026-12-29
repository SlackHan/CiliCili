package com.lanhan.cilicili.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.model.EmptyResultKind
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

@Composable
internal fun SiteStatusBottomSheet(
    siteStates: List<SiteExecutionState>,
    selectedSiteNames: Set<String>,
    onDismiss: () -> Unit,
    onToggleSiteFilter: (String) -> Unit,
    onVerifyCf: (SiteExecutionState, String) -> Unit,
    onRetrySite: (SiteExecutionState) -> Unit = {},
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
                val sortedSites = sortSiteStatesForDiagnostics(siteStates)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                ) {
                    itemsIndexed(sortedSites, key = { _, st -> st.site.id }) { idx, siteState ->
                        if (idx > 0) {
                            PrismDivider(insetStart = 36.dp, insetEnd = 16.dp)
                        }
                        SiteExecutionRow(
                            siteState = siteState,
                            isSelected = siteState.site.name in selectedSiteNames,
                            onToggleFilter = { onToggleSiteFilter(siteState.site.name) },
                            onVerifyCf = { challengeUrl -> onVerifyCf(siteState, challengeUrl) },
                            onRetry = { onRetrySite(siteState) },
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
    onRetry: () -> Unit = {},
) {
    val scheme = PrismTheme.colors
    val statusDotColor = when (siteState.status) {
        SiteSearchStatus.Pending -> scheme.onSurfaceVariant.copy(alpha = 0.35f)
        SiteSearchStatus.Running -> scheme.primary
        is SiteSearchStatus.Success -> if (siteState.status.emptyKind == EmptyResultKind.PARSE_SUSPECTED) {
            scheme.warning
        } else {
            scheme.delayColor(siteState.status.latencyMs)
        }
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
                    is SiteSearchStatus.Success -> {
                        val label = when (st.emptyKind) {
                            EmptyResultKind.PARSE_SUSPECTED ->
                                "疑似解析失败 · ${st.latencyMs}ms"
                            EmptyResultKind.NO_RESULTS ->
                                "0 条 · 无结果 · ${st.latencyMs}ms"
                            else -> "${st.count} 条 · ${st.latencyMs}ms"
                        }
                        val color = if (st.emptyKind == EmptyResultKind.PARSE_SUSPECTED) {
                            scheme.warning
                        } else {
                            scheme.delayColor(st.latencyMs)
                        }
                        label to color
                    }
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
            } else if (
                siteState.status is SiteSearchStatus.Failed ||
                (siteState.status is SiteSearchStatus.Success && siteState.status.count == 0)
            ) {
                PrismTonalButton(
                    text = "重试",
                    onClick = onRetry,
                    height = 32.dp,
                )
            }
            PrismSelectionCheck(selected = isSelected)
        }
    }
}

@Composable
internal fun BookmarksBottomSheet(
    bookmarks: List<Bookmark>,
    incognitoMode: Boolean,
    resolvingDedupKey: String?,
    onDismiss: () -> Unit,
    onCopyAllMagnets: () -> Unit,
    onClearAll: () -> Unit,
    onCopyBookmark: (Bookmark) -> Unit,
    onDownloadBookmark: (Bookmark) -> Unit,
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
    bookmark: Bookmark,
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
                val siteLabel = bookmark.displaySiteLabel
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
