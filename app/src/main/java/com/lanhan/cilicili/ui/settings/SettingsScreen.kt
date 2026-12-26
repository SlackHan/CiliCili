package com.lanhan.cilicili.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.BuildConfig
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGlyphBadge
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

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
    val networkSummary = if (settings.proxyConfig.isActive) {
        "$dnsShortLabel · ${settings.proxyConfig.mode.label}"
    } else {
        dnsShortLabel
    }

    PrismFloatingHeaderScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            PrismTopBar(
                title = {
                    Text(
                        text = "设置",
                        style = PrismTypography.title1,
                        color = scheme.onSurface,
                    )
                },
            )
        },
    ) { topContentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = topContentPadding + 4.dp, bottom = dockClearance),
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
                    title = "网络与 DNS",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Globe) },
                    trailing = { DisclosureValue(networkSummary) },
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
internal fun DisclosureValue(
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
