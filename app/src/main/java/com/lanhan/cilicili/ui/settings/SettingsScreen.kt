package com.lanhan.cilicili.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.BuildConfig
import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.domain.update.ReleaseInfo
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PresetSeedColors
import com.lanhan.cilicili.ui.prism.PrismAlertDialog
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFilledTextField
import com.lanhan.cilicili.ui.prism.PrismGlyphBadge
import com.lanhan.cilicili.ui.prism.darkGlassTint
import com.lanhan.cilicili.ui.prism.dockPlatterColor
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSegmentedControl
import com.lanhan.cilicili.ui.prism.PrismSelectionBadge
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSlider
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.SurfaceLevel
import com.lanhan.cilicili.ui.prism.parseHexColor
import com.lanhan.cilicili.ui.prism.toHexRgbString
import com.lanhan.cilicili.ui.theme.PrismTheme

object SettingsRoutes {
    const val APPEARANCE = "settings/appearance"
    const val DNS = "settings/dns"
    const val ENGINE = "settings/engine"
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenAppearance: () -> Unit,
    onOpenDns: () -> Unit,
    onOpenEngine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockClearance = 104.dp + bottomInset

    val dnsShortLabel = when (settings.dohProvider) {
        DohProvider.SYSTEM -> "系统默认"
        DohProvider.ALIDNS -> "AliDNS"
        DohProvider.CLOUDFLARE -> "Cloudflare"
        DohProvider.QUAD9 -> "Quad9"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.pageBackground),
    ) {
        PrismTopBar(
            title = {
                Text(
                    text = "设置",
                    style = PrismTypography.title1,
                    color = scheme.onSurface,
                )
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 4.dp, bottom = dockClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Section 1: Two-level sub-page entries
            PrismGroupedSection {
                PrismListRow(
                    title = "外观",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Palette) },
                    trailing = {
                        DisclosureValue(
                            value = "${settings.colorStyle.label} · ${settings.themeMode.label}",
                            accentDotColor = scheme.primary,
                        )
                    },
                    onClick = onOpenAppearance,
                    minHeight = 46.dp,
                    verticalPadding = 9.dp,
                )

                PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)

                PrismListRow(
                    title = "DNS",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Globe) },
                    trailing = { DisclosureValue(dnsShortLabel) },
                    onClick = onOpenDns,
                    minHeight = 46.dp,
                    verticalPadding = 9.dp,
                )

                PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)

                PrismListRow(
                    title = "检索",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Bolt) },
                    trailing = {
                        DisclosureValue("${settings.maxConcurrency}并发 · ${settings.timeoutSeconds}s")
                    },
                    onClick = onOpenEngine,
                    minHeight = 46.dp,
                    verticalPadding = 9.dp,
                )
            }

            // Section 2: Privacy & Cache
            PrismGroupedSection(title = "隐私") {
                PrismListRow(
                    title = "无痕模式",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Incognito) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.incognitoMode,
                            onCheckedChange = viewModel::setIncognitoMode,
                        )
                    },
                    onClick = { viewModel.setIncognitoMode(!settings.incognitoMode) },
                    minHeight = 46.dp,
                    verticalPadding = 8.dp,
                )

                PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)

                PrismListRow(
                    title = "过盾缓存",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Key) },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "${uiState.verifiedCfHostCount} 个",
                                style = PrismTypography.tabularSubheadline,
                                color = scheme.onSurfaceVariant,
                            )
                            PrismTonalButton(
                                text = "清除",
                                onClick = viewModel::clearCfSessions,
                                enabled = uiState.verifiedCfHostCount > 0,
                                height = 30.dp,
                            )
                        }
                    },
                    minHeight = 46.dp,
                    verticalPadding = 8.dp,
                )

                PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)

                PrismListRow(
                    title = "搜索历史",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Trash) },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "${uiState.historyCount} 条",
                                style = PrismTypography.tabularSubheadline,
                                color = scheme.onSurfaceVariant,
                            )
                            PrismTonalButton(
                                text = "清空",
                                onClick = viewModel::clearSearchHistory,
                                enabled = uiState.historyCount > 0,
                                height = 30.dp,
                                contentColor = if (uiState.historyCount > 0) scheme.destructive else scheme.onSurfaceVariant,
                            )
                        }
                    },
                    minHeight = 46.dp,
                    verticalPadding = 8.dp,
                )
            }

            // Section 3: About & Updates
            PrismGroupedSection(title = "关于") {
                PrismListRow(
                    title = "CiliCili v${BuildConfig.VERSION_NAME}",
                    subtitle = "Build ${BuildConfig.VERSION_CODE}",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Info) },
                    trailing = {
                        Crossfade(
                            targetState = uiState.isCheckingUpdate,
                            animationSpec = tween(160),
                            label = "updateSpinner",
                        ) { checking ->
                            if (checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = scheme.primary,
                                )
                            } else {
                                PrismTonalButton(
                                    text = "检查更新",
                                    onClick = viewModel::checkForUpdate,
                                    height = 32.dp,
                                )
                            }
                        }
                    },
                    onClick = { if (!uiState.isCheckingUpdate) viewModel.checkForUpdate() },
                    minHeight = 48.dp,
                    verticalPadding = 9.dp,
                )
            }
        }
    }

    uiState.latestRelease?.let { release ->
        ReleaseUpdateDialog(
            release = release,
            onDismiss = viewModel::dismissUpdateDialog,
            onDownload = { targetRelease ->
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetRelease.downloadUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
                viewModel.dismissUpdateDialog()
            },
        )
    }
}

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
            AppearanceLivePreviewCard(
                liquidGlass = settings.liquidGlass,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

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
                            PrismGlyphBadge(icon = CiliIcons.Palette)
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
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val isCustom = PresetSeedColors.none { it.argb == settings.seedColorArgb } && !settings.dynamicColor
                        PresetSeedColors.forEach { preset ->
                            val selected = !settings.dynamicColor && settings.seedColorArgb == preset.argb
                            val swatchScale by animateFloatAsState(
                                targetValue = if (selected) 1.05f else 1f,
                                animationSpec = spring(dampingRatio = 0.60f, stiffness = 460f),
                                label = "swatchScale",
                            )
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .scale(swatchScale)
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.dp, preset.color.copy(alpha = 0.55f), CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .padding(2.5.dp)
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
                                    size = 18.dp,
                                    badgeColor = Color.White.copy(alpha = 0.94f),
                                    checkColor = preset.color,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .then(
                                    if (isCustom) {
                                        Modifier.border(2.dp, Color(settings.seedColorArgb).copy(alpha = 0.55f), CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(2.5.dp)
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
                                    size = 18.dp,
                                    badgeColor = Color.White.copy(alpha = 0.94f),
                                    checkColor = Color(settings.seedColorArgb),
                                )
                            } else {
                                Icon(
                                    imageVector = CiliIcons.Plus,
                                    contentDescription = "自定义主题色",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }

            PrismGroupedSection {
                PrismListRow(
                    title = "液态玻璃",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Sparkle) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.liquidGlass,
                            onCheckedChange = viewModel::setLiquidGlass,
                        )
                    },
                    onClick = { viewModel.setLiquidGlass(!settings.liquidGlass) },
                )

                PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)

                PrismListRow(
                    title = "纯黑模式",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Moon) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.pureBlack,
                            onCheckedChange = viewModel::setPureBlack,
                        )
                    },
                    onClick = { viewModel.setPureBlack(!settings.pureBlack) },
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)
                    PrismListRow(
                        title = "壁纸取色",
                        leading = { PrismGlyphBadge(icon = CiliIcons.Globe) },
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
                    text = "DNS",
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
        ) {
            PrismGroupedSection {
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
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PrismSlider(
                        label = "并发数",
                        valueText = "${settings.maxConcurrency}",
                        value = settings.maxConcurrency,
                        valueRange = 2..12,
                        onValueChange = viewModel::setMaxConcurrency,
                    )
                    PrismDivider()
                    PrismSlider(
                        label = "超时",
                        valueText = "${settings.timeoutSeconds}s",
                        value = settings.timeoutSeconds,
                        valueRange = 5..30,
                        onValueChange = viewModel::setTimeoutSeconds,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "点击行为",
                    style = PrismTypography.sectionHeader,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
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
    }
}

@Composable
private fun AppearanceLivePreviewCard(
    liquidGlass: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    // Clear contrast against Page background in both light mode and OLED pure black dark mode.
    val stageColor = if (scheme.isDark) {
        SurfaceLevel.Card.colorOf(scheme)
    } else {
        SurfaceLevel.Inset.colorOf(scheme).copy(alpha = 0.65f)
    }
    val miniCardColor = if (scheme.isDark) {
        SurfaceLevel.Block.colorOf(scheme)
    } else {
        SurfaceLevel.Card.colorOf(scheme)
    }
    val insetColor = SurfaceLevel.Inset.colorOf(scheme)
    val miniDockBg = if (liquidGlass) {
        if (scheme.isDark) darkGlassTint(scheme).copy(alpha = 0.48f) else Color(0x93F4F4F4)
    } else {
        SurfaceLevel.floatingOf(scheme).colorOf(scheme)
    }
    val miniPlatterBg = if (liquidGlass) {
        dockPlatterColor(scheme)
    } else {
        SurfaceLevel.floatingOf(scheme).next.colorOf(scheme)
    }

    PrismCard(
        modifier = modifier.fillMaxWidth(),
        shape = PrismShape.xxl,
        colorOverride = stageColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PrismCard(
                modifier = Modifier.fillMaxWidth(),
                shape = PrismShape.xl,
                colorOverride = miniCardColor,
                shadowElevation = 4.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(scheme.success),
                            )
                            Box(
                                modifier = Modifier
                                    .width(92.dp)
                                    .height(9.dp)
                                    .clip(PrismShape.full)
                                    .background(scheme.onSurface.copy(alpha = 0.80f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .height(20.dp)
                                .width(44.dp)
                                .clip(PrismShape.full)
                                .background(scheme.primary),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .width(46.dp)
                                .height(11.dp)
                                .clip(PrismShape.full)
                                .background(scheme.primary.copy(alpha = if (scheme.isDark) 0.22f else 0.14f)),
                        )
                        Box(
                            modifier = Modifier
                                .width(58.dp)
                                .height(11.dp)
                                .clip(PrismShape.full)
                                .background(insetColor),
                        )
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(11.dp)
                                .clip(PrismShape.full)
                                .background(insetColor),
                        )
                    }
                }
            }

            Box(contentAlignment = Alignment.Center) {
                Row(
                    modifier = Modifier
                        .width(146.dp)
                        .height(34.dp)
                        .clip(PrismShape.full)
                        .background(miniDockBg)
                        .then(
                            if (liquidGlass) {
                                Modifier.border(
                                    0.65.dp,
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        0.0f to Color.White.copy(alpha = if (scheme.isDark) 0.16f else 0.54f),
                                        0.24f to Color.Transparent,
                                        0.76f to Color.Transparent,
                                        1.0f to Color.White.copy(alpha = if (scheme.isDark) 0.14f else 0.42f),
                                    ),
                                    PrismShape.full,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(30.dp)
                            .clip(PrismShape.full)
                            .background(miniPlatterBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 16.dp, height = 5.dp)
                                .clip(PrismShape.full)
                                .background(scheme.primary),
                        )
                    }
                    repeat(2) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 12.dp, height = 5.dp)
                                    .clip(PrismShape.full)
                                    .background(scheme.onSurfaceVariant.copy(alpha = 0.50f)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisclosureValue(
    value: String,
    accentDotColor: Color? = null,
) {
    val scheme = PrismTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (accentDotColor != null) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(accentDotColor),
            )
        }
        Text(
            text = value,
            style = PrismTypography.tabularSubheadline,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            imageVector = CiliIcons.ChevronRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(16.dp),
        )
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

@Composable
private fun ReleaseUpdateDialog(
    release: ReleaseInfo,
    onDismiss: () -> Unit,
    onDownload: (ReleaseInfo) -> Unit,
) {
    val scheme = PrismTheme.colors
    val subtitle = buildString {
        append("当前 v${BuildConfig.VERSION_NAME} → 最新 ${release.tagName}")
        if (release.publishedAt.length >= 10) {
            append(" · ${release.publishedAt.take(10)}")
        }
    }

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "发现新版本 v${release.versionName}",
        message = subtitle,
        content = {
            if (release.title.isNotBlank() && release.title != release.tagName) {
                Text(
                    text = release.title,
                    style = PrismTypography.calloutMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PrismCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 84.dp, max = 240.dp),
                shape = PrismShape.md,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    Text(
                        text = release.changelog,
                        style = PrismTypography.footnote,
                        color = scheme.onSurface,
                    )
                }
            }
        },
        confirmText = "下载 APK",
        dismissText = "稍后",
        onConfirm = { onDownload(release) },
    )
}
