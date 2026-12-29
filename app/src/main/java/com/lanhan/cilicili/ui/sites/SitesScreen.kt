package com.lanhan.cilicili.ui.sites

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.components.CloudflareVerifyDialog
import com.lanhan.cilicili.ui.prism.PrismCorner
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismDropdownItem
import com.lanhan.cilicili.ui.prism.PrismDropdownMenu
import com.lanhan.cilicili.ui.prism.PrismEmptyState
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGlassButtonGroup
import com.lanhan.cilicili.ui.prism.PrismGlassGroupIcon
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.prismPopupAnchor
import com.lanhan.cilicili.ui.prism.rememberPrismPopupAnchor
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

    val proMode = state.proNodeMode
    val totalCount = state.allRules.size
    val enabledCount = state.allRules.count { it.enabled }
    val healthyCount = state.allRules.count { it.healthStatus == SiteHealthStatus.OK }
    val cfCount = state.allRules.count { it.healthStatus == SiteHealthStatus.CF_CHALLENGE }
    val failedCount = state.allRules.count { it.healthStatus.isFailed }
    val pendingCount = state.allRules.count { it.healthStatus.isPendingOrUnknown }
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockClearance = 104.dp + bottomInset

    PrismFloatingHeaderScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            PrismTopBar(
                title = {
                    Text(
                        text = "节点",
                        style = PrismTypography.title1,
                        color = scheme.onSurface,
                    )
                },
                actions = {
                    if (proMode) {
                        PrismGlassButtonGroup(height = 40.dp) {
                            PrismGlassGroupIcon(
                                icon = CiliIcons.Plus,
                                contentDescription = "添加聚合源",
                                onClick = { showAddApiDialog = true },
                                slotSize = 35.dp,
                                iconSize = 19.dp,
                            )
                            Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                val moreAnchor = rememberPrismPopupAnchor()
                                PrismGlassGroupIcon(
                                    icon = CiliIcons.MoreHoriz,
                                    contentDescription = "更多操作",
                                    onClick = { showMoreMenu = true },
                                    slotSize = 35.dp,
                                    iconSize = 19.dp,
                                    modifier = Modifier.prismPopupAnchor(moreAnchor),
                                )
                                PrismDropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false },
                                    anchor = moreAnchor,
                                    alignEnd = true,
                                    anchorIcon = CiliIcons.MoreHoriz,
                                ) {
                                    PrismDropdownItem(
                                        text = "添加 Prowlarr / Torznab 源",
                                        leadingIcon = CiliIcons.Plus,
                                        onClick = {
                                            showMoreMenu = false
                                            showAddApiDialog = true
                                        },
                                    )
                                    PrismDivider(insetStart = 14.dp, insetEnd = 14.dp)
                                    PrismDropdownItem(
                                        text = "仅启用可用站点",
                                        leadingIcon = CiliIcons.Check,
                                        onClick = {
                                            showMoreMenu = false
                                            viewModel.enableOnlyHealthy()
                                        },
                                    )
                                    PrismDropdownItem(
                                        text = "关闭不可用站点",
                                        leadingIcon = CiliIcons.Check,
                                        onClick = {
                                            showMoreMenu = false
                                            viewModel.disableUnavailable()
                                        },
                                    )
                                    PrismDropdownItem(
                                        text = "全部启用",
                                        leadingIcon = CiliIcons.Nodes,
                                        onClick = {
                                            showMoreMenu = false
                                            viewModel.enableAll()
                                        },
                                    )
                                    PrismDivider(insetStart = 14.dp, insetEnd = 14.dp)
                                    PrismDropdownItem(
                                        text = "导入 JSON 规则",
                                        leadingIcon = CiliIcons.Download,
                                        onClick = {
                                            showMoreMenu = false
                                            showImportJsonDialog = true
                                        },
                                    )
                                    PrismDropdownItem(
                                        text = "远程订阅更新",
                                        leadingIcon = CiliIcons.Refresh,
                                        onClick = {
                                            showMoreMenu = false
                                            showSubscriptionDialog = true
                                        },
                                    )
                                    PrismDropdownItem(
                                        text = "导出 JSON 到剪贴板",
                                        leadingIcon = CiliIcons.Copy,
                                        onClick = {
                                            showMoreMenu = false
                                            viewModel.exportJson()
                                        },
                                    )
                                    PrismDivider(insetStart = 14.dp, insetEnd = 14.dp)
                                    PrismDropdownItem(
                                        text = "重置为内置规则",
                                        textColor = scheme.destructive,
                                        leadingIcon = CiliIcons.Trash,
                                        onClick = {
                                            showMoreMenu = false
                                            viewModel.resetDefaults()
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        Box {
                            val moreAnchor = rememberPrismPopupAnchor()
                            PrismIconButton(
                                icon = CiliIcons.MoreHoriz,
                                contentDescription = "更多操作",
                                onClick = { showMoreMenu = true },
                                size = 40.dp,
                                iconSize = 19.dp,
                                modifier = Modifier.prismPopupAnchor(moreAnchor),
                            )
                            PrismDropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                                anchor = moreAnchor,
                                alignEnd = true,
                                anchorIcon = CiliIcons.MoreHoriz,
                            ) {
                                PrismDropdownItem(
                                    text = "关闭不可用",
                                    leadingIcon = CiliIcons.Check,
                                    onClick = {
                                        showMoreMenu = false
                                        viewModel.disableUnavailable()
                                    },
                                )
                                PrismDropdownItem(
                                    text = "全部启用",
                                    leadingIcon = CiliIcons.Nodes,
                                    onClick = {
                                        showMoreMenu = false
                                        viewModel.enableAll()
                                    },
                                )
                                PrismDivider(insetStart = 14.dp, insetEnd = 14.dp)
                                PrismDropdownItem(
                                    text = "更新规则",
                                    leadingIcon = CiliIcons.Refresh,
                                    onClick = {
                                        showMoreMenu = false
                                        viewModel.importFromUrl(state.subscriptionUrl, replaceAll = false)
                                    },
                                )
                            }
                        }
                    }

                    PrismFilledButton(
                        text = if (state.isCheckingHealth) "停止" else "测活",
                        onClick = {
                            when {
                                state.isCheckingHealth -> viewModel.cancelHealthCheck()
                                proMode -> showHealthDialog = true
                                else -> viewModel.runHealthCheck(null)
                            }
                        },
                        height = 40.dp,
                        useGlass = true,
                        containerColor = if (state.isCheckingHealth) scheme.onSurface else scheme.primary,
                        contentColor = if (state.isCheckingHealth) scheme.pageBackground else scheme.onPrimary,
                    )
                },
            )
        },
    ) { topContentPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topContentPadding + 2.dp, bottom = dockClearance),
        ) {
            item(key = "sites_overview_header") {
                SitesOverviewHeader(
                    state = state,
                    totalCount = totalCount,
                    enabledCount = enabledCount,
                    healthyCount = healthyCount,
                    cfCount = cfCount,
                    failedCount = failedCount,
                    unknownCount = pendingCount,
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
                // Continuous 26.dp inset-grouped node list matching Search Results & Settings
                itemsIndexed(state.filteredRules, key = { _, rule -> rule.id }) { idx, rule ->
                    val isFirst = idx == 0
                    val isLast = idx == state.filteredRules.lastIndex
                    val shape = when {
                        isFirst && isLast -> PrismShape.listGroup
                        isFirst -> PrismShape.top(PrismCorner.ListGroup)
                        isLast -> PrismShape.vertical(top = PrismCorner.None, bottom = PrismCorner.ListGroup)
                        else -> PrismShape.none
                    }
                    NodeStatusCard(
                        rule = rule,
                        proMode = proMode,
                        positionShape = shape,
                        showTopDivider = !isFirst,
                        onToggle = { enabled -> viewModel.toggleSite(rule.id, enabled) },
                        onClick = { viewModel.openInspect(rule) },
                        onVerifyCf = { viewModel.openCfVerifyForSite(rule) },
                    )
                }
            }
        }
    }

    if (proMode && showHealthDialog) {
        BatchHealthCheckDialog(
            totalCount = totalCount,
            onDismiss = { showHealthDialog = false },
            onConfirm = { keyword ->
                showHealthDialog = false
                viewModel.runHealthCheck(keyword)
            },
        )
    }

    if (proMode && showImportJsonDialog) {
        ImportJsonRulesDialog(
            onDismiss = { showImportJsonDialog = false },
            onConfirm = { rawText, replaceAll ->
                showImportJsonDialog = false
                viewModel.importJson(rawText, replaceAll)
            },
        )
    }

    if (proMode && showSubscriptionDialog) {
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

    if (proMode && showAddApiDialog) {
        AddApiSourceDialog(
            onDismiss = { showAddApiDialog = false },
            onConfirm = { name, type, url, apiKey, indexerId ->
                showAddApiDialog = false
                viewModel.addApiSource(name, type, url, apiKey, indexerId)
            },
        )
    }

    state.inspectState?.let { inspect ->
        val liveSite = state.allRules.firstOrNull { it.id == inspect.site.id } ?: inspect.site
        val liveInspect = inspect.copy(site = liveSite)
        if (proMode) {
            SiteInspectSheet(
                inspectState = liveInspect,
                onDismiss = viewModel::dismissInspect,
                onKeywordChange = viewModel::updateInspectKeyword,
                onRunTest = viewModel::testSingleSite,
                onSaveRule = viewModel::saveEditedRule,
                onDeleteRule = { viewModel.deleteRule(liveSite.id) },
                onVerifyCf = { url -> viewModel.openCfVerifyForSite(liveSite, url) },
            )
        } else {
            SimpleNodeInspectSheet(
                inspectState = liveInspect,
                onDismiss = viewModel::dismissInspect,
                onToggle = { enabled -> viewModel.toggleSite(liveSite.id, enabled) },
                onRunTest = viewModel::testSingleSite,
                onDeleteRule = { viewModel.deleteRule(liveSite.id) },
                onVerifyCf = { url -> viewModel.openCfVerifyForSite(liveSite, url) },
            )
        }
    }

    state.cfVerifySite?.let { (site, url) ->
        CloudflareVerifyDialog(
            siteName = site.name,
            targetUrl = url,
            proxyConfig = state.proxyConfig,
            onVerified = viewModel::onCfVerified,
            onDismiss = viewModel::dismissCfVerify,
        )
    }
}
