package com.lanhan.cilicili.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismDropdownItem
import com.lanhan.cilicili.ui.prism.PrismDropdownMenu
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGlyphBadge
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSegmentedControl
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.prismPopupAnchor
import com.lanhan.cilicili.ui.prism.rememberPrismPopupAnchor
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
fun SettingsEngineScreen(
    viewModel: SettingsViewModel,
    onOpenAdvanced: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val context = LocalContext.current
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var showSortMenu by remember { mutableStateOf(false) }
    var showSavedTermsSheet by remember { mutableStateOf(false) }
    var showDownloaderSheet by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val pinnedCount = remember(settings.savedFilterTerms) {
        settings.savedFilterTerms.count { it.pinned }
    }
    val downloaderLabel = remember(settings.downloaderPackage, context) {
        resolveDownloaderLabel(context, settings.downloaderPackage)
    }
    val modifiedBasic = remember(settings) {
        SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.ENGINE_BASIC)
    }
    val modifiedAdv = remember(settings) {
        SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.ENGINE_ADVANCED)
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
                        text = "检索与行为",
                        style = PrismTypography.title2,
                        color = scheme.onSurface,
                    )
                },
                actions = {
                    SettingsResetTopBarButton(
                        modifiedCount = modifiedBasic,
                        onClick = { showResetConfirm = true },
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
            PrismGroupedSection(title = "排序与筛选") {
                PrismListRow(
                    title = "默认排序",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Sort) },
                    trailing = {
                        Box {
                            val sortAnchor = rememberPrismPopupAnchor()
                            PrismTonalButton(
                                text = settings.defaultSortOption.label,
                                onClick = { showSortMenu = true },
                                height = 32.dp,
                                modifier = Modifier.prismPopupAnchor(sortAnchor),
                            )
                            PrismDropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                anchor = sortAnchor,
                                alignEnd = true,
                            ) {
                                SortOption.entries.forEach { option ->
                                    PrismDropdownItem(
                                        text = option.label,
                                        leadingIcon = if (settings.defaultSortOption == option) CiliIcons.Check else null,
                                        onClick = {
                                            showSortMenu = false
                                            viewModel.setDefaultSortOption(option)
                                        },
                                    )
                                }
                            }
                        }
                    },
                    onClick = { showSortMenu = true },
                )
                if (settings.defaultSortOption.supportsDirection) {
                    PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                    PrismListRow(
                        title = "默认升序排列",
                        trailing = {
                            PrismSwitch(
                                checked = settings.defaultSortAscending,
                                onCheckedChange = viewModel::setDefaultSortAscending,
                            )
                        },
                        onClick = { viewModel.setDefaultSortAscending(!settings.defaultSortAscending) },
                    )
                }
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "常用筛选词库",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Filter) },
                    trailing = {
                        val label = if (pinnedCount > 0) "${settings.savedFilterTerms.size} · 常驻$pinnedCount" else "${settings.savedFilterTerms.size} 条"
                        DisclosureValue(label)
                    },
                    onClick = { showSavedTermsSheet = true },
                )
            }

            PrismGroupedSection(title = "点击与下载器") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    PrismSegmentedControl(
                        options = listOf(
                            DefaultResultAction.ASK to "询问",
                            DefaultResultAction.COPY to "复制",
                            DefaultResultAction.OPEN_DOWNLOADER to "下载",
                        ),
                        selected = settings.defaultAction,
                        onSelect = viewModel::setDefaultAction,
                    )
                }
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "目标下载器",
                    leading = { PrismGlyphBadge(icon = CiliIcons.ExternalLink) },
                    trailing = { DisclosureValue(downloaderLabel) },
                    onClick = { showDownloaderSheet = true },
                )
            }

            PrismGroupedSection(title = "磁力增强") {
                PrismListRow(
                    title = "自动附加公共 Tracker",
                    subtitle = "PT 私有站请关闭",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Bolt) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.appendPublicTrackers,
                            onCheckedChange = viewModel::setAppendPublicTrackers,
                        )
                    },
                    onClick = { viewModel.setAppendPublicTrackers(!settings.appendPublicTrackers) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "刷新公共 Tracker 列表",
                    subtitle = settings.lastTrackerListRefreshSummary.ifBlank { "失败时回退内置默认列表" },
                    leading = { PrismGlyphBadge(icon = CiliIcons.Refresh) },
                    trailing = { DisclosureValue("更新") },
                    onClick = viewModel::refreshPublicTrackers,
                )
            }

            AdvancedEntryRow(
                title = "进阶检索与引擎",
                summary = "并发、超时、缓存、缓冲、测活",
                modifiedCount = modifiedAdv,
                onClick = onOpenAdvanced,
            )
        }
    }

    if (showSavedTermsSheet) {
        SavedFilterTermsSheet(
            terms = settings.savedFilterTerms,
            onAddTerm = viewModel::addSavedFilterTerm,
            onTogglePin = viewModel::togglePinFilterTerm,
            onFlipPolarity = viewModel::flipFilterTermPolarity,
            onDeleteTerm = viewModel::deleteFilterTerm,
            onClearAll = viewModel::clearSavedFilterTerms,
            onDismiss = { showSavedTermsSheet = false },
        )
    }

    if (showDownloaderSheet) {
        DownloaderPickerSheet(
            currentPackage = settings.downloaderPackage,
            onSelect = {
                viewModel.setDownloaderPackage(it)
                showDownloaderSheet = false
            },
            onDismiss = { showDownloaderSheet = false },
        )
    }

    if (showResetConfirm) {
        ConfirmActionDialog(
            title = "重置检索基础设置？",
            message = "恢复本页 $modifiedBasic 项为默认。",
            confirmText = "重置",
            onDismiss = { showResetConfirm = false },
            onConfirm = {
                showResetConfirm = false
                viewModel.resetScope(SettingsResetScope.ENGINE_BASIC)
            },
        )
    }
}
