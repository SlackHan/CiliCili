package com.lanhan.cilicili.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.subscription.SubscriptionSources
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismFilledTextField
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSegmentedControl
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsSubscriptionScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var urlInput by remember(settings.subscriptionUrl) { mutableStateOf(settings.subscriptionUrl) }
    var showImportModal by remember { mutableStateOf(false) }
    var showExportSecretsConfirm by remember { mutableStateOf(false) }
    var showResetPreserveConfirm by remember { mutableStateOf(false) }
    var showResetAllConfirm by remember { mutableStateOf(false) }
    var showResetSettingsConfirm by remember { mutableStateOf(false) }
    var pendingExportIncludeSecrets by remember { mutableStateOf(false) }

    val modifiedAll = remember(settings) { SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.SUBSCRIPTION_ALL) }
    val modifiedAdv = remember(settings) { SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.SUBSCRIPTION_ADVANCED) }
    val advExpanded = SettingsSearchIndex.KEY_SUB_ADVANCED in uiState.expandedSections

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
            }
            if (content.isNullOrBlank()) viewModel.emitMessage("无法读取所选文件")
            else viewModel.importRulesJson(content, replaceAll = false)
        }
    }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val payload = viewModel.exportRulesJson(includeSelfHostedApi = pendingExportIncludeSecrets)
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(payload) }
                    true
                }.getOrDefault(false)
            }
            viewModel.emitMessage(if (ok) "已保存规则 JSON 文件" else "保存规则文件失败")
        }
    }

    PrismFloatingHeaderScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            PrismTopBar(
                navigationIcon = {
                    PrismIconButton(
                        icon = CiliIcons.ArrowBack,
                        contentDescription = "返回",
                        onClick = onBack,
                        size = 40.dp,
                    )
                },
                title = {
                    Text(
                        text = "规则与订阅",
                        style = PrismTypography.title2,
                        color = scheme.onSurface,
                    )
                },
                actions = {
                    SettingsResetTopBarButton(
                        modifiedCount = modifiedAll,
                        onClick = { showResetSettingsConfirm = true },
                    )
                },
            )
        },
    ) { topContentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = topContentPadding + 8.dp, bottom = 28.dp + bottomInset),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PrismGroupedSection(title = "订阅源") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrismFilledTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        placeholder = "https://.../sites_live.json",
                        textStyle = PrismTypography.codeFootnote,
                    )
                    SubscriptionSources.OFFICIAL_PRESETS.forEach { (label, presetUrl) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    urlInput = presetUrl
                                    viewModel.setSubscriptionUrl(presetUrl)
                                }
                                .padding(vertical = 6.dp),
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
                            PrismSelectionCheck(selected = urlInput.trim() == presetUrl)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val lastSync = if (settings.lastSubscriptionSyncSummary.isNotBlank()) {
                            val prefix = if (settings.lastSubscriptionSyncAt > 0L) {
                                SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                                    .format(Date(settings.lastSubscriptionSyncAt)) + " · "
                            } else {
                                ""
                            }
                            "$prefix${settings.lastSubscriptionSyncSummary}"
                        } else {
                            "共 ${uiState.nodeStats.total} 条规则（可用 ${uiState.nodeStats.healthy}）"
                        }
                        Text(
                            text = lastSync,
                            style = PrismTypography.caption1,
                            color = scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                        )
                        PrismFilledButton(
                            text = if (uiState.isSyncingSubscription) "同步中…" else "立即同步",
                            onClick = { viewModel.syncSubscriptionNow(urlInput, replaceAll = false) },
                            enabled = !uiState.isSyncingSubscription && urlInput.isNotBlank(),
                            height = 36.dp,
                        )
                    }
                }
            }

            PrismGroupedSection(title = "自动同步策略") {
                PrismListRow(
                    title = "启动时自动检查订阅",
                    trailing = {
                        PrismSwitch(
                            checked = settings.autoSyncSubscription,
                            onCheckedChange = viewModel::setAutoSyncSubscription,
                        )
                    },
                    onClick = { viewModel.setAutoSyncSubscription(!settings.autoSyncSubscription) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("同步间隔", style = PrismTypography.bodyMedium, color = scheme.onSurface)
                        InlineDefaultResetChip(
                            defaultText = "24h",
                            visible = settings.subscriptionSyncIntervalHours != AppSettings.DEFAULT_SYNC_INTERVAL_HOURS,
                            onReset = { viewModel.setSubscriptionSyncIntervalHours(AppSettings.DEFAULT_SYNC_INTERVAL_HOURS) },
                        )
                    }
                    PrismSegmentedControl(
                        options = AppSettings.SYNC_INTERVAL_PRESETS,
                        selected = settings.subscriptionSyncIntervalHours,
                        onSelect = viewModel::setSubscriptionSyncIntervalHours,
                    )
                }
            }

            CollapsibleAdvancedSection(
                title = "规则导入、导出与维护",
                summary = "导入导出与规则重置",
                expanded = advExpanded,
                modifiedCount = modifiedAdv,
                onToggle = { viewModel.toggleSectionExpanded(SettingsSearchIndex.KEY_SUB_ADVANCED) },
            ) {
                PrismListRow(
                    title = "自动停用已移除的公开站点",
                    subtitle = "保留自定义与自建源",
                    trailing = {
                        PrismSwitch(
                            checked = settings.syncDeactivateMissing,
                            onCheckedChange = viewModel::setSyncDeactivateMissing,
                        )
                    },
                    onClick = { viewModel.setSyncDeactivateMissing(!settings.syncDeactivateMissing) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "从文件导入规则 JSON",
                    subtitle = "增量合并，保留自建源",
                    trailing = { DisclosureValue("选择文件") },
                    onClick = { importFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "粘贴导入规则 JSON",
                    onClick = { showImportModal = true },
                    trailing = { DisclosureValue("粘贴") },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "导出公开规则 JSON",
                    subtitle = "已剔除敏感信息",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrismTonalButton(
                                text = "复制",
                                onClick = {
                                    scope.launch {
                                        val text = viewModel.exportRulesJson(includeSelfHostedApi = false)
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("cilicili_rules", text))
                                        viewModel.emitMessage("已复制公开规则 JSON")
                                    }
                                },
                                height = 30.dp,
                            )
                            PrismTonalButton(
                                text = "保存",
                                onClick = {
                                    pendingExportIncludeSecrets = false
                                    exportFileLauncher.launch("cilicili_rules_public.json")
                                },
                                height = 30.dp,
                            )
                        }
                    },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "导出完整规则（含自建 API）",
                    subtitle = "仅私人备份，不含认证头",
                    onClick = { showExportSecretsConfirm = true },
                    trailing = { DisclosureValue("${uiState.nodeStats.selfHostedApi} 个自建") },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "重置为内置规则（保留自建 API）",
                    titleColor = scheme.destructive,
                    onClick = { showResetPreserveConfirm = true },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "全部重置为出厂规则",
                    titleColor = scheme.destructive,
                    onClick = { showResetAllConfirm = true },
                )
            }
        }
    }

    if (showImportModal) {
        ImportJsonRulesModal(
            onDismiss = { showImportModal = false },
            onConfirm = { raw, replaceAll ->
                showImportModal = false
                viewModel.importRulesJson(raw, replaceAll)
            },
        )
    }
    if (showExportSecretsConfirm) {
        ConfirmActionDialog(
            title = "导出完整规则？",
            message = "包含自建 Prowlarr/Torznab 地址，请勿公开分享。",
            confirmText = "保存文件",
            isDestructive = false,
            onDismiss = { showExportSecretsConfirm = false },
            onConfirm = {
                showExportSecretsConfirm = false
                pendingExportIncludeSecrets = true
                exportFileLauncher.launch("cilicili_rules_full.json")
            },
        )
    }
    if (showResetPreserveConfirm) {
        ConfirmActionDialog(
            title = "重置公开规则？",
            message = "恢复内置默认规则，保留自建 API 节点。",
            confirmText = "重置",
            onDismiss = { showResetPreserveConfirm = false },
            onConfirm = {
                showResetPreserveConfirm = false
                viewModel.resetRulesToDefaults(preserveApiSources = true)
            },
        )
    }
    if (showResetAllConfirm) {
        ConfirmActionDialog(
            title = "全部重置为出厂规则？",
            message = "将清除所有自定义规则与自建 API 节点。",
            confirmText = "全部重置",
            onDismiss = { showResetAllConfirm = false },
            onConfirm = {
                showResetAllConfirm = false
                viewModel.resetRulesToDefaults(preserveApiSources = false)
            },
        )
    }
    if (showResetSettingsConfirm) {
        ConfirmActionDialog(
            title = "重置订阅设置？",
            message = "恢复本页 $modifiedAll 项为默认（不影响节点规则）。",
            confirmText = "重置",
            onDismiss = { showResetSettingsConfirm = false },
            onConfirm = {
                showResetSettingsConfirm = false
                viewModel.resetScope(SettingsResetScope.SUBSCRIPTION_ALL)
            },
        )
    }
}
