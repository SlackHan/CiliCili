package com.lanhan.cilicili.ui.sites

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.testutil.testSiteRule

internal const val FAILED_NODE_NAME = "Nyaa 节点"
internal const val FAILED_NODE_ERROR = "HTTP 502"
internal const val FAILED_NODE_LATENCY_MS = 850L
internal const val FAILED_NODE_PRO_STATUS = "HTTP 502 · 850ms"
internal const val FAILED_NODE_CHECKED_AT = 1_735_689_600_000L

internal fun failedHttpSite(
    name: String = FAILED_NODE_NAME,
    enabled: Boolean = true,
): SiteRule = testSiteRule(
    name = name,
    enabled = enabled,
    healthStatus = SiteHealthStatus.HTTP_ERROR,
).copy(
    lastErrorMessage = FAILED_NODE_ERROR,
    lastLatencyMs = FAILED_NODE_LATENCY_MS,
    lastCheckedAt = FAILED_NODE_CHECKED_AT,
)

internal fun diagnosticSite(
    healthStatus: SiteHealthStatus,
    reason: String?,
    latencyMs: Long? = 120L,
    checkedAt: Long? = FAILED_NODE_CHECKED_AT,
): SiteRule = testSiteRule(
    name = FAILED_NODE_NAME,
    healthStatus = healthStatus,
).copy(
    lastErrorMessage = reason,
    lastLatencyMs = latencyMs,
    lastCheckedAt = checkedAt,
)

internal fun ComposeContentTestRule.onUnmergedText(
    text: String,
    substring: Boolean = false,
): SemanticsNodeInteraction = onNodeWithText(
    text = text,
    substring = substring,
    useUnmergedTree = true,
)

internal fun isPrismSwitch(): SemanticsMatcher = SemanticsMatcher("Role = Switch") { node ->
    node.config.getOrNull(SemanticsProperties.Role) == Role.Switch
}
