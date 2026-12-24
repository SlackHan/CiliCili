package com.lanhan.cilicili.ui.sites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.subscription.SubscriptionSources
import com.lanhan.cilicili.ui.prism.PrismAlertDialog
import com.lanhan.cilicili.ui.prism.PrismBottomSheet
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismFilledTextField
import com.lanhan.cilicili.ui.prism.PrismSegmentedControl
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun BatchHealthCheckDialog(
    totalCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (keyword: String?) -> Unit,
) {
    var keyword by remember { mutableStateOf("") }

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "批量测活 ($totalCount)",
        content = {
            PrismFilledTextField(
                value = keyword,
                onValueChange = { keyword = it },
                placeholder = "留空则按各站点智能探测",
            )
        },
        confirmText = "开始",
        onConfirm = { onConfirm(keyword.trim().ifEmpty { null }) },
    )
}

@Composable
internal fun ImportJsonRulesDialog(
    onDismiss: () -> Unit,
    onConfirm: (rawText: String, replaceAll: Boolean) -> Unit,
) {
    val scheme = PrismTheme.colors
    var rawText by remember { mutableStateOf("") }
    var replaceAll by remember { mutableStateOf(false) }

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "导入站点规则 JSON",
        content = {
            PrismFilledTextField(
                value = rawText,
                onValueChange = { rawText = it },
                placeholder = "粘贴 JSON 规则…",
                singleLine = false,
                minHeight = 148.dp,
                maxLines = 10,
                textStyle = PrismTypography.codeFootnote,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrismShape.md)
                    .clickable { replaceAll = !replaceAll }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "覆盖公开规则",
                    style = PrismTypography.footnoteMedium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                PrismSwitch(checked = replaceAll, onCheckedChange = { replaceAll = it })
            }
        },
        confirmText = "导入",
        confirmEnabled = rawText.isNotBlank(),
        onConfirm = { onConfirm(rawText, replaceAll) },
    )
}

@Composable
internal fun RemoteSubscriptionDialog(
    subscriptionUrl: String,
    autoSyncSubscription: Boolean,
    lastSubscriptionSyncAt: Long,
    lastSubscriptionSyncSummary: String,
    onAutoSyncChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (url: String, replaceAll: Boolean) -> Unit,
) {
    val scheme = PrismTheme.colors
    var url by remember(subscriptionUrl) {
        mutableStateOf(subscriptionUrl.ifBlank { SubscriptionSources.DEFAULT_URL })
    }
    var replaceAll by remember { mutableStateOf(false) }

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "远程规则订阅",
        content = {
            PrismFilledTextField(
                value = url,
                onValueChange = { url = it },
                placeholder = "JSON Raw URL (如 sites_live.json)",
                textStyle = PrismTypography.footnote,
            )

            PrismCard(shape = PrismShape.md) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SubscriptionSources.OFFICIAL_PRESETS.forEachIndexed { idx, (label, presetUrl) ->
                        if (idx > 0) PrismDivider(insetStart = 12.dp, insetEnd = 12.dp)
                        val isSelected = url.trim() == presetUrl
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { url = presetUrl }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
                                style = PrismTypography.footnoteMedium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            PrismSelectionCheck(selected = isSelected)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { replaceAll = !replaceAll },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "覆盖公开规则",
                    style = PrismTypography.footnoteMedium,
                    color = scheme.onSurface,
                )
                PrismSwitch(checked = replaceAll, onCheckedChange = { replaceAll = it })
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onAutoSyncChange(!autoSyncSubscription) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "自动同步 (24h)",
                    style = PrismTypography.footnoteMedium,
                    color = scheme.onSurface,
                )
                PrismSwitch(checked = autoSyncSubscription, onCheckedChange = onAutoSyncChange)
            }

            if (lastSubscriptionSyncSummary.isNotBlank()) {
                val timePrefix = if (lastSubscriptionSyncAt > 0L) {
                    val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                    "${fmt.format(Date(lastSubscriptionSyncAt))} · "
                } else {
                    ""
                }
                Text(
                    text = "上次状态：$timePrefix$lastSubscriptionSyncSummary",
                    style = PrismTypography.caption1,
                    color = scheme.onSurfaceVariant,
                )
            }
        },
        confirmText = "立即拉取",
        confirmEnabled = url.isNotBlank(),
        onConfirm = { onConfirm(url, replaceAll) },
    )
}

@Composable
internal fun SiteInspectSheet(
    inspectState: SiteInspectState,
    onDismiss: () -> Unit,
    onKeywordChange: (String) -> Unit,
    onRunTest: () -> Unit,
    onSaveRule: (SiteRule) -> Unit,
    onDeleteRule: () -> Unit,
    onVerifyCf: (String?) -> Unit,
) {
    val site = inspectState.site
    var searchUrl by remember(site.id) { mutableStateOf(site.searchUrl) }
    var probeKeyword by remember(site.id) { mutableStateOf(site.probeKeyword) }
    var apiKey by remember(site.id) {
        mutableStateOf(
            site.headers.entries.firstOrNull { it.key.equals("X-Api-Key", ignoreCase = true) }?.value.orEmpty(),
        )
    }
    var groupExpr by remember(site.id) { mutableStateOf(site.groupExpr) }
    var titleExpr by remember(site.id) { mutableStateOf(site.titleExpr) }
    var magnetExpr by remember(site.id) { mutableStateOf(site.magnetExpr) }

    PrismBottomSheet(onDismissRequest = onDismiss) {
        val scheme = PrismTheme.colors
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = site.name,
                        style = PrismTypography.title3,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "#${site.id} · ${site.sourceType.label}",
                        style = PrismTypography.tabularFootnote,
                        color = scheme.onSurfaceVariant,
                    )
                }
                PrismTonalButton(
                    text = "删除",
                    onClick = onDeleteRule,
                    height = 36.dp,
                    contentColor = scheme.destructive,
                )
            }

            val statusColor = site.statusAccentColor(
                success = scheme.success,
                warning = scheme.warning,
                error = scheme.error,
                neutral = scheme.onSurfaceVariant,
            )
            NodeDiagnosticCard(site = site, accentColor = statusColor)

            // Single-site live test bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PrismFilledTextField(
                    value = inspectState.testKeyword,
                    onValueChange = onKeywordChange,
                    placeholder = "调试关键词",
                    modifier = Modifier.weight(1f),
                    minHeight = 42.dp,
                )
                PrismFilledButton(
                    text = if (inspectState.isTesting) "测试中" else "调试",
                    onClick = onRunTest,
                    enabled = !inspectState.isTesting,
                    height = 42.dp,
                )
            }

            inspectState.testSummary?.let { summary ->
                Text(
                    text = summary,
                    style = PrismTypography.tabularFootnote.copy(fontWeight = FontWeight.Medium),
                    color = statusColor,
                )
            }
            val challengeUrl = inspectState.challengeUrl
            when {
                challengeUrl != null -> {
                    PrismFilledButton(
                        text = "打开 WebView 过盾后重测",
                        onClick = { onVerifyCf(challengeUrl) },
                        containerColor = scheme.statusFills.warning,
                        contentColor = scheme.statusFills.onWarning,
                        modifier = Modifier.fillMaxWidth(),
                        height = 42.dp,
                    )
                }
                site.canTryManualVerify() -> {
                    PrismTonalButton(
                        text = "尝试网页验证",
                        onClick = { onVerifyCf(null) },
                        contentColor = scheme.warning,
                        modifier = Modifier.fillMaxWidth(),
                        height = 42.dp,
                    )
                }
            }

            if (inspectState.previewResults.isNotEmpty()) {
                PrismCard(shape = PrismShape.lg) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "解析预览（前 ${inspectState.previewResults.size} 条）",
                            style = PrismTypography.footnoteMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        inspectState.previewResults.forEach { item ->
                            val seedLabel = item.seeders?.let { " · 做种 $it" }.orEmpty()
                            Text(
                                text = "${item.title} [${item.sizeText.ifBlank { "未知大小" }}$seedLabel]",
                                style = PrismTypography.footnote,
                                color = scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            PrismDivider()

            FieldLabel("URL")
            PrismFilledTextField(
                value = searchUrl,
                onValueChange = { searchUrl = it },
                placeholder = "https://example.com/search?q={k}",
                textStyle = PrismTypography.codeFootnote,
            )

            FieldLabel("测活词 (可选)")
            PrismFilledTextField(
                value = probeKeyword,
                onValueChange = { probeKeyword = it },
                placeholder = "如 frieren / inception / ubuntu",
                textStyle = PrismTypography.codeFootnote,
            )

            when (site.sourceType) {
                SiteSourceType.PROWLARR, SiteSourceType.TORZNAB -> {
                    FieldLabel("API Key")
                    PrismFilledTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        placeholder = "X-Api-Key",
                        textStyle = PrismTypography.codeFootnote,
                    )
                }
                SiteSourceType.RSS -> Unit
                SiteSourceType.JSON_API -> {
                    FieldLabel("Group")
                    PrismFilledTextField(value = groupExpr, onValueChange = { groupExpr = it }, placeholder = "results", textStyle = PrismTypography.codeFootnote)
                    FieldLabel("Title")
                    PrismFilledTextField(value = titleExpr, onValueChange = { titleExpr = it }, placeholder = "name", textStyle = PrismTypography.codeFootnote)
                    FieldLabel("Magnet")
                    PrismFilledTextField(value = magnetExpr, onValueChange = { magnetExpr = it }, placeholder = "magnet_uri|info_hash", textStyle = PrismTypography.codeFootnote)
                }
                SiteSourceType.HTML -> {
                    FieldLabel("Group")
                    PrismFilledTextField(value = groupExpr, onValueChange = { groupExpr = it }, placeholder = "//tr", textStyle = PrismTypography.codeFootnote)
                    FieldLabel("Title")
                    PrismFilledTextField(value = titleExpr, onValueChange = { titleExpr = it }, placeholder = ".//a", textStyle = PrismTypography.codeFootnote)
                    FieldLabel("Magnet")
                    PrismFilledTextField(value = magnetExpr, onValueChange = { magnetExpr = it }, placeholder = ".//a/@href", textStyle = PrismTypography.codeFootnote)
                }
            }

            Spacer(Modifier.height(4.dp))
            PrismFilledButton(
                text = "保存修改",
                onClick = {
                    val updatedHeaders = site.headers.toMutableMap().apply {
                        keys.filter { it.equals("X-Api-Key", ignoreCase = true) }.forEach { remove(it) }
                        if (apiKey.isNotBlank()) put("X-Api-Key", apiKey.trim())
                    }
                    onSaveRule(
                        site.copy(
                            searchUrl = searchUrl.trim(),
                            probeKeyword = probeKeyword.trim(),
                            headers = updatedHeaders,
                            groupExpr = groupExpr.trim(),
                            titleExpr = titleExpr.trim(),
                            magnetExpr = magnetExpr.trim(),
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                height = 48.dp,
            )
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = PrismTypography.footnoteMedium,
        color = PrismTheme.colors.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp),
    )
}

@Composable
internal fun AddApiSourceDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, type: SiteSourceType, serverUrl: String, apiKey: String, indexerId: String) -> Unit,
) {
    val scheme = PrismTheme.colors
    var selectedType by remember { mutableStateOf(SiteSourceType.PROWLARR) }
    var name by remember { mutableStateOf("Prowlarr 聚合") }
    var serverUrl by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var indexerId by remember { mutableStateOf("1") }

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "添加 API 聚合源",
        content = {
            PrismSegmentedControl(
                options = listOf(
                    SiteSourceType.PROWLARR to SiteSourceType.PROWLARR.label,
                    SiteSourceType.TORZNAB to SiteSourceType.TORZNAB.label,
                ),
                selected = selectedType,
                onSelect = { type ->
                    selectedType = type
                    if (name == "Prowlarr 聚合" || name == "Torznab 聚合") {
                        name = if (type == SiteSourceType.PROWLARR) "Prowlarr 聚合" else "Torznab 聚合"
                    }
                },
            )
            PrismFilledTextField(value = name, onValueChange = { name = it }, placeholder = "显示名称")
            PrismFilledTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                placeholder = "http://100.x.y.z:9696 或 https://域名",
                textStyle = PrismTypography.footnote,
            )
            PrismFilledTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                placeholder = "API Key (X-Api-Key)",
                textStyle = PrismTypography.codeFootnote,
            )
            if (selectedType == SiteSourceType.TORZNAB) {
                PrismFilledTextField(
                    value = indexerId,
                    onValueChange = { indexerId = it },
                    placeholder = "索引器 ID",
                )
            }
        },
        confirmText = "添加",
        confirmEnabled = serverUrl.isNotBlank(),
        onConfirm = { onConfirm(name, selectedType, serverUrl, apiKey, indexerId) },
    )
}
