package com.lanhan.cilicili.ui.settings

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PresetSeedColors
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGlyphBadge
import com.lanhan.cilicili.ui.prism.darkGlassTint
import com.lanhan.cilicili.ui.prism.dockPlatterColor
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSegmentedControl
import com.lanhan.cilicili.ui.prism.PrismSelectionBadge
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.SurfaceLevel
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
    var showResetConfirm by remember { mutableStateOf(false) }
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val modifiedAll = remember(settings) { SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.APPEARANCE_ALL) }
    val modifiedAdv = remember(settings) { SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.APPEARANCE_ADVANCED) }
    val advExpanded = SettingsSearchIndex.KEY_APPEARANCE_ADVANCED in uiState.expandedSections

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
                        text = "外观",
                        style = PrismTypography.title2,
                        color = scheme.onSurface,
                    )
                },
                actions = {
                    SettingsResetTopBarButton(
                        modifiedCount = modifiedAll,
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

            CollapsibleAdvancedSection(
                title = "进阶排版与触感",
                summary = "字体、触感、排版",
                expanded = advExpanded,
                modifiedCount = modifiedAdv,
                onToggle = { viewModel.toggleSectionExpanded(SettingsSearchIndex.KEY_APPEARANCE_ADVANCED) },
            ) {
                PrismListRow(
                    title = "触感反馈",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Bolt) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.hapticFeedback,
                            onCheckedChange = viewModel::setHapticFeedback,
                        )
                    },
                    onClick = { viewModel.setHapticFeedback(!settings.hapticFeedback) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DefaultablePrismSlider(
                        label = "字体缩放",
                        valueText = "${settings.fontScalePercent}%",
                        value = settings.fontScalePercent,
                        defaultValue = AppSettings.DEFAULT_FONT_SCALE_PERCENT,
                        defaultText = "${AppSettings.DEFAULT_FONT_SCALE_PERCENT}%",
                        valueRange = AppSettings.MIN_FONT_SCALE_PERCENT..AppSettings.MAX_FONT_SCALE_PERCENT,
                        onValueChange = viewModel::setFontScalePercent,
                    )
                    PrismDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "结果标题行数",
                            style = PrismTypography.bodyMedium,
                            color = scheme.onSurface,
                        )
                        InlineDefaultResetChip(
                            defaultText = "${AppSettings.DEFAULT_RESULT_TITLE_MAX_LINES}行",
                            visible = settings.resultTitleMaxLines != AppSettings.DEFAULT_RESULT_TITLE_MAX_LINES,
                            onReset = { viewModel.setResultTitleMaxLines(AppSettings.DEFAULT_RESULT_TITLE_MAX_LINES) },
                        )
                    }
                    PrismSegmentedControl(
                        options = (1..AppSettings.MAX_RESULT_TITLE_LINES).map { it to "${it}行" },
                        selected = settings.resultTitleMaxLines,
                        onSelect = viewModel::setResultTitleMaxLines,
                    )
                }
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "始终显示发布日期",
                    subtitle = "有做种时仍显示",
                    trailing = {
                        PrismSwitch(
                            checked = settings.showResultDateAlways,
                            onCheckedChange = viewModel::setShowResultDateAlways,
                        )
                    },
                    onClick = { viewModel.setShowResultDateAlways(!settings.showResultDateAlways) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "列表显示短 InfoHash",
                    subtitle = "前 8 位哈希",
                    trailing = {
                        PrismSwitch(
                            checked = settings.showResultInfoHash,
                            onCheckedChange = viewModel::setShowResultInfoHash,
                        )
                    },
                    onClick = { viewModel.setShowResultInfoHash(!settings.showResultInfoHash) },
                )
            }
        }
    }

    if (showResetConfirm) {
        ConfirmActionDialog(
            title = "重置外观设置？",
            message = "恢复本页 $modifiedAll 项为默认。",
            confirmText = "重置",
            onDismiss = { showResetConfirm = false },
            onConfirm = {
                showResetConfirm = false
                viewModel.resetScope(SettingsResetScope.APPEARANCE_ALL)
            },
        )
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
        if (scheme.isDark) darkGlassTint(scheme).copy(alpha = 0.44f)
        else Color(0x80F4F4F4)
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
                                    0.85.dp,
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        0.0f to Color.White.copy(
                                            alpha = if (scheme.isDark) 0.28f else 0.78f,
                                        ),
                                        0.26f to Color.Transparent,
                                        0.74f to Color.Transparent,
                                        1.0f to Color.White.copy(
                                            alpha = if (scheme.isDark) 0.22f else 0.62f,
                                        ),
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
