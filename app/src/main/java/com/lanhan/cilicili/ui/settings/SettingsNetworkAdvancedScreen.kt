package com.lanhan.cilicili.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.ProxyMode
import com.lanhan.cilicili.domain.model.UserAgentPreset
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFilledTextField
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismSegmentedControl
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDnsAdvancedScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var proxyUser by remember(settings.proxyConfig.username) { mutableStateOf(settings.proxyConfig.username) }
    var proxyPass by remember(settings.proxyConfig.password) { mutableStateOf(settings.proxyConfig.password) }
    var bypassInput by remember(settings.proxyBypassList) { mutableStateOf(settings.proxyBypassList) }
    var uaInput by remember(settings.customUserAgent) { mutableStateOf(settings.customUserAgent) }
    var langInput by remember(settings.acceptLanguage) { mutableStateOf(settings.acceptLanguage) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val modifiedCount = remember(settings) {
        SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.DNS_ADVANCED)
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
                        text = "进阶网络与请求",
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
            PrismGroupedSection(title = "DoH 解析策略") {
                PrismListRow(
                    title = "失败时回退系统 DNS",
                    subtitle = "关闭防污染，不通则解析失败",
                    trailing = {
                        PrismSwitch(
                            checked = settings.dohFallbackToSystem,
                            onCheckedChange = viewModel::setDohFallbackToSystem,
                        )
                    },
                    onClick = { viewModel.setDohFallbackToSystem(!settings.dohFallbackToSystem) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "包含 IPv6 (AAAA) 解析",
                    trailing = {
                        PrismSwitch(
                            checked = settings.dohIncludeIpv6,
                            onCheckedChange = viewModel::setDohIncludeIpv6,
                        )
                    },
                    onClick = { viewModel.setDohIncludeIpv6(!settings.dohIncludeIpv6) },
                )
            }

            PrismGroupedSection(title = "代理认证与绕过") {
                PrismListRow(
                    title = "局域网与 Tailscale 自动直连",
                    subtitle = "私网、.ts.net、.local 直连",
                    trailing = {
                        PrismSwitch(
                            checked = settings.bypassPrivateNetworks,
                            onCheckedChange = viewModel::setBypassPrivateNetworks,
                        )
                    },
                    onClick = { viewModel.setBypassPrivateNetworks(!settings.bypassPrivateNetworks) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "自定义绕过域名",
                        style = PrismTypography.footnoteMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    PrismFilledTextField(
                        value = bypassInput,
                        onValueChange = { bypassInput = it },
                        placeholder = "*.example.com, nas.home",
                        singleLine = false,
                        minHeight = 64.dp,
                        maxLines = 4,
                        textStyle = PrismTypography.codeFootnote,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        PrismTonalButton(
                            text = "保存绕过规则",
                            onClick = { viewModel.setProxyBypassList(bypassInput) },
                            height = 32.dp,
                        )
                    }
                }
                if (settings.proxyConfig.mode == ProxyMode.HTTP) {
                    PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "HTTP 代理认证",
                            style = PrismTypography.footnoteMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PrismFilledTextField(
                                value = proxyUser,
                                onValueChange = { proxyUser = it },
                                placeholder = "账号",
                                textStyle = PrismTypography.codeFootnote,
                                modifier = Modifier.weight(1f),
                            )
                            PrismFilledTextField(
                                value = proxyPass,
                                onValueChange = { proxyPass = it },
                                placeholder = "密码",
                                textStyle = PrismTypography.codeFootnote,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            PrismTonalButton(
                                text = "保存认证",
                                onClick = {
                                    viewModel.setProxyConfig(
                                        settings.proxyConfig.copy(
                                            username = proxyUser.trim(),
                                            password = proxyPass,
                                        ),
                                    )
                                },
                                height = 32.dp,
                            )
                        }
                    }
                }
            }

            PrismGroupedSection(
                title = "请求参数",
                footer = "过盾站点自动沿用验证页 UA。",
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("User-Agent", style = PrismTypography.bodyMedium, color = scheme.onSurface)
                        InlineDefaultResetChip(
                            defaultText = "默认",
                            visible = settings.customUserAgent.isNotBlank(),
                            onReset = {
                                uaInput = ""
                                viewModel.setCustomUserAgent("")
                            },
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        UserAgentPreset.entries.forEach { preset ->
                            val isSelected = (preset == UserAgentPreset.DEFAULT && uaInput.isBlank()) ||
                                uaInput.trim() == preset.value
                            PrismPillChip(
                                text = preset.label,
                                selected = isSelected,
                                onClick = {
                                    val next = if (preset == UserAgentPreset.DEFAULT) "" else preset.value
                                    uaInput = next
                                    viewModel.setCustomUserAgent(next)
                                },
                                height = 32.dp,
                            )
                        }
                    }
                    PrismFilledTextField(
                        value = uaInput,
                        onValueChange = { uaInput = it },
                        placeholder = "留空用默认 Chrome UA",
                        singleLine = false,
                        minHeight = 56.dp,
                        maxLines = 3,
                        textStyle = PrismTypography.codeFootnote,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        PrismTonalButton(
                            text = "应用 UA",
                            onClick = { viewModel.setCustomUserAgent(uaInput) },
                            height = 32.dp,
                        )
                    }

                    PrismDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Accept-Language", style = PrismTypography.bodyMedium, color = scheme.onSurface)
                        InlineDefaultResetChip(
                            defaultText = "默认",
                            visible = settings.acceptLanguage != AppSettings.DEFAULT_ACCEPT_LANGUAGE,
                            onReset = {
                                langInput = AppSettings.DEFAULT_ACCEPT_LANGUAGE
                                viewModel.setAcceptLanguage(AppSettings.DEFAULT_ACCEPT_LANGUAGE)
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PrismFilledTextField(
                            value = langInput,
                            onValueChange = { langInput = it },
                            placeholder = AppSettings.DEFAULT_ACCEPT_LANGUAGE,
                            textStyle = PrismTypography.codeFootnote,
                            modifier = Modifier.weight(1f),
                        )
                        PrismTonalButton(
                            text = "保存",
                            onClick = { viewModel.setAcceptLanguage(langInput) },
                            height = 36.dp,
                        )
                    }

                    PrismDivider()

                    DefaultablePrismSlider(
                        label = "单响应体上限",
                        valueText = "${settings.maxResponseSizeMb} MB",
                        value = settings.maxResponseSizeMb,
                        defaultValue = AppSettings.DEFAULT_MAX_RESPONSE_MB,
                        defaultText = "${AppSettings.DEFAULT_MAX_RESPONSE_MB} MB",
                        valueRange = AppSettings.MIN_RESPONSE_MB..AppSettings.MAX_RESPONSE_MB,
                        onValueChange = viewModel::setMaxResponseSizeMb,
                    )

                    PrismDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("瞬时故障重试次数", style = PrismTypography.bodyMedium, color = scheme.onSurface)
                        InlineDefaultResetChip(
                            defaultText = "关闭",
                            visible = settings.retryCount != 0,
                            onReset = { viewModel.setRetryCount(0) },
                        )
                    }
                    PrismSegmentedControl(
                        options = (0..AppSettings.MAX_RETRY_COUNT).map { it to if (it == 0) "关闭" else "${it}次" },
                        selected = settings.retryCount,
                        onSelect = viewModel::setRetryCount,
                    )
                }
            }
        }
    }

    if (showResetConfirm) {
        ConfirmActionDialog(
            title = "重置网络进阶设置？",
            message = "恢复本页 $modifiedCount 项为默认。",
            confirmText = "重置",
            onDismiss = { showResetConfirm = false },
            onConfirm = {
                showResetConfirm = false
                viewModel.resetScope(SettingsResetScope.DNS_ADVANCED)
            },
        )
    }
}
