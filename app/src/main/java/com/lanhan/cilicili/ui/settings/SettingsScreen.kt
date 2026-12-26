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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.BuildConfig
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismEmptyState
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGlyphBadge
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSearchField
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenRoute: (route: String, expandKey: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockClearance = 104.dp + bottomInset

    val searchMatches = remember(searchQuery) { SettingsSearchIndex.search(searchQuery) }
    val dnsShortLabel = when (settings.dohProvider) {
        DohProvider.SYSTEM -> "系统默认"
        DohProvider.ALIDNS -> "AliDNS"
        DohProvider.CLOUDFLARE -> "Cloudflare"
        DohProvider.QUAD9 -> "Quad9"
        DohProvider.CUSTOM -> "自定义"
    }
    val networkSummary = if (settings.proxyConfig.isActive) {
        "$dnsShortLabel · ${settings.proxyConfig.mode.label}"
    } else {
        dnsShortLabel
    }
    val syncIntervalLabel = AppSettings.SYNC_INTERVAL_PRESETS
        .firstOrNull { it.first == settings.subscriptionSyncIntervalHours }
        ?.second ?: "${settings.subscriptionSyncIntervalHours}h"
    val syncSummary = if (settings.autoSyncSubscription) "自动 $syncIntervalLabel" else "手动"
    val privacySummary = "历史 ${uiState.historyCount} · 盾 ${uiState.verifiedCfHostCount}"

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
            PrismSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "搜索设置项",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                height = 40.dp,
                imeAction = ImeAction.Search,
                onImeAction = { focusManager.clearFocus() },
            )

            if (searchQuery.isNotBlank()) {
                if (searchMatches.isEmpty()) {
                    PrismEmptyState(
                        icon = CiliIcons.Search,
                        title = "未找到「${searchQuery.trim()}」",
                        subtitle = "试试：代理、超时、缓存、字体、备份",
                    )
                } else {
                    PrismGroupedSection(title = "匹配项 (${searchMatches.size})") {
                        searchMatches.forEachIndexed { idx, entry ->
                            if (idx > 0) PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                            PrismListRow(
                                title = entry.title,
                                subtitle = entry.pathLabel,
                                trailing = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (entry.isAdvanced) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(PrismShape.full)
                                                    .background(scheme.primary.copy(alpha = if (scheme.isDark) 0.18f else 0.10f))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = "进阶",
                                                    style = PrismTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                                                    color = scheme.primary,
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = CiliIcons.ChevronRight,
                                            contentDescription = null,
                                            tint = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                },
                                onClick = {
                                    focusManager.clearFocus()
                                    onOpenRoute(entry.route, entry.expandSectionKey)
                                },
                                minHeight = 48.dp,
                                verticalPadding = 9.dp,
                            )
                        }
                    }
                }
            } else {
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
                        onClick = { onOpenRoute(SettingsRoutes.APPEARANCE, null) },
                        minHeight = 46.dp,
                        verticalPadding = 9.dp,
                    )
                    PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)
                    PrismListRow(
                        title = "网络与 DNS",
                        leading = { PrismGlyphBadge(icon = CiliIcons.Globe) },
                        trailing = { DisclosureValue(networkSummary) },
                        onClick = { onOpenRoute(SettingsRoutes.DNS, null) },
                        minHeight = 46.dp,
                        verticalPadding = 9.dp,
                    )
                    PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)
                    PrismListRow(
                        title = "检索与行为",
                        leading = { PrismGlyphBadge(icon = CiliIcons.Bolt) },
                        trailing = { DisclosureValue(settings.defaultSortOption.label) },
                        onClick = { onOpenRoute(SettingsRoutes.ENGINE, null) },
                        minHeight = 46.dp,
                        verticalPadding = 9.dp,
                    )
                    PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)
                    PrismListRow(
                        title = "规则与订阅",
                        leading = { PrismGlyphBadge(icon = CiliIcons.Refresh) },
                        trailing = { DisclosureValue(syncSummary) },
                        onClick = { onOpenRoute(SettingsRoutes.SUBSCRIPTION, null) },
                        minHeight = 46.dp,
                        verticalPadding = 9.dp,
                    )
                    PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)
                    PrismListRow(
                        title = "数据与隐私",
                        leading = { PrismGlyphBadge(icon = CiliIcons.Shield) },
                        trailing = { DisclosureValue(privacySummary) },
                        onClick = { onOpenRoute(SettingsRoutes.PRIVACY, null) },
                        minHeight = 46.dp,
                        verticalPadding = 9.dp,
                    )
                }

                PrismGroupedSection {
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
                        title = "节点专业模式",
                        leading = { PrismGlyphBadge(icon = CiliIcons.Nodes) },
                        trailing = {
                            PrismSwitch(
                                checked = settings.proNodeMode,
                                onCheckedChange = viewModel::setProNodeMode,
                            )
                        },
                        onClick = { viewModel.setProNodeMode(!settings.proNodeMode) },
                        minHeight = 46.dp,
                        verticalPadding = 8.dp,
                    )
                }

                PrismGroupedSection(title = "关于") {
                    PrismListRow(
                        title = "高级与诊断",
                        leading = { PrismGlyphBadge(icon = CiliIcons.SpeedTest) },
                        trailing = { DisclosureValue("日志 ${uiState.diagnosticLogs.size}") },
                        onClick = { onOpenRoute(SettingsRoutes.DIAGNOSTICS, null) },
                        minHeight = 46.dp,
                        verticalPadding = 9.dp,
                    )
                    PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)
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
