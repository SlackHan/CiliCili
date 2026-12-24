package com.lanhan.cilicili.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSegmentedControl
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismSlider
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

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
