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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.BuildConfig
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.update.ReleaseInfo
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.GlyphTone
import com.lanhan.cilicili.ui.prism.PrismAlertDialog
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismGlyphBadge
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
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
    val networkSummary = if (settings.proxyConfig.isActive) {
        "$dnsShortLabel · ${settings.proxyConfig.mode.label}"
    } else {
        dnsShortLabel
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
                .padding(top = 6.dp, bottom = dockClearance),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // Section 1: Two-level sub-page entries
            PrismGroupedSection {
                PrismListRow(
                    title = "外观",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Palette, tone = GlyphTone.Settings) },
                    trailing = {
                        DisclosureValue("${settings.colorStyle.label} · ${settings.themeMode.label}")
                    },
                    onClick = onOpenAppearance,
                )

                PrismDivider(insetStart = 58.dp, insetEnd = 16.dp)

                PrismListRow(
                    title = "网络与 DNS",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Globe, tone = GlyphTone.Connection) },
                    trailing = { DisclosureValue(networkSummary) },
                    onClick = onOpenDns,
                )

                PrismDivider(insetStart = 58.dp, insetEnd = 16.dp)

                PrismListRow(
                    title = "检索",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Bolt, tone = GlyphTone.Data) },
                    trailing = {
                        DisclosureValue("${settings.maxConcurrency}并发 · ${settings.timeoutSeconds}s")
                    },
                    onClick = onOpenEngine,
                )
            }

            // Section 2: Privacy & Cache
            PrismGroupedSection(title = "隐私") {
                PrismListRow(
                    title = "无痕模式",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Incognito, tone = GlyphTone.Settings) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.incognitoMode,
                            onCheckedChange = viewModel::setIncognitoMode,
                        )
                    },
                    onClick = { viewModel.setIncognitoMode(!settings.incognitoMode) },
                )

                PrismDivider(insetStart = 58.dp, insetEnd = 16.dp)

                PrismListRow(
                    title = "过盾缓存",
                    subtitle = "${uiState.verifiedCfHostCount} 个",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Key, tone = GlyphTone.Connection) },
                    trailing = {
                        PrismTonalButton(
                            text = "清除",
                            onClick = viewModel::clearCfSessions,
                            enabled = uiState.verifiedCfHostCount > 0,
                            height = 34.dp,
                        )
                    },
                )

                PrismDivider(insetStart = 58.dp, insetEnd = 16.dp)

                PrismListRow(
                    title = "搜索历史",
                    subtitle = "${uiState.historyCount} 条",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Trash, tone = GlyphTone.System) },
                    trailing = {
                        PrismTonalButton(
                            text = "清空",
                            onClick = viewModel::clearSearchHistory,
                            enabled = uiState.historyCount > 0,
                            height = 34.dp,
                            contentColor = if (uiState.historyCount > 0) scheme.destructive else scheme.onSurfaceVariant,
                        )
                    },
                )
            }

            // Section 3: About & Updates
            PrismGroupedSection(title = "关于") {
                PrismListRow(
                    title = "CiliCili v${BuildConfig.VERSION_NAME}",
                    subtitle = "Build ${BuildConfig.VERSION_CODE}",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Info, tone = GlyphTone.Data) },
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
                                    height = 34.dp,
                                )
                            }
                        }
                    },
                    onClick = { if (!uiState.isCheckingUpdate) viewModel.checkForUpdate() },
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
private fun DisclosureValue(value: String) {
    val scheme = PrismTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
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
