package com.lanhan.cilicili.ui.settings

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.parser.MagnetNormalizer
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFilledTextField
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
fun SettingsEngineAdvancedScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var showTrackersDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var probeInput by remember(settings.defaultProbeKeyword) { mutableStateOf(settings.defaultProbeKeyword) }

    val customTrackerCount = remember(settings.customTrackers) {
        MagnetNormalizer.parseTrackerList(settings.customTrackers).size
    }
    val modifiedCount = remember(settings) {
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
                        text = "进阶检索与引擎",
                        style = PrismTypography.title2,
                        color = scheme.onSurface,
                    )
                },
                actions = {
                    SettingsResetTopBarButton(
                        modifiedCount = modifiedCount,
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
            PrismGroupedSection(title = "并发与超时") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DefaultablePrismSlider(
                        label = "并发站点数",
                        valueText = "${settings.maxConcurrency}",
                        value = settings.maxConcurrency,
                        defaultValue = AppSettings.DEFAULT_MAX_CONCURRENCY,
                        defaultText = "${AppSettings.DEFAULT_MAX_CONCURRENCY}",
                        valueRange = AppSettings.MIN_CONCURRENCY..AppSettings.MAX_CONCURRENCY,
                        onValueChange = viewModel::setMaxConcurrency,
                    )
                    PrismDivider()
                    DefaultablePrismSlider(
                        label = "普通请求超时",
                        valueText = "${settings.timeoutSeconds}s",
                        value = settings.timeoutSeconds,
                        defaultValue = AppSettings.DEFAULT_TIMEOUT_SECONDS,
                        defaultText = "${AppSettings.DEFAULT_TIMEOUT_SECONDS}s",
                        valueRange = AppSettings.MIN_TIMEOUT_SECONDS..AppSettings.MAX_TIMEOUT_SECONDS,
                        onValueChange = viewModel::setTimeoutSeconds,
                    )
                    PrismDivider()
                    DefaultablePrismSlider(
                        label = "自建 API 读超时",
                        valueText = "${settings.apiReadTimeoutSeconds}s",
                        value = settings.apiReadTimeoutSeconds,
                        defaultValue = AppSettings.DEFAULT_API_READ_TIMEOUT_SECONDS,
                        defaultText = "${AppSettings.DEFAULT_API_READ_TIMEOUT_SECONDS}s",
                        valueRange = AppSettings.MIN_API_READ_TIMEOUT_SECONDS..AppSettings.MAX_API_READ_TIMEOUT_SECONDS,
                        onValueChange = viewModel::setApiReadTimeoutSeconds,
                    )
                    PrismDivider()
                    DefaultablePrismSlider(
                        label = "详情磁力缓存上限",
                        valueText = if (settings.detailCacheSize == 0) "关闭" else "${settings.detailCacheSize} 条",
                        value = settings.detailCacheSize / 64,
                        defaultValue = AppSettings.DEFAULT_DETAIL_CACHE_SIZE / 64,
                        defaultText = "${AppSettings.DEFAULT_DETAIL_CACHE_SIZE} 条",
                        valueRange = 0..(AppSettings.MAX_DETAIL_CACHE_SIZE / 64),
                        onValueChange = { viewModel.setDetailCacheSize(it * 64) },
                    )
                }
            }

            PrismGroupedSection(title = "揭幕与过滤") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    DefaultablePrismSlider(
                        label = "首屏揭幕缓冲窗口",
                        valueText = if (settings.revealWindowMs == 0) "即时流式" else "${settings.revealWindowMs}ms",
                        value = settings.revealWindowMs / 200,
                        defaultValue = AppSettings.DEFAULT_REVEAL_WINDOW_MS / 200,
                        defaultText = "${AppSettings.DEFAULT_REVEAL_WINDOW_MS}ms",
                        valueRange = 0..(AppSettings.MAX_REVEAL_WINDOW_MS / 200),
                        onValueChange = { viewModel.setRevealWindowMs(it * 200) },
                    )
                }
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "严格相关性过滤",
                    subtitle = "关闭后保留非匹配结果",
                    trailing = {
                        PrismSwitch(
                            checked = settings.strictRelevanceFilter,
                            onCheckedChange = viewModel::setStrictRelevanceFilter,
                        )
                    },
                    onClick = { viewModel.setStrictRelevanceFilter(!settings.strictRelevanceFilter) },
                )
            }

            PrismGroupedSection(title = "磁力细节") {
                PrismListRow(
                    title = "自定义 Tracker 列表",
                    trailing = { DisclosureValue(if (customTrackerCount > 0) "$customTrackerCount 条" else "默认") },
                    onClick = { showTrackersDialog = true },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "磁力链包含显示名称 (&dn)",
                    trailing = {
                        PrismSwitch(
                            checked = settings.includeDisplayNameInMagnet,
                            onCheckedChange = viewModel::setIncludeDisplayNameInMagnet,
                        )
                    },
                    onClick = { viewModel.setIncludeDisplayNameInMagnet(!settings.includeDisplayNameInMagnet) },
                )
            }

            PrismGroupedSection(title = "测活与健康追踪") {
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
                        Text("默认测活关键词", style = PrismTypography.bodyMedium, color = scheme.onSurface)
                        InlineDefaultResetChip(
                            defaultText = AppSettings.DEFAULT_PROBE_KEYWORD,
                            visible = settings.defaultProbeKeyword != AppSettings.DEFAULT_PROBE_KEYWORD,
                            onReset = {
                                probeInput = AppSettings.DEFAULT_PROBE_KEYWORD
                                viewModel.setDefaultProbeKeyword(AppSettings.DEFAULT_PROBE_KEYWORD)
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PrismFilledTextField(
                            value = probeInput,
                            onValueChange = { probeInput = it },
                            placeholder = AppSettings.DEFAULT_PROBE_KEYWORD,
                            modifier = Modifier.weight(1f),
                        )
                        PrismTonalButton(
                            text = "保存",
                            onClick = { viewModel.setDefaultProbeKeyword(probeInput) },
                            height = 36.dp,
                        )
                    }
                }
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "搜索时被动追踪节点健康度",
                    trailing = {
                        PrismSwitch(
                            checked = settings.passiveHealthTracking,
                            onCheckedChange = viewModel::setPassiveHealthTracking,
                        )
                    },
                    onClick = { viewModel.setPassiveHealthTracking(!settings.passiveHealthTracking) },
                )
                if (settings.passiveHealthTracking) {
                    PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        DefaultablePrismSlider(
                            label = "健康节点连续失败容错",
                            valueText = "${settings.passiveFailureThreshold} 次",
                            value = settings.passiveFailureThreshold,
                            defaultValue = AppSettings.DEFAULT_PASSIVE_FAILURE_THRESHOLD,
                            defaultText = "${AppSettings.DEFAULT_PASSIVE_FAILURE_THRESHOLD} 次",
                            valueRange = 1..AppSettings.MAX_PASSIVE_FAILURE_THRESHOLD,
                            onValueChange = viewModel::setPassiveFailureThreshold,
                        )
                    }
                }
            }
        }
    }

    if (showTrackersDialog) {
        CustomTrackersDialog(
            initialRaw = settings.customTrackers,
            onDismiss = { showTrackersDialog = false },
            onSave = {
                viewModel.setCustomTrackers(it)
                showTrackersDialog = false
            },
        )
    }

    if (showResetConfirm) {
        ConfirmActionDialog(
            title = "重置检索进阶设置？",
            message = "恢复本页 $modifiedCount 项为默认。",
            confirmText = "重置",
            onDismiss = { showResetConfirm = false },
            onConfirm = {
                showResetConfirm = false
                viewModel.resetScope(SettingsResetScope.ENGINE_ADVANCED)
            },
        )
    }
}
