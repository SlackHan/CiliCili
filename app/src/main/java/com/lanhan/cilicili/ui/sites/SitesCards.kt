package com.lanhan.cilicili.ui.sites

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismSearchField
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.SurfaceScope
import com.lanhan.cilicili.ui.theme.PrismTheme

/**
 * Apple Battery / Health-inspired node summary card + capsule search bar + 5-state filter pills.
 */
@Composable
internal fun SitesOverviewHeader(
    state: SitesUiState,
    totalCount: Int,
    enabledCount: Int,
    healthyCount: Int,
    cfCount: Int,
    failedCount: Int,
    unknownCount: Int,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelect: (SiteFilterTab) -> Unit,
) {
    val scheme = PrismTheme.colors
    val proMode = state.proNodeMode
    val healthPct = if (totalCount > 0) ((healthyCount * 100f) / totalCount).toInt() else 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PrismCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = PrismShape.xxl,
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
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
                            style = PrismTypography.tabularHero,
                            color = scheme.onSurface,
                        )
                        Column(modifier = Modifier.padding(bottom = 5.dp)) {
                            Text(
                                text = "/ $totalCount · 启用 $enabledCount",
                                style = PrismTypography.tabularSubheadline,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (totalCount > 0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 6.dp),
                        ) {
                            if (healthyCount > 0) {
                                Text(
                                    text = "$healthPct%",
                                    style = PrismTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                                    color = scheme.success,
                                )
                                LegendDot(color = scheme.success, count = healthyCount)
                            }
                            if (cfCount > 0) {
                                LegendDot(color = scheme.warning, count = cfCount)
                            }
                            if (failedCount > 0) {
                                LegendDot(color = scheme.error, count = failedCount)
                            }
                            if (unknownCount > 0) {
                                LegendDot(color = scheme.onSurfaceVariant.copy(alpha = 0.32f), count = unknownCount)
                            }
                        }
                    }
                }

                // Rounded proportional segmented capsule health bar aligned with 4-state filters
                val okWeight by animateFloatAsState(
                    targetValue = healthyCount.toFloat().coerceAtLeast(0.001f),
                    animationSpec = spring(stiffness = 320f),
                    label = "healthOkW",
                )
                val cfWeight by animateFloatAsState(
                    targetValue = cfCount.toFloat().coerceAtLeast(0.001f),
                    animationSpec = spring(stiffness = 320f),
                    label = "healthCfW",
                )
                val failedWeight by animateFloatAsState(
                    targetValue = failedCount.toFloat().coerceAtLeast(0.001f),
                    animationSpec = spring(stiffness = 320f),
                    label = "healthFailedW",
                )
                val unknownWeight by animateFloatAsState(
                    targetValue = unknownCount.coerceAtLeast(if (totalCount == 0) 1 else 0).toFloat().coerceAtLeast(0.001f),
                    animationSpec = spring(stiffness = 320f),
                    label = "healthUnknownW",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(PrismShape.full)
                        .background(scheme.surfaceContainerHighest),
                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                ) {
                    if (healthyCount > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(okWeight)
                                .clip(PrismShape.full)
                                .background(scheme.success),
                        )
                    }
                    if (cfCount > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(cfWeight)
                                .clip(PrismShape.full)
                                .background(scheme.warning),
                        )
                    }
                    if (failedCount > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(failedWeight)
                                .clip(PrismShape.full)
                                .background(scheme.error),
                        )
                    }
                    if (unknownCount > 0 || totalCount == 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(unknownWeight)
                                .clip(PrismShape.full)
                                .background(scheme.onSurfaceVariant.copy(alpha = 0.22f)),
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
            val tabs = if (proMode) {
                listOf(
                    SiteFilterTab.ALL to "全部",
                    SiteFilterTab.ENABLED to "启用",
                    SiteFilterTab.HEALTHY to "可用",
                    SiteFilterTab.CF_CHALLENGE to "过盾",
                    SiteFilterTab.FAILED to "失效",
                )
            } else {
                listOf(
                    SiteFilterTab.ALL to "全部",
                    SiteFilterTab.HEALTHY to "可用",
                    SiteFilterTab.CF_CHALLENGE to "需验证",
                    SiteFilterTab.FAILED to "不可用",
                )
            }
            tabs.forEach { (tab, label) ->
                PrismPillChip(
                    text = label,
                    selected = state.effectiveFilter == tab,
                    onClick = { onFilterSelect(tab) },
                    height = 34.dp,
                )
            }
        }
    }
}

@Composable
private fun LegendDot(
    color: Color,
    count: Int,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.5.dp)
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
 * Inset-grouped node row inside the continuous `26.dp` superellipse list (zero shadow for 120 Hz).
 */
@Composable
internal fun NodeStatusCard(
    rule: SiteRule,
    proMode: Boolean,
    positionShape: Shape,
    showTopDivider: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onVerifyCf: () -> Unit,
) {
    val scheme = PrismTheme.colors
    val cardLevel = LocalSurfaceLevel.current.next
    val cardBg = cardLevel.colorOf(scheme)
    val showHalo = rule.healthStatus == SiteHealthStatus.OK || rule.healthStatus == SiteHealthStatus.CF_CHALLENGE
    // Healthy sites always render pure green in both modes; amber is strictly reserved for challenges.
    val statusColor = when (rule.healthStatus) {
        SiteHealthStatus.OK -> scheme.success
        SiteHealthStatus.CF_CHALLENGE -> scheme.warning
        SiteHealthStatus.UNKNOWN, SiteHealthStatus.NO_RESULTS -> scheme.onSurfaceVariant.copy(alpha = 0.36f)
        else -> scheme.error
    }
    val statusTextColor = when (rule.healthStatus) {
        SiteHealthStatus.OK -> scheme.success
        SiteHealthStatus.CF_CHALLENGE -> scheme.warning
        SiteHealthStatus.UNKNOWN, SiteHealthStatus.NO_RESULTS -> scheme.onSurfaceVariant
        else -> scheme.error
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(positionShape)
            .background(cardBg),
    ) {
        SurfaceScope(level = cardLevel) {
            if (showTopDivider) {
                PrismDivider(insetStart = 44.dp, insetEnd = 16.dp)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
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
                    // Luminous soft-halo status beacon
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (showHalo) statusColor.copy(alpha = 0.18f) else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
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
                            val typeSuffix = when (rule.sourceType) {
                                SiteSourceType.HTML -> null
                                SiteSourceType.JSON_API -> if (rule.name.contains("API", ignoreCase = true)) null else "JSON"
                                SiteSourceType.RSS -> if (rule.name.contains("RSS", ignoreCase = true)) null else "RSS"
                                SiteSourceType.PROWLARR -> if (rule.name.contains("Prowlarr", ignoreCase = true)) null else "Prowlarr"
                                SiteSourceType.TORZNAB -> if (rule.name.contains("Torznab", ignoreCase = true)) null else "Torznab"
                            }
                            if (proMode && typeSuffix != null) {
                                Text(
                                    text = "· $typeSuffix",
                                    style = PrismTypography.caption2,
                                    color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        if (proMode) {
                            Text(
                                text = rule.host.ifBlank { rule.searchUrl },
                                style = PrismTypography.footnote,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        val statusLine = if (proMode) {
                            buildString {
                                val err = rule.lastErrorMessage?.trim().orEmpty()
                                if (rule.healthStatus.isFailed && err.isNotEmpty()) {
                                    append(err)
                                } else {
                                    append(rule.healthStatus.label)
                                }
                                if (rule.lastLatencyMs != null && rule.healthStatus != SiteHealthStatus.UNKNOWN) {
                                    append(" · ${rule.lastLatencyMs}ms")
                                }
                            }
                        } else {
                            rule.healthStatus.displayLabel(proMode = false)
                        }
                        Text(
                            text = statusLine,
                            style = PrismTypography.tabularFootnote.copy(
                                fontWeight = if (showHalo) FontWeight.Medium else FontWeight.Normal,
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
                            text = if (proMode) "过盾" else "验证",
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
}
