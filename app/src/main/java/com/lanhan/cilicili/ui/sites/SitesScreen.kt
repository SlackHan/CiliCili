package com.lanhan.cilicili.ui.sites

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.components.CloudflareVerifyDialog
import com.lanhan.cilicili.ui.prism.PrismEmptyState
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
fun SitesScreen(
    viewModel: SitesViewModel,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scheme = PrismTheme.colors

    var showHealthDialog by remember { mutableStateOf(false) }
    var showImportJsonDialog by remember { mutableStateOf(false) }
    var showSubscriptionDialog by remember { mutableStateOf(false) }
    var showAddApiDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SitesEffect.CopyExportJson -> {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("cilicili_rules", effect.jsonText))
                    snackbarHostState.showSnackbar("已导出公开规则 JSON 到剪贴板（已自动排除自建 API 密钥）")
                }
                is SitesEffect.Message -> snackbarHostState.showSnackbar(effect.text)
            }
        }
    }

    val totalCount = state.allRules.size
    val enabledCount = state.allRules.count { it.enabled }
    val healthyCount = state.allRules.count { it.healthStatus == SiteHealthStatus.OK }
    val cfCount = state.allRules.count { it.healthStatus == SiteHealthStatus.CF_CHALLENGE }
    val otherCount = (totalCount - healthyCount - cfCount).coerceAtLeast(0)
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockClearance = 104.dp + bottomInset

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.pageBackground),
    ) {
        PrismTopBar(
            title = {
                Text(
                    text = "节点",
                    style = PrismTypography.title1,
                    color = scheme.onSurface,
                )
            },
            actions = {
                PrismIconButton(
                    icon = CiliIcons.Plus,
                    contentDescription = "添加聚合源",
                    onClick = { showAddApiDialog = true },
                    size = 38.dp,
                )

                Box {
                    PrismIconButton(
                        icon = CiliIcons.MoreVert,
                        contentDescription = "更多操作",
                        onClick = { showMoreMenu = true },
                        size = 38.dp,
                    )
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("添加 Prowlarr / Torznab 源", style = PrismTypography.calloutMedium) },
                            onClick = {
                                showMoreMenu = false
                                showAddApiDialog = true
                            },
                        )
                        HorizontalDivider(color = scheme.divider)
                        DropdownMenuItem(
                            text = { Text("仅启用可用站点", style = PrismTypography.calloutMedium) },
                            onClick = {
                                showMoreMenu = false
                                viewModel.enableOnlyHealthy()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("全部启用", style = PrismTypography.calloutMedium) },
                            onClick = {
                                showMoreMenu = false
                                viewModel.enableAll()
                            },
                        )
                        HorizontalDivider(color = scheme.divider)
                        DropdownMenuItem(
                            text = { Text("导入 JSON 规则", style = PrismTypography.calloutMedium) },
                            onClick = {
                                showMoreMenu = false
                                showImportJsonDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("远程订阅更新", style = PrismTypography.calloutMedium) },
                            onClick = {
                                showMoreMenu = false
                                showSubscriptionDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("导出 JSON 到剪贴板", style = PrismTypography.calloutMedium) },
                            onClick = {
                                showMoreMenu = false
                                viewModel.exportJson()
                            },
                        )
                        HorizontalDivider(color = scheme.divider)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "重置为内置规则",
                                    style = PrismTypography.calloutMedium,
                                    color = scheme.destructive,
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                viewModel.resetDefaults()
                            },
                        )
                    }
                }

                PrismFilledButton(
                    text = if (state.isCheckingHealth) "停止" else "测活",
                    onClick = {
                        if (state.isCheckingHealth) viewModel.cancelHealthCheck() else showHealthDialog = true
                    },
                    height = 38.dp,
                    containerColor = if (state.isCheckingHealth) scheme.onSurface else scheme.primary,
                    contentColor = if (state.isCheckingHealth) scheme.pageBackground else scheme.onPrimary,
                )
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = dockClearance),
        ) {
            item(key = "sites_overview_header") {
                SitesOverviewHeader(
                    state = state,
                    totalCount = totalCount,
                    enabledCount = enabledCount,
                    healthyCount = healthyCount,
                    cfCount = cfCount,
                    otherCount = otherCount,
                    onSearchQueryChange = viewModel::setSearchQuery,
                    onFilterSelect = viewModel::setFilter,
                )
            }

            if (state.filteredRules.isEmpty()) {
                item(key = "sites_empty") {
                    PrismEmptyState(
                        icon = CiliIcons.Nodes,
                        title = "无匹配节点",
                    )
                }
            } else {
                items(state.filteredRules, key = { it.id }) { rule ->
                    NodeStatusCard(
                        rule = rule,
                        onToggle = { enabled -> viewModel.toggleSite(rule.id, enabled) },
                        onClick = { viewModel.openInspect(rule) },
                        onVerifyCf = { viewModel.openCfVerifyForSite(rule) },
                    )
                }
            }
        }
    }

    if (showHealthDialog) {
        BatchHealthCheckDialog(
            totalCount = totalCount,
            onDismiss = { showHealthDialog = false },
            onConfirm = { keyword ->
                showHealthDialog = false
                viewModel.runHealthCheck(keyword)
            },
        )
    }

    if (showImportJsonDialog) {
        ImportJsonRulesDialog(
            onDismiss = { showImportJsonDialog = false },
            onConfirm = { rawText, replaceAll ->
                showImportJsonDialog = false
                viewModel.importJson(rawText, replaceAll)
            },
        )
    }

    if (showSubscriptionDialog) {
        RemoteSubscriptionDialog(
            subscriptionUrl = state.subscriptionUrl,
            autoSyncSubscription = state.autoSyncSubscription,
            lastSubscriptionSyncAt = state.lastSubscriptionSyncAt,
            lastSubscriptionSyncSummary = state.lastSubscriptionSyncSummary,
            onAutoSyncChange = viewModel::setAutoSyncSubscription,
            onDismiss = { showSubscriptionDialog = false },
            onConfirm = { url, replaceAll ->
                showSubscriptionDialog = false
                viewModel.importFromUrl(url, replaceAll)
            },
        )
    }

    if (showAddApiDialog) {
        AddApiSourceDialog(
            onDismiss = { showAddApiDialog = false },
            onConfirm = { name, type, url, apiKey, indexerId ->
                showAddApiDialog = false
                viewModel.addApiSource(name, type, url, apiKey, indexerId)
            },
        )
    }

    state.inspectState?.let { inspect ->
        SiteInspectSheet(
            inspectState = inspect,
            onDismiss = viewModel::dismissInspect,
            onKeywordChange = viewModel::updateInspectKeyword,
            onRunTest = viewModel::testSingleSite,
            onSaveRule = viewModel::saveEditedRule,
            onDeleteRule = { viewModel.deleteRule(inspect.site.id) },
            onVerifyCf = { url -> viewModel.openCfVerifyForSite(inspect.site, url) },
        )
    }

    state.cfVerifySite?.let { (site, url) ->
        CloudflareVerifyDialog(
            siteName = site.name,
            targetUrl = url,
            onVerified = viewModel::onCfVerified,
            onDismiss = viewModel::dismissCfVerify,
        )
    }
}
