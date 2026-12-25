package com.lanhan.cilicili.ui.sites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.ui.prism.PrismBottomSheet
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun SiteRule.canTryManualVerify(): Boolean {
    if (healthStatus == SiteHealthStatus.CF_CHALLENGE) return false
    if (healthStatus == SiteHealthStatus.PARSE_ERROR) return true
    return healthStatus == SiteHealthStatus.HTTP_ERROR &&
        lastErrorMessage.orEmpty().contains("403")
}

internal fun SiteRule.statusAccentColor(
    success: Color,
    warning: Color,
    error: Color,
    neutral: Color,
): Color = when (healthStatus) {
    SiteHealthStatus.OK -> success
    SiteHealthStatus.CF_CHALLENGE -> warning
    SiteHealthStatus.UNKNOWN, SiteHealthStatus.NO_RESULTS -> neutral
    SiteHealthStatus.HTTP_ERROR,
    SiteHealthStatus.NETWORK_ERROR,
    SiteHealthStatus.PARSE_ERROR,
    -> error
}

internal fun nodeDiagnosticTitle(healthStatus: SiteHealthStatus): String =
    if (healthStatus.isFailed) "失败原因" else "上次检测"

internal fun nodeDiagnosticReason(site: SiteRule): String =
    site.lastErrorMessage?.trim().orEmpty()

/**
 * Shared diagnostic summary card displaying the raw persisted error reason, latency,
 * and last-checked timestamp without secondary paraphrasing.
 */
@Composable
internal fun NodeDiagnosticCard(
    site: SiteRule,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val reason = nodeDiagnosticReason(site)
    val checkedAt = site.lastCheckedAt
    val latency = site.lastLatencyMs
    if (reason.isEmpty() && checkedAt == null && latency == null) return

    val scheme = PrismTheme.colors
    val metaParts = buildList {
        checkedAt?.takeIf { it > 0L }?.let { ts ->
            val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
            add(fmt.format(Date(ts)))
        }
        latency?.let { add("${it}ms") }
    }

    PrismCard(
        modifier = modifier.fillMaxWidth(),
        shape = PrismShape.lg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = nodeDiagnosticTitle(site.healthStatus),
                    style = PrismTypography.caption1,
                    color = scheme.onSurfaceVariant,
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = PrismTypography.tabularCaption,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (reason.isNotEmpty()) {
                Text(
                    text = reason,
                    style = PrismTypography.codeFootnote,
                    color = if (site.healthStatus.isFailed || site.healthStatus == SiteHealthStatus.CF_CHALLENGE) {
                        accentColor
                    } else {
                        scheme.onSurface
                    },
                )
            }
        }
    }
}

@Composable
internal fun SimpleNodeInspectSheet(
    inspectState: SiteInspectState,
    onDismiss: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRunTest: () -> Unit,
    onDeleteRule: () -> Unit,
    onVerifyCf: (String?) -> Unit,
) {
    val site = inspectState.site
    PrismBottomSheet(onDismissRequest = onDismiss) {
        val scheme = PrismTheme.colors
        val statusColor = site.statusAccentColor(
            success = scheme.success,
            warning = scheme.warning,
            error = scheme.error,
            neutral = scheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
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
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = site.name,
                        style = PrismTypography.title3,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusColor),
                        )
                        Text(
                            text = site.healthStatus.displayLabel(proMode = false),
                            style = PrismTypography.footnoteMedium,
                            color = statusColor,
                        )
                    }
                }
                PrismSwitch(
                    checked = site.enabled,
                    onCheckedChange = onToggle,
                )
            }

            if (site.healthStatus != SiteHealthStatus.OK && site.healthStatus != SiteHealthStatus.UNKNOWN) {
                NodeDiagnosticCard(site = site, accentColor = statusColor)
            }

            inspectState.testSummary?.let { summary ->
                Text(
                    text = summary,
                    style = PrismTypography.footnoteMedium,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            if (site.healthStatus == SiteHealthStatus.CF_CHALLENGE || inspectState.challengeUrl != null) {
                PrismFilledButton(
                    text = "去验证",
                    onClick = { onVerifyCf(inspectState.challengeUrl) },
                    containerColor = scheme.statusFills.warning,
                    contentColor = scheme.statusFills.onWarning,
                    modifier = Modifier.fillMaxWidth(),
                    height = 46.dp,
                )
            } else if (site.canTryManualVerify()) {
                PrismTonalButton(
                    text = "尝试网页验证",
                    onClick = { onVerifyCf(null) },
                    contentColor = scheme.warning,
                    modifier = Modifier.fillMaxWidth(),
                    height = 44.dp,
                )
            }

            PrismFilledButton(
                text = if (inspectState.isTesting) "检测中…" else "重新检测",
                onClick = onRunTest,
                enabled = !inspectState.isTesting,
                modifier = Modifier.fillMaxWidth(),
                height = 46.dp,
            )

            if (site.isUserCustomOrApiSource()) {
                PrismTonalButton(
                    text = "删除此节点",
                    onClick = onDeleteRule,
                    contentColor = scheme.destructive,
                    modifier = Modifier.fillMaxWidth(),
                    height = 44.dp,
                )
            }
        }
    }
}
