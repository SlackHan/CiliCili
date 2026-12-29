package com.lanhan.cilicili.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.SettingsBackupCodec
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGlyphBadge
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismSegmentedControl
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsPrivacyScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scheme = PrismTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var showCfSheet by remember { mutableStateOf(false) }
    var showExportBackupOptions by remember { mutableStateOf(false) }
    var pendingBackupIncludeSecrets by remember { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }
    var showClearBookmarksConfirm by remember { mutableStateOf(false) }
    var showResetPageConfirm by remember { mutableStateOf(false) }
    var showResetAllConfirm by remember { mutableStateOf(false) }

    val modifiedAll = remember(settings) { SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.PRIVACY_ALL) }
    val modifiedAdv = remember(settings) { SettingsResetSpecs.modifiedCount(settings, SettingsResetScope.PRIVACY_ADVANCED) }
    val advExpanded = SettingsSearchIndex.KEY_PRIVACY_ADVANCED in uiState.expandedSections

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val payload = viewModel.buildSettingsBackupJson(pendingBackupIncludeSecrets)
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(payload) }
                    true
                }.getOrDefault(false)
            }
            viewModel.emitMessage(if (ok) "已保存配置备份文件" else "保存备份失败")
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
            }
            if (content.isNullOrBlank()) viewModel.emitMessage("无法读取所选备份文件")
            else viewModel.importSettingsBackupJson(content)
        }
    }

    val importBookmarksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
            }
            if (content.isNullOrBlank()) viewModel.emitMessage("无法读取所选收藏文件")
            else viewModel.importBookmarksJson(content)
        }
    }

    val exportBookmarksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val payload = SettingsBackupCodec.encodeBookmarksJson(uiState.bookmarks)
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(payload) }
                    true
                }.getOrDefault(false)
            }
            viewModel.emitMessage(if (ok) "已保存收藏夹 JSON" else "保存收藏夹失败")
        }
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
                        text = "数据与隐私",
                        style = PrismTypography.title2,
                        color = scheme.onSurface,
                    )
                },
                actions = {
                    SettingsResetTopBarButton(
                        modifiedCount = modifiedAll,
                        onClick = { showResetPageConfirm = true },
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
            PrismGroupedSection(title = "隐私保护") {
                PrismListRow(
                    title = "无痕模式",
                    subtitle = "不存历史，切换隐蔽色",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Incognito) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.incognitoMode,
                            onCheckedChange = viewModel::setIncognitoMode,
                        )
                    },
                    onClick = { viewModel.setIncognitoMode(!settings.incognitoMode) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "安全模式",
                    subtitle = "过滤成人分类与标题特征",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Shield) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.nsfwSafeMode,
                            onCheckedChange = viewModel::setNsfwSafeMode,
                        )
                    },
                    onClick = { viewModel.setNsfwSafeMode(!settings.nsfwSafeMode) },
                )
            }

            PrismGroupedSection(title = "搜索历史") {
                PrismListRow(
                    title = "记录搜索历史",
                    trailing = {
                        PrismSwitch(
                            checked = settings.historyEnabled,
                            onCheckedChange = viewModel::setHistoryEnabled,
                        )
                    },
                    onClick = { viewModel.setHistoryEnabled(!settings.historyEnabled) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("历史保留上限", style = PrismTypography.bodyMedium, color = scheme.onSurface)
                        InlineDefaultResetChip(
                            defaultText = "${AppSettings.DEFAULT_HISTORY_LIMIT}",
                            visible = settings.historyLimit != AppSettings.DEFAULT_HISTORY_LIMIT,
                            onReset = { viewModel.setHistoryLimit(AppSettings.DEFAULT_HISTORY_LIMIT) },
                        )
                    }
                    PrismSegmentedControl(
                        options = AppSettings.HISTORY_LIMIT_PRESETS.map { it to "$it" },
                        selected = settings.historyLimit,
                        onSelect = viewModel::setHistoryLimit,
                    )
                }
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "清空搜索历史",
                    titleColor = if (uiState.historyCount > 0) scheme.destructive else scheme.onSurfaceVariant,
                    trailing = {
                        Text(
                            text = "${uiState.historyCount} 条",
                            style = PrismTypography.tabularSubheadline,
                            color = scheme.onSurfaceVariant,
                        )
                    },
                    enabled = uiState.historyCount > 0,
                    onClick = { showClearHistoryConfirm = true },
                )
            }

            PrismGroupedSection(title = "收藏夹与会话") {
                PrismListRow(
                    title = "导出收藏 (${uiState.bookmarkCount})",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrismTonalButton(
                                text = "复制磁力",
                                onClick = {
                                    val txt = viewModel.formatPrivacyBookmarkMagnets(uiState.bookmarks)
                                    if (txt.isBlank()) {
                                        viewModel.emitMessage("没有可直接导出的磁力链接")
                                    } else {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("cilicili_magnets", txt))
                                        viewModel.emitMessage("已复制全部已解析磁力链")
                                    }
                                },
                                enabled = uiState.bookmarkCount > 0,
                                height = 30.dp,
                            )
                            PrismTonalButton(
                                text = "保存 JSON",
                                onClick = { exportBookmarksLauncher.launch("cilicili_bookmarks.json") },
                                enabled = uiState.bookmarkCount > 0,
                                height = 30.dp,
                            )
                        }
                    },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "导入收藏 JSON",
                    subtitle = "按 InfoHash 去重合并",
                    trailing = { DisclosureValue("选择文件") },
                    onClick = { importBookmarksLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "清空收藏夹",
                    titleColor = if (uiState.bookmarkCount > 0) scheme.destructive else scheme.onSurfaceVariant,
                    enabled = uiState.bookmarkCount > 0,
                    onClick = { showClearBookmarksConfirm = true },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "过盾 Cookie 缓存",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Key) },
                    trailing = { DisclosureValue("${uiState.verifiedCfHostCount} 个") },
                    onClick = { showCfSheet = true },
                )
            }

            PrismGroupedSection(title = "配置备份与恢复") {
                PrismListRow(
                    title = "导出设置备份",
                    subtitle = "默认不含代理密码",
                    onClick = { showExportBackupOptions = true },
                    trailing = { DisclosureValue("JSON") },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "导入设置备份",
                    onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    trailing = { DisclosureValue("选择文件") },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "恢复全部默认设置",
                    subtitle = "保留收藏与节点规则",
                    titleColor = scheme.destructive,
                    onClick = { showResetAllConfirm = true },
                )
            }

            CollapsibleAdvancedSection(
                title = "进阶隐私与网页缓存",
                summary = "防截屏、WebView 缓存",
                expanded = advExpanded,
                modifiedCount = modifiedAdv,
                onToggle = { viewModel.toggleSectionExpanded(SettingsSearchIndex.KEY_PRIVACY_ADVANCED) },
            ) {
                PrismListRow(
                    title = "防截屏与隐藏最近任务",
                    subtitle = "FLAG_SECURE",
                    leading = { PrismGlyphBadge(icon = CiliIcons.Shield) },
                    trailing = {
                        PrismSwitch(
                            checked = settings.secureScreen,
                            onCheckedChange = viewModel::setSecureScreen,
                        )
                    },
                    onClick = { viewModel.setSecureScreen(!settings.secureScreen) },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "仅无痕模式时防截屏",
                    enabled = !settings.secureScreen,
                    trailing = {
                        PrismSwitch(
                            checked = settings.autoSecureInIncognito,
                            enabled = !settings.secureScreen,
                            onCheckedChange = viewModel::setAutoSecureInIncognito,
                        )
                    },
                    onClick = if (!settings.secureScreen) {
                        { viewModel.setAutoSecureInIncognito(!settings.autoSecureInIncognito) }
                    } else {
                        null
                    },
                )
                PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                PrismListRow(
                    title = "清除 WebView 缓存",
                    subtitle = "Cookies 与网页存储",
                    onClick = {
                        runCatching {
                            val cm = CookieManager.getInstance()
                            cm.removeAllCookies(null)
                            cm.flush()
                            WebStorage.getInstance().deleteAllData()
                        }
                        viewModel.emitMessage("已清除 WebView 网页缓存与 Cookies")
                    },
                    trailing = { DisclosureValue("清理") },
                )
            }
        }
    }

    if (showCfSheet) {
        CfSessionsSheet(
            hosts = uiState.verifiedCfHosts,
            onRemoveHost = viewModel::clearCfSessionHost,
            onClearAll = viewModel::clearCfSessions,
            onDismiss = { showCfSheet = false },
        )
    }
    if (showExportBackupOptions) {
        ExportBackupOptionsDialog(
            onDismiss = { showExportBackupOptions = false },
            onConfirm = { includeSecrets ->
                showExportBackupOptions = false
                pendingBackupIncludeSecrets = includeSecrets
                exportBackupLauncher.launch("cilicili_settings_backup.json")
            },
        )
    }
    if (showClearHistoryConfirm) {
        ConfirmActionDialog(
            title = "清空搜索历史？",
            message = "将删除全部 ${uiState.historyCount} 条本地搜索记录。",
            confirmText = "清空",
            onDismiss = { showClearHistoryConfirm = false },
            onConfirm = {
                showClearHistoryConfirm = false
                viewModel.clearSearchHistory()
            },
        )
    }
    if (showClearBookmarksConfirm) {
        ConfirmActionDialog(
            title = "清空收藏夹？",
            message = "将移除全部 ${uiState.bookmarkCount} 条本地收藏。",
            confirmText = "清空",
            onDismiss = { showClearBookmarksConfirm = false },
            onConfirm = {
                showClearBookmarksConfirm = false
                viewModel.clearBookmarks()
            },
        )
    }
    if (showResetPageConfirm) {
        ConfirmActionDialog(
            title = "重置隐私设置？",
            message = "恢复本页 $modifiedAll 项为默认（不删记录）。",
            confirmText = "重置",
            onDismiss = { showResetPageConfirm = false },
            onConfirm = {
                showResetPageConfirm = false
                viewModel.resetScope(SettingsResetScope.PRIVACY_ALL)
            },
        )
    }
    if (showResetAllConfirm) {
        ConfirmActionDialog(
            title = "恢复全部默认设置？",
            message = "重置全部应用设置（保留收藏与节点规则）。",
            confirmText = "全部重置",
            onDismiss = { showResetAllConfirm = false },
            onConfirm = {
                showResetAllConfirm = false
                viewModel.resetAllSettings()
            },
        )
    }
}
