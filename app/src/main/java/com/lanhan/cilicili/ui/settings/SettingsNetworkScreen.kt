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
import androidx.compose.foundation.layout.width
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
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyMode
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
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
fun SettingsDnsScreen(
    viewModel: SettingsViewModel,
    onOpenAdvanced: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var customDohInput by remember(settings.customDohUrl) { mutableStateOf(settings.customDohUrl) }
    var selectedProxyMode by remember(settings.proxyConfig.mode) { mutableStateOf(settings.proxyConfig.mode) }
    var proxyHost by remember(settings.proxyConfig.host) { mutableStateOf(settings.proxyConfig.host) }
    var proxyPortText by remember(settings.proxyConfig.port) { mutableStateOf(settings.proxyConfig.port.toString()) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val parsedPort = proxyPortText.trim().toIntOrNull()?.takeIf { it in 1..65535 }
    val isHostValid = ProxyConfig.isValidHost(proxyHost)
    val canApplyProxy = selectedProxyMode == ProxyMode.DIRECT || (isHostValid && parsedPort != null)
    val isCustomDohValid = DohProvider.isValidCustomUrl(customDohInput)
    val modifiedBasic = remember(settings) { SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.DNS_BASIC) }
    val modifiedAdv = remember(settings) { SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.DNS_ADVANCED) }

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
                        text = "网络与 DNS",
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
            PrismGroupedSection(title = "加密 DNS (DoH)") {
                DohProvider.entries.forEachIndexed { idx, provider ->
                    if (idx > 0) PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                    val selected = settings.dohProvider == provider
                    val title = when (provider) {
                        DohProvider.SYSTEM -> "系统默认"
                        DohProvider.ALIDNS -> "阿里 AliDNS"
                        DohProvider.CLOUDFLARE -> "Cloudflare"
                        DohProvider.QUAD9 -> "Quad9"
                        DohProvider.CUSTOM -> "自定义 DoH"
                    }
                    val subtitle = when (provider) {
                        DohProvider.CUSTOM -> settings.customDohUrl.takeIf { it.isNotBlank() }
                        else -> provider.bootstrapIps.firstOrNull()
                    }
                    PrismListRow(
                        title = title,
                        subtitle = subtitle,
                        trailing = { PrismSelectionCheck(selected = selected) },
                        onClick = { viewModel.setDohProvider(provider) },
                    )
                }

                if (settings.dohProvider == DohProvider.CUSTOM) {
                    PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PrismFilledTextField(
                            value = customDohInput,
                            onValueChange = { customDohInput = it },
                            placeholder = "https://dns.example.com/dns-query",
                            textStyle = PrismTypography.codeFootnote,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (customDohInput.isNotBlank() && !isCustomDohValid) "须以 https:// 开头且域名有效" else "兼容 RFC 8484 DoH",
                                style = PrismTypography.caption1,
                                color = if (customDohInput.isNotBlank() && !isCustomDohValid) scheme.error else scheme.onSurfaceVariant,
                            )
                            PrismFilledButton(
                                text = "保存",
                                onClick = { viewModel.setCustomDoh(customDohInput) },
                                enabled = isCustomDohValid,
                                height = 34.dp,
                            )
                        }
                    }
                }
            }

            PrismGroupedSection(title = "应用内代理") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PrismSegmentedControl(
                        options = ProxyMode.entries.map { it to it.label },
                        selected = selectedProxyMode,
                        onSelect = { mode ->
                            selectedProxyMode = mode
                            if (mode == ProxyMode.DIRECT) {
                                viewModel.setProxyConfig(
                                    ProxyConfig(
                                        mode = ProxyMode.DIRECT,
                                        host = proxyHost.trim(),
                                        port = parsedPort ?: ProxyConfig.DEFAULT_PORT,
                                        username = settings.proxyConfig.username,
                                        password = settings.proxyConfig.password,
                                    ),
                                )
                            }
                        },
                    )

                    if (selectedProxyMode != ProxyMode.DIRECT) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PrismFilledTextField(
                                value = proxyHost,
                                onValueChange = { proxyHost = it },
                                placeholder = "127.0.0.1",
                                textStyle = PrismTypography.codeFootnote,
                                modifier = Modifier.weight(1f),
                            )
                            PrismFilledTextField(
                                value = proxyPortText,
                                onValueChange = { proxyPortText = it.filter { ch -> ch.isDigit() }.take(5) },
                                placeholder = "7890",
                                textStyle = PrismTypography.codeFootnote,
                                modifier = Modifier.width(92.dp),
                            )
                        }

                        if (proxyHost.isNotBlank() && !isHostValid) {
                            Text(
                                text = "仅填 IP 或域名（不含协议/端口）",
                                style = PrismTypography.caption1,
                                color = scheme.error,
                            )
                        }

                        val isCurrentSaved = settings.proxyConfig.isActive &&
                            settings.proxyConfig.mode == selectedProxyMode &&
                            settings.proxyConfig.host == proxyHost.trim() &&
                            settings.proxyConfig.port == parsedPort
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isCurrentSaved) "已生效" else "修改后点击应用",
                                style = PrismTypography.caption1,
                                color = if (isCurrentSaved) scheme.success else scheme.onSurfaceVariant,
                            )
                            PrismFilledButton(
                                text = "应用",
                                onClick = {
                                    val port = parsedPort ?: return@PrismFilledButton
                                    if (!isHostValid) return@PrismFilledButton
                                    viewModel.setProxyConfig(
                                        ProxyConfig(
                                            mode = selectedProxyMode,
                                            host = proxyHost.trim(),
                                            port = port,
                                            username = if (selectedProxyMode == ProxyMode.HTTP) settings.proxyConfig.username else "",
                                            password = if (selectedProxyMode == ProxyMode.HTTP) settings.proxyConfig.password else "",
                                        ),
                                    )
                                },
                                enabled = canApplyProxy,
                                height = 36.dp,
                            )
                        }
                    }
                }
            }

            PrismGroupedSection(title = "连通性自检") {
                PrismListRow(
                    title = "测试当前 DoH / 代理",
                    subtitle = uiState.connectivityTest.summary.ifBlank { null },
                    trailing = {
                        PrismTonalButton(
                            text = if (uiState.connectivityTest.isTesting) "测试中…" else "测试",
                            onClick = viewModel::testConnectivity,
                            enabled = !uiState.connectivityTest.isTesting,
                            height = 34.dp,
                        )
                    },
                    onClick = { if (!uiState.connectivityTest.isTesting) viewModel.testConnectivity() },
                )
            }

            AdvancedEntryRow(
                title = "进阶网络与请求",
                summary = "回退、绕过、UA、重试",
                modifiedCount = modifiedAdv,
                onClick = onOpenAdvanced,
            )
        }
    }

    if (showResetConfirm) {
        ConfirmActionDialog(
            title = "重置网络基础设置？",
            message = "恢复本页 $modifiedBasic 项为默认。",
            confirmText = "重置",
            onDismiss = { showResetConfirm = false },
            onConfirm = {
                showResetConfirm = false
                viewModel.resetScope(SettingsResetScope.DNS_BASIC)
            },
        )
    }
}
