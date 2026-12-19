package com.lanhan.cilicili.ui.sites

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismSearchField
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

/**
 * Dashboard-style health summary card + capsule search bar + 5-state filter pills.
 */
@Composable
internal fun SitesOverviewHeader(
    state: SitesUiState,
    totalCount: Int,
    enabledCount: Int,
    healthyCount: Int,
    cfCount: Int,
    otherCount: Int,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelect: (SiteFilterTab) -> Unit,
) {
    val scheme = PrismTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PrismCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = PrismShape.xl,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = healthyCount.toString(),
                            style = PrismTypography.largeTitle.copy(fontFeatureSettings = "tnum"),
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "/ $totalCount · 启用 $enabledCount",
                            style = PrismTypography.tabularSubheadline,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 5.dp),
                    ) {
                        LegendDot(color = scheme.success, count = healthyCount)
                        LegendDot(color = scheme.warning, count = cfCount)
                        LegendDot(color = scheme.onSurfaceVariant.copy(alpha = 0.35f), count = otherCount)
                    }
                }

                // Rounded proportional capsule health bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(PrismShape.full)
                        .background(scheme.surfaceContainerHighest),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (healthyCount > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(healthyCount.toFloat())
                                .clip(PrismShape.full)
                                .background(scheme.success),
                        )
                    }
                    if (cfCount > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(cfCount.toFloat())
                                .clip(PrismShape.full)
                                .background(scheme.warning),
                        )
                    }
                    if (otherCount > 0 || totalCount == 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(otherCount.coerceAtLeast(1).toFloat())
                                .clip(PrismShape.full)
                                .background(scheme.onSurfaceVariant.copy(alpha = 0.25f)),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = state.isCheckingHealth && state.healthProgress != null,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(180)),
                ) {
                    state.healthProgress?.let { prog ->
                        val fraction = if (prog.total > 0) prog.completed.toFloat() / prog.total else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "正在探测 ${prog.completed}/${prog.total} · ${prog.lastCheckedSite}",
                                    style = PrismTypography.tabularFootnote,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${(fraction * 100).toInt()}%",
                                    style = PrismTypography.tabularFootnote.copy(fontWeight = FontWeight.SemiBold),
                                    color = scheme.primary,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(PrismShape.full),
                                color = scheme.primary,
                                trackColor = scheme.surfaceContainerHighest,
                            )
                        }
                    }
                }
            }
        }

        PrismSearchField(
            value = state.searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = "搜索节点…",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            height = 42.dp,
            containerColor = LocalSurfaceLevel.current.next.colorOf(scheme),
            imeAction = ImeAction.Done,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SiteFilterTab.entries.forEach { tab ->
                val label = when (tab) {
                    SiteFilterTab.ALL -> "全部"
                    SiteFilterTab.ENABLED -> "启用"
                    SiteFilterTab.HEALTHY -> "可用"
                    SiteFilterTab.CF_CHALLENGE -> "过盾"
                    SiteFilterTab.FAILED -> "失效"
                }
                PrismPillChip(
                    text = label,
                    selected = state.activeFilter == tab,
                    onClick = { onFilterSelect(tab) },
                    height = 34.dp,
                )
            }
        }
    }
}

@Composable
private fun LegendDot(
    color: androidx.compose.ui.graphics.Color,
    count: Int,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = "$count",
            style = PrismTypography.tabularFootnote,
            color = PrismTheme.colors.onSurfaceVariant,
        )
    }
}

/**
 * Standalone borderless node card (no shadow inside scrolling list for smooth 120 Hz scrolling).
 */
@Composable
internal fun NodeStatusCard(
    rule: SiteRule,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onVerifyCf: () -> Unit,
) {
    val scheme = PrismTheme.colors
    val statusColor = when (rule.healthStatus) {
        SiteHealthStatus.OK -> scheme.delayColor(rule.lastLatencyMs)
        SiteHealthStatus.CF_CHALLENGE -> scheme.warning
        SiteHealthStatus.UNKNOWN -> scheme.onSurfaceVariant.copy(alpha = 0.45f)
        else -> scheme.error
    }
    val statusTextColor = when (rule.healthStatus) {
        SiteHealthStatus.OK -> scheme.delayColor(rule.lastLatencyMs)
        SiteHealthStatus.CF_CHALLENGE -> scheme.warning
        SiteHealthStatus.UNKNOWN -> scheme.onSurfaceVariant
        else -> scheme.error
    }

    PrismCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = PrismShape.lg,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor),
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = rule.name,
                            style = PrismTypography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (rule.enabled) scheme.onSurface else scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (rule.sourceType != SiteSourceType.HTML) {
                            Box(
                                modifier = Modifier
                                    .clip(PrismShape.xs)
                                    .background(LocalSurfaceLevel.current.next.colorOf(scheme))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = rule.sourceType.name,
                                    style = PrismTypography.caption2,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Text(
                        text = rule.host.ifBlank { rule.searchUrl },
                        style = PrismTypography.footnote,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val statusLine = buildString {
                        append(rule.healthStatus.label)
                        if (rule.lastLatencyMs != null && rule.healthStatus != SiteHealthStatus.UNKNOWN) {
                            append(" · ${rule.lastLatencyMs}ms")
                        }
                    }
                    Text(
                        text = statusLine,
                        style = PrismTypography.tabularFootnote.copy(
                            fontWeight = if (rule.healthStatus == SiteHealthStatus.OK || rule.healthStatus == SiteHealthStatus.CF_CHALLENGE) {
                                FontWeight.Medium
                            } else {
                                FontWeight.Normal
                            },
                        ),
                        color = statusTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (rule.healthStatus == SiteHealthStatus.CF_CHALLENGE) {
                    PrismFilledButton(
                        text = "过盾",
                        onClick = onVerifyCf,
                        containerColor = scheme.statusFills.warning,
                        contentColor = scheme.statusFills.onWarning,
                        height = 32.dp,
                    )
                }
                PrismSwitch(
                    checked = rule.enabled,
                    onCheckedChange = onToggle,
                )
            }
        }
    }
}
