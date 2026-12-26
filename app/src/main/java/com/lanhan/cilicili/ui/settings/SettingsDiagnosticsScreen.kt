package com.lanhan.cilicili.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.BuildConfig
import com.lanhan.cilicili.domain.diagnostics.DiagnosticLevel
import com.lanhan.cilicili.domain.update.AppUpdateChecker
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.resolveLiquidGlassTier
import com.lanhan.cilicili.ui.theme.PrismTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsDiagnosticsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val context = LocalContext.current
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val glassTier = remember { resolveLiquidGlassTier(Build.VERSION.SDK_INT).name }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val modifiedCount = remember(settings) { SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.DIAGNOSTICS) }
    val advExpanded = SettingsSearchIndex.KEY_DIAG_ADVANCED in uiState.expandedSections

    val envReport = remember(uiState, glassTier) {
        val stats = uiState.nodeStats
        val proxySummary = if (settings.proxyConfig.isActive) "${settings.proxyConfig.mode.name} (已配置)" else "DIRECT"
        buildString {
            appendLine("CiliCili v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("LiquidGlass: enabled=${settings.liquidGlass}, tier=$glassTier")
            appendLine("Network: dns=${settings.dohProvider.name}, fallback=${settings.dohFallbackToSystem}, ipv6=${settings.dohIncludeIpv6}, proxy=$proxySummary")
            appendLine("Engine: concurrency=${settings.maxConcurrency}, timeout=${settings.timeoutSeconds}s, apiRead=${settings.apiReadTimeoutSeconds}s, retry=${settings.retryCount}, maxBody=${settings.maxResponseSizeMb}MB")
            appendLine("Nodes: total=${stats.total}, enabled=${stats.enabled}, healthy=${stats.healthy}, cf=${stats.cfChallenge}, failed=${stats.failed}, api=${stats.selfHostedApi}")
            appendLine("Storage: history=${uiState.historyCount}/${settings.historyLimit}, bookmarks=${uiState.bookmarkCount}, savedTerms=${settings.savedFilterTerms.size}, cfHosts=${uiState.verifiedCfHostCount}")
        }.trim()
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
                        text = "高级与诊断",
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
            PrismGroupedSection(title = "版本与更新") {
                PrismListRow(
                    title = "立即检查更新",
                    trailing = {
                        PrismTonalButton(
                            text = if (uiState.isCheckingUpdate) "检查中…" else "检查",
                            onClick = viewModel::checkForUpdate,
                            enabled = !uiState.isCheckingUpdate,
                            height = 30.dp,
                        )
                    },
                    onClick = { if (!uiState.isCheckingUpdate) viewModel.checkForUpdate() },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "打开 GitHub Releases 发布页",
                    trailing = { DisclosureValue("浏览器") },
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateChecker.GITHUB_RELEASES_PAGE_URL)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    },
                )
            }

            PrismGroupedSection(
                title = "运行环境（已脱敏）",
                trailing = {
                    PrismTonalButton(
                        text = "复制报告",
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("cilicili_diag", envReport))
                            viewModel.emitMessage("已复制环境诊断报告")
                        },
                        height = 28.dp,
                    )
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    InfoRow("版本", "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    InfoRow("系统", "Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT}")
                    InfoRow("玻璃层级", glassTier)
                    InfoRow("节点", "可用 ${uiState.nodeStats.healthy} / 启用 ${uiState.nodeStats.enabled} / 总 ${uiState.nodeStats.total}")
                    InfoRow("缓存", "历史 ${uiState.historyCount} · 收藏 ${uiState.bookmarkCount} · 盾 ${uiState.verifiedCfHostCount}")
                    InfoRow("网络", "${settings.dohProvider.name} · ${if (settings.proxyConfig.isActive) settings.proxyConfig.mode.name else "DIRECT"}")
                }
            }

            CollapsibleAdvancedSection(
                title = "更新通道与诊断日志",
                summary = "测试版更新、日志 (${uiState.diagnosticLogs.size})",
                expanded = advExpanded,
                modifiedCount = modifiedCount,
                onToggle = { viewModel.toggleSectionExpanded(SettingsSearchIndex.KEY_DIAG_ADVANCED) },
            ) {
                PrismListRow(
                    title = "接收测试版更新 (Pre-release)",
                    trailing = {
                        PrismSwitch(
                            checked = settings.includePreReleaseUpdates,
                            onCheckedChange = viewModel::setIncludePreReleaseUpdates,
                        )
                    },
                    onClick = { viewModel.setIncludePreReleaseUpdates(!settings.includePreReleaseUpdates) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "诊断日志 (${uiState.diagnosticLogs.size})",
                        style = PrismTypography.footnoteMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrismTonalButton(
                            text = "复制",
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("cilicili_logs", viewModel.formatDiagnosticLogsText()))
                                viewModel.emitMessage("已复制诊断日志")
                            },
                            enabled = uiState.diagnosticLogs.isNotEmpty(),
                            height = 28.dp,
                        )
                        PrismTonalButton(
                            text = "清空",
                            onClick = viewModel::clearDiagnosticLogs,
                            enabled = uiState.diagnosticLogs.isNotEmpty(),
                            height = 28.dp,
                            contentColor = scheme.destructive,
                        )
                    }
                }
                if (uiState.diagnosticLogs.isEmpty()) {
                    Text(
                        text = "暂无日志（内存脱敏）",
                        style = PrismTypography.footnote,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                    ) {
                        itemsIndexed(uiState.diagnosticLogs) { idx, entry ->
                            if (idx > 0) PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                            val levelColor = when (entry.level) {
                                DiagnosticLevel.INFO -> scheme.onSurfaceVariant
                                DiagnosticLevel.WARN -> scheme.warning
                                DiagnosticLevel.ERROR -> scheme.error
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "${timeFmt.format(Date(entry.timestampMs))} · ${entry.level.label} · ${entry.category}",
                                    style = PrismTypography.caption2,
                                    color = levelColor,
                                )
                                Text(
                                    text = entry.message,
                                    style = PrismTypography.codeFootnote,
                                    color = scheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showResetConfirm) {
        ConfirmActionDialog(
            title = "重置更新通道设置？",
            message = "恢复本页为默认。",
            confirmText = "重置",
            onDismiss = { showResetConfirm = false },
            onConfirm = {
                showResetConfirm = false
                viewModel.resetScope(SettingsResetScope.DIAGNOSTICS)
            },
        )
    }

    uiState.latestRelease?.let { release ->
        ReleaseUpdateDialog(
            release = release,
            onDismiss = viewModel::dismissUpdateDialog,
            onDownload = { target ->
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target.downloadUrl)).apply {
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
private fun InfoRow(label: String, value: String) {
    val scheme = PrismTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = PrismTypography.footnote, color = scheme.onSurfaceVariant)
        Text(text = value, style = PrismTypography.codeFootnote, color = scheme.onSurface)
    }
}
