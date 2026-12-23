package com.lanhan.cilicili.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyMode
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.GlyphTone
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PresetSeedColors
import com.lanhan.cilicili.ui.prism.PrismAlertDialog
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismFilledTextField
import com.lanhan.cilicili.ui.prism.PrismGlyphBadge
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSegmentedControl
import com.lanhan.cilicili.ui.prism.PrismSelectionBadge
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSlider
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.parseHexColor
import com.lanhan.cilicili.ui.prism.toHexRgbString
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
fun SettingsAppearanceScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    var showHexDialog by remember { mutableStateOf(false) }
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.pageBackground),
    ) {
        PrismTopBar(
            navigationIcon = {
                PrismIconButton(
                    icon = CiliIcons.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                    size = 38.dp,
                )
            },
            title = {
                Text(
                    text = "外观",
                    style = PrismTypography.title2,
                    color = scheme.onSurface,
                )
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 28.dp + bottomInset),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            PrismGroupedSection {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrismSegmentedControl(
                        options = ThemeMode.entries.map { it to it.label },
                        selected = settings.themeMode,
                        onSelect = viewModel::setThemeMode,
                    )
                    PrismSegmentedControl(
                        options = ColorStyle.entries.map { it to it.label },
                        selected = settings.colorStyle,
                        onSelect = viewModel::setColorStyle,
                    )
                }
            }

            PrismGroupedSection(title = "主色") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PrismGlyphBadge(icon = CiliIcons.Palette, tone = GlyphTone.Connection)
                            Text(
                                text = "主题主色",
                                style = PrismTypography.bodyMedium,
                                color = scheme.onSurface,
                            )
                        }
                        Text(
                            text = if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                "跟随壁纸"
                            } else {
                                PresetSeedColors.firstOrNull { it.argb == settings.seedColorArgb }?.name
                                    ?: settings.seedColorArgb.toHexRgbString()
                            },
                            style = PrismTypography.tabularFootnote,
                            color = scheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val isCustom = PresetSeedColors.none { it.argb == settings.seedColorArgb } && !settings.dynamicColor
                        PresetSeedColors.forEach { preset ->
                            val selected = !settings.dynamicColor && settings.seedColorArgb == preset.argb
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(preset.color)
                                    .clickable {
                                        if (settings.dynamicColor) {
                                            viewModel.setDynamicColor(false)
                                        }
                                        viewModel.setSeedColorArgb(preset.argb)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                PrismSelectionBadge(
                                    selected = selected,
                                    size = 20.dp,
                                    badgeColor = Color.White.copy(alpha = 0.92f),
                                    checkColor = preset.color,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isCustom) Color(settings.seedColorArgb)
                                    else LocalSurfaceLevel.current.next.colorOf(scheme),
                                )
                                .clickable { showHexDialog = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isCustom) {
                                PrismSelectionBadge(
                                    selected = true,
                                    size = 20.dp,
                                    badgeColor = Color.White.copy(alpha = 0.92f),
                                    checkColor = Color(settings.seedColorArgb),
                                )
                            } else {
                                Icon(
                                    imageVector = CiliIcons.Plus,
                                    contentDescription = "自定义主题色",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            PrismGroupedSection {
                PrismListRow(
                    title = "液态玻璃",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Sparkle, tone = GlyphTone.Settings) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.liquidGlass,
                            onCheckedChange = viewModel::setLiquidGlass,
                        )
                    },
                    onClick = { viewModel.setLiquidGlass(!settings.liquidGlass) },
                )

                PrismDivider(insetStart = 58.dp, insetEnd = 16.dp)

                PrismListRow(
                    title = "纯黑模式",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Moon, tone = GlyphTone.System) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.pureBlack,
                            onCheckedChange = viewModel::setPureBlack,
                        )
                    },
                    onClick = { viewModel.setPureBlack(!settings.pureBlack) },
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PrismDivider(insetStart = 58.dp, insetEnd = 16.dp)
                    PrismListRow(
                        title = "壁纸取色",
                        leading = { PrismGlyphBadge(icon = CiliIcons.Globe, tone = GlyphTone.Data) },
                        trailing = {
                            PrismSwitch(
                                checked = settings.dynamicColor,
                                onCheckedChange = viewModel::setDynamicColor,
                            )
                        },
                        onClick = { viewModel.setDynamicColor(!settings.dynamicColor) },
                    )
                }
            }
        }
    }

    if (showHexDialog) {
        CustomSeedColorDialog(
            initialArgb = settings.seedColorArgb,
            onDismiss = { showHexDialog = false },
            onConfirm = { newArgb ->
                showHexDialog = false
                viewModel.setDynamicColor(false)
                viewModel.setSeedColorArgb(newArgb)
            },
        )
    }
}

@Composable
fun SettingsDnsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var selectedProxyMode by remember(settings.proxyConfig.mode) { mutableStateOf(settings.proxyConfig.mode) }
    var proxyHost by remember(settings.proxyConfig.host) { mutableStateOf(settings.proxyConfig.host) }
    var proxyPortText by remember(settings.proxyConfig.port) { mutableStateOf(settings.proxyConfig.port.toString()) }

    val parsedPort = proxyPortText.trim().toIntOrNull()?.takeIf { it in 1..65535 }
    val isHostValid = ProxyConfig.isValidHost(proxyHost)
    val canApplyProxy = selectedProxyMode == ProxyMode.DIRECT || (isHostValid && parsedPort != null)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.pageBackground),
    ) {
        PrismTopBar(
            navigationIcon = {
                PrismIconButton(
                    icon = CiliIcons.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                    size = 38.dp,
                )
            },
            title = {
                Text(
                    text = "网络与 DNS",
                    style = PrismTypography.title2,
                    color = scheme.onSurface,
                )
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 28.dp + bottomInset),
            verticalArrangement = Arrangement.spacedBy(22.dp),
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
                    }
                    val subtitle = provider.bootstrapIps.firstOrNull()
                    PrismListRow(
                        title = title,
                        subtitle = subtitle,
                        trailing = { PrismSelectionCheck(selected = selected) },
                        onClick = { viewModel.setDohProvider(provider) },
                    )
                }
            }

            if (settings.dohProvider != DohProvider.SYSTEM) {
                Text(
                    text = "若 DoH 解析失败，将自动回退系统 DNS 以保证检索可用。",
                    style = PrismTypography.caption1,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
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
                                text = "主机格式无效，请填写纯 IP 或域名（不含 http:// 或端口）",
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
                                text = if (isCurrentSaved) "已生效 · 局域网/Tailscale 直连" else "局域网与 Tailscale 自动直连",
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
        }
    }
}

@Composable
fun SettingsEngineScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.pageBackground),
    ) {
        PrismTopBar(
            navigationIcon = {
                PrismIconButton(
                    icon = CiliIcons.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                    size = 38.dp,
                )
            },
            title = {
                Text(
                    text = "检索",
                    style = PrismTypography.title2,
                    color = scheme.onSurface,
                )
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 28.dp + bottomInset),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            PrismGroupedSection {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    PrismSlider(
                        label = "并发数",
                        valueText = "${settings.maxConcurrency}",
                        value = settings.maxConcurrency,
                        valueRange = 2..12,
                        onValueChange = viewModel::setMaxConcurrency,
                    )
                    PrismSlider(
                        label = "超时",
                        valueText = "${settings.timeoutSeconds}s",
                        value = settings.timeoutSeconds,
                        valueRange = 5..30,
                        onValueChange = viewModel::setTimeoutSeconds,
                    )
                }
            }

            PrismGroupedSection(title = "点击行为") {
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
            }

            PrismGroupedSection(title = "磁力增强") {
                PrismListRow(
                    title = "自动附加公共 Tracker",
                    subtitle = "仅适用于公开源，私有站 (PT) 请关闭",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Bolt, tone = GlyphTone.Data) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.appendPublicTrackers,
                            onCheckedChange = viewModel::setAppendPublicTrackers,
                        )
                    },
                    onClick = { viewModel.setAppendPublicTrackers(!settings.appendPublicTrackers) },
                )
            }
        }
    }
}

@Composable
private fun CustomSeedColorDialog(
    initialArgb: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val scheme = PrismTheme.colors
    var hexText by remember(initialArgb) { mutableStateOf(initialArgb.toHexRgbString()) }
    val parsedColor = parseHexColor(hexText)

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "自定义主色",
        content = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(PrismShape.md)
                        .background(parsedColor?.let { Color(it) } ?: scheme.surfaceContainerHighest),
                )
                PrismFilledTextField(
                    value = hexText,
                    onValueChange = { hexText = it.take(9) },
                    placeholder = "#007AFF",
                    textStyle = PrismTypography.codeFootnote,
                    modifier = Modifier.weight(1f),
                )
            }
            if (hexText.isNotBlank() && parsedColor == null) {
                Text(
                    text = "色值格式无效，请输入 #RRGGBB。",
                    style = PrismTypography.caption1,
                    color = scheme.error,
                )
            }
        },
        confirmText = "应用",
        confirmEnabled = parsedColor != null,
        onConfirm = { parsedColor?.let(onConfirm) },
    )
}
