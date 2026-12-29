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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.TorrentFileEntry
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismBottomSheet
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ResultActionBottomSheet(
    item: AggregatedMagnetItem,
    isBookmarked: Boolean,
    filePreview: List<TorrentFileEntry> = emptyList(),
    onDismiss: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCopyMagnet: () -> Unit,
    onOpenDownloader: () -> Unit,
    onOpenOriginalPage: (() -> Unit)? = null,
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
                item.titleTags.badges.forEach { badge ->
                    MetaPill(text = badge, textColor = scheme.primary)
                }
                item.categories.take(4).forEach { category ->
                    MetaPill(text = category, textColor = scheme.onSurfaceVariant)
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

            if (filePreview.isNotEmpty()) {
                PrismCard(shape = PrismShape.md) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "文件列表 (${filePreview.size})",
                            style = PrismTypography.caption1.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.onSurfaceVariant,
                        )
                        filePreview.forEach { file ->
                            Text(
                                text = file.name,
                                style = PrismTypography.footnote,
                                color = scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            if (onOpenOriginalPage != null) {
                PrismTonalButton(
                    text = "打开原始页面",
                    onClick = onOpenOriginalPage,
                    modifier = Modifier.fillMaxWidth(),
                    height = 44.dp,
                    leadingIcon = CiliIcons.Globe,
                )
            }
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
internal fun MetaPill(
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
