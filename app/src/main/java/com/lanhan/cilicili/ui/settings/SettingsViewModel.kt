package com.lanhan.cilicili.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lanhan.cilicili.BuildConfig
import com.lanhan.cilicili.domain.diagnostics.DiagnosticLogEntry
import com.lanhan.cilicili.domain.diagnostics.DiagnosticsLog
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.SavedFilterTermCodec
import com.lanhan.cilicili.domain.model.SettingsBackupCodec
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.domain.port.BookmarkStore
import com.lanhan.cilicili.domain.port.RemoteTextFetcher
import com.lanhan.cilicili.domain.port.SearchHistoryStore
import com.lanhan.cilicili.domain.port.SessionStore
import com.lanhan.cilicili.domain.port.SettingsStore
import com.lanhan.cilicili.domain.port.SiteRuleStore
import com.lanhan.cilicili.domain.subscription.SubscriptionSyncUseCase
import com.lanhan.cilicili.domain.update.AppUpdateChecker
import com.lanhan.cilicili.domain.update.ReleaseInfo
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class SettingsNodeStats(
    val total: Int = 0,
    val enabled: Int = 0,
    val healthy: Int = 0,
    val cfChallenge: Int = 0,
    val failed: Int = 0,
    val selfHostedApi: Int = 0,
)

@Immutable
data class ConnectivityTestState(
    val isTesting: Boolean = false,
    val succeeded: Boolean? = null,
    val summary: String = "",
)

@Immutable
data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val verifiedCfHosts: List<String> = emptyList(),
    val historyCount: Int = 0,
    val bookmarkCount: Int = 0,
    val bookmarks: List<Bookmark> = emptyList(),
    val nodeStats: SettingsNodeStats = SettingsNodeStats(),
    val isCheckingUpdate: Boolean = false,
    val isSyncingSubscription: Boolean = false,
    val connectivityTest: ConnectivityTestState = ConnectivityTestState(),
    val latestRelease: ReleaseInfo? = null,
    val diagnosticLogs: List<DiagnosticLogEntry> = emptyList(),
    val expandedSections: Set<String> = emptySet(),
) {
    val verifiedCfHostCount: Int get() = verifiedCfHosts.size
}

private data class SettingsDataCounts(
    val hosts: List<String>,
    val historyCount: Int,
    val bookmarks: List<Bookmark>,
    val nodeStats: SettingsNodeStats,
)

private data class SettingsTransientState(
    val isCheckingUpdate: Boolean,
    val isSyncingSubscription: Boolean,
    val connectivityTest: ConnectivityTestState,
    val latestRelease: ReleaseInfo?,
    val diagnosticLogs: List<DiagnosticLogEntry>,
)

class SettingsViewModel(
    private val settingsStore: SettingsStore,
    private val sessionStore: SessionStore,
    private val searchHistoryStore: SearchHistoryStore,
    private val updateChecker: AppUpdateChecker,
    private val siteRuleStore: SiteRuleStore? = null,
    private val bookmarkStore: BookmarkStore? = null,
    private val subscriptionSyncUseCase: SubscriptionSyncUseCase? = null,
    private val remoteTextFetcher: RemoteTextFetcher? = null,
    private val diagnosticsLog: DiagnosticsLog? = null,
    private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
    private val publicTrackerRefreshUseCase: com.lanhan.cilicili.domain.tracker.PublicTrackerRefreshUseCase? = null,
) : ViewModel() {

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    private val _isSyncingSubscription = MutableStateFlow(false)
    private val _connectivityTest = MutableStateFlow(ConnectivityTestState())
    private val _latestRelease = MutableStateFlow<ReleaseInfo?>(null)
    private val _expandedSections = MutableStateFlow<Set<String>>(emptySet())
    private var trackerRefreshJob: kotlinx.coroutines.Job? = null

    private val dataCountsFlow = combine(
        sessionStore.verifiedHostsFlow,
        searchHistoryStore.recentKeywordsFlow,
        bookmarkStore?.bookmarksFlow ?: flowOf(emptyList()),
        siteRuleStore?.allRulesFlow ?: flowOf(emptyList()),
    ) { hosts, history, bookmarks, rules ->
        val stats = SettingsNodeStats(
            total = rules.size,
            enabled = rules.count { it.enabled },
            healthy = rules.count { it.healthStatus == SiteHealthStatus.OK },
            cfChallenge = rules.count { it.healthStatus == SiteHealthStatus.CF_CHALLENGE },
            failed = rules.count {
                it.healthStatus == SiteHealthStatus.HTTP_ERROR ||
                    it.healthStatus == SiteHealthStatus.NETWORK_ERROR ||
                    it.healthStatus == SiteHealthStatus.PARSE_ERROR
            },
            selfHostedApi = rules.count { it.sourceType.isSelfHostedApi },
        )
        SettingsDataCounts(
            hosts = hosts.sorted(),
            historyCount = history.size,
            bookmarks = bookmarks,
            nodeStats = stats,
        )
    }

    private val transientFlow = combine(
        _isCheckingUpdate,
        _isSyncingSubscription,
        _connectivityTest,
        _latestRelease,
        diagnosticsLog?.entriesFlow ?: flowOf(emptyList()),
    ) { checking, syncing, connectivity, release, logs ->
        SettingsTransientState(checking, syncing, connectivity, release, logs)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsStore.settingsFlow,
        dataCountsFlow,
        transientFlow,
        _expandedSections,
    ) { settings, counts, transient, expanded ->
        SettingsUiState(
            settings = settings,
            verifiedCfHosts = counts.hosts,
            historyCount = counts.historyCount.coerceAtMost(settings.historyLimit),
            bookmarkCount = counts.bookmarks.size,
            bookmarks = counts.bookmarks,
            nodeStats = counts.nodeStats,
            isCheckingUpdate = transient.isCheckingUpdate,
            isSyncingSubscription = transient.isSyncingSubscription,
            connectivityTest = transient.connectivityTest,
            latestRelease = transient.latestRelease,
            diagnosticLogs = transient.diagnosticLogs,
            expandedSections = expanded,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    fun toggleSectionExpanded(key: String) {
        val current = _expandedSections.value
        _expandedSections.value = if (key in current) current - key else current + key
    }

    fun ensureSectionExpanded(key: String) {
        val current = _expandedSections.value
        if (key !in current) _expandedSections.value = current + key
    }

    fun resetScope(scope: SettingsResetScope) {
        viewModelScope.launch {
            var nextHistoryLimit: Int? = null
            settingsStore.updateSettings { current ->
                val reset = SettingsResetSpecs.reset(current, scope)
                if (reset.historyLimit < current.historyLimit) nextHistoryLimit = reset.historyLimit
                reset
            }
            nextHistoryLimit?.let { searchHistoryStore.trimToLimit(it) }
            _messages.send("已恢复${scope.label}为默认值")
        }
    }

    private fun update(toast: String? = null, transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsStore.updateSettings(transform)
            if (!toast.isNullOrBlank()) _messages.send(toast)
        }
    }

    fun emitMessage(msg: String) {
        viewModelScope.launch { _messages.send(msg) }
    }

    // --- Appearance ---
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsStore.setThemeMode(mode) }
    fun setColorStyle(style: ColorStyle) = viewModelScope.launch { settingsStore.setColorStyle(style) }
    fun setSeedColorArgb(argb: Long) = viewModelScope.launch { settingsStore.setSeedColorArgb(argb) }
    fun setPureBlack(enabled: Boolean) = viewModelScope.launch { settingsStore.setPureBlack(enabled) }
    fun setLiquidGlass(enabled: Boolean) = viewModelScope.launch { settingsStore.setLiquidGlass(enabled) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsStore.setDynamicColor(enabled) }
    fun setFontScalePercent(percent: Int) = update { it.copy(fontScalePercent = percent) }
    fun setHapticFeedback(enabled: Boolean) = update { it.copy(hapticFeedback = enabled) }
    fun setResultTitleMaxLines(lines: Int) = update { it.copy(resultTitleMaxLines = lines) }
    fun setShowResultDateAlways(enabled: Boolean) = update { it.copy(showResultDateAlways = enabled) }
    fun setShowResultInfoHash(enabled: Boolean) = update { it.copy(showResultInfoHash = enabled) }
    fun resetAppearance() = update("已恢复默认外观设置") { s ->
        val d = AppSettings()
        s.copy(
            themeMode = d.themeMode,
            colorStyle = d.colorStyle,
            seedColorArgb = d.seedColorArgb,
            pureBlack = d.pureBlack,
            liquidGlass = d.liquidGlass,
            dynamicColor = d.dynamicColor,
            fontScalePercent = d.fontScalePercent,
            hapticFeedback = d.hapticFeedback,
            resultTitleMaxLines = d.resultTitleMaxLines,
            showResultDateAlways = d.showResultDateAlways,
            showResultInfoHash = d.showResultInfoHash,
        )
    }

    // --- Network & DNS ---
    fun setDohProvider(provider: DohProvider) = viewModelScope.launch { settingsStore.setDohProvider(provider) }
    fun setCustomDoh(url: String) {
        val clean = url.trim()
        if (!DohProvider.isValidCustomUrl(clean)) {
            emitMessage("请输入有效的 https:// DoH 地址")
            return
        }
        update("已启用自定义 DoH") { it.copy(dohProvider = DohProvider.CUSTOM, customDohUrl = clean) }
    }
    fun setDohIncludeIpv6(enabled: Boolean) = update { it.copy(dohIncludeIpv6 = enabled) }
    fun setDohFallbackToSystem(enabled: Boolean) = update { it.copy(dohFallbackToSystem = enabled) }
    fun setProxyConfig(config: ProxyConfig) = viewModelScope.launch {
        settingsStore.setProxyConfig(config)
        val msg = if (config.isActive) "已启用代理 ${config.summaryLabel}" else "已切换为直连模式"
        _messages.send(msg)
    }
    fun setBypassPrivateNetworks(enabled: Boolean) = update { it.copy(bypassPrivateNetworks = enabled) }
    fun setProxyBypassList(raw: String) = update("已保存代理绕过规则") { it.copy(proxyBypassList = raw.trim()) }
    fun setCustomUserAgent(ua: String) = update(if (ua.isBlank()) "已恢复默认 User-Agent" else "已更新 User-Agent") {
        it.copy(customUserAgent = ua.trim())
    }
    fun setAcceptLanguage(lang: String) = update("已更新 Accept-Language") {
        it.copy(acceptLanguage = lang.trim().ifBlank { AppSettings.DEFAULT_ACCEPT_LANGUAGE })
    }
    fun setMaxResponseSizeMb(mb: Int) = update { it.copy(maxResponseSizeMb = mb) }
    fun setRetryCount(count: Int) = update { it.copy(retryCount = count) }

    fun testConnectivity() {
        val fetcher = remoteTextFetcher ?: return
        if (_connectivityTest.value.isTesting) return
        _connectivityTest.value = ConnectivityTestState(isTesting = true, summary = "测试中…")
        viewModelScope.launch {
            val start = System.nanoTime()
            val res = fetcher.fetchPage(CONNECTIVITY_TEST_URL)
            val latencyMs = (System.nanoTime() - start) / 1_000_000L
            _connectivityTest.value = res.fold(
                onSuccess = { ConnectivityTestState(false, true, "连通正常 · ${latencyMs}ms") },
                onFailure = { ConnectivityTestState(false, false, "不可达: ${it.message ?: "网络异常"}") },
            )
        }
    }

    // --- Engine & Behavior ---
    fun setMaxConcurrency(value: Int) = viewModelScope.launch { settingsStore.setMaxConcurrency(value) }
    fun setTimeoutSeconds(value: Int) = viewModelScope.launch { settingsStore.setTimeoutSeconds(value) }
    fun setApiReadTimeoutSeconds(value: Int) = update { it.copy(apiReadTimeoutSeconds = value) }
    fun setDetailCacheSize(value: Int) = update { it.copy(detailCacheSize = value) }
    fun setDefaultSortOption(option: SortOption) = update { it.copy(defaultSortOption = option) }
    fun setDefaultSortAscending(asc: Boolean) = update { it.copy(defaultSortAscending = asc) }
    fun setRevealWindowMs(ms: Int) = update { it.copy(revealWindowMs = ms) }
    fun setStrictRelevanceFilter(enabled: Boolean) = update { it.copy(strictRelevanceFilter = enabled) }
    fun setDefaultAction(action: DefaultResultAction) = viewModelScope.launch { settingsStore.setDefaultAction(action) }
    fun setDownloaderPackage(pkg: String) = update(if (pkg.isBlank()) "已切换为系统默认下载器" else "已指定下载器") {
        it.copy(downloaderPackage = pkg.trim())
    }
    fun setAppendPublicTrackers(enabled: Boolean) = viewModelScope.launch { settingsStore.setAppendPublicTrackers(enabled) }
    fun setCustomTrackers(raw: String) = update("已保存自定义 Tracker") { it.copy(customTrackers = raw.trim()) }
    fun setIncludeDisplayNameInMagnet(enabled: Boolean) = update { it.copy(includeDisplayNameInMagnet = enabled) }
    fun setDefaultProbeKeyword(keyword: String) = update("已更新默认测活词") {
        it.copy(defaultProbeKeyword = keyword.trim().ifBlank { AppSettings.DEFAULT_PROBE_KEYWORD })
    }
    fun setPassiveHealthTracking(enabled: Boolean) = update { it.copy(passiveHealthTracking = enabled) }
    fun setPassiveFailureThreshold(threshold: Int) = update { it.copy(passiveFailureThreshold = threshold) }
    fun setProNodeMode(enabled: Boolean) = viewModelScope.launch { settingsStore.setProNodeMode(enabled) }

    fun addSavedFilterTerm(raw: String, isExclude: Boolean) = update { s ->
        val next = SavedFilterTermCodec.splitTokens(raw).fold(s.savedFilterTerms) { acc, t ->
            SavedFilterTermCodec.upsertTerm(acc, t, isExclude)
        }
        s.copy(savedFilterTerms = next)
    }
    fun togglePinFilterTerm(term: String) = update { s ->
        s.copy(savedFilterTerms = SavedFilterTermCodec.togglePinned(s.savedFilterTerms, term))
    }
    fun flipFilterTermPolarity(term: String) = update { s ->
        s.copy(savedFilterTerms = SavedFilterTermCodec.flipPolarity(s.savedFilterTerms, term))
    }
    fun deleteFilterTerm(term: String) = update { s ->
        s.copy(savedFilterTerms = SavedFilterTermCodec.removeTerm(s.savedFilterTerms, term))
    }
    fun clearSavedFilterTerms() = update("已清空常用筛选词库") { it.copy(savedFilterTerms = emptyList()) }

    // --- Subscription & Rules ---
    fun setSubscriptionUrl(url: String) = viewModelScope.launch { settingsStore.setSubscriptionUrl(url) }
    fun setAutoSyncSubscription(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoSyncSubscription(enabled) }
    fun setSubscriptionSyncIntervalHours(hours: Int) = update { it.copy(subscriptionSyncIntervalHours = hours) }
    fun setSyncDeactivateMissing(enabled: Boolean) = update { it.copy(syncDeactivateMissing = enabled) }

    fun syncSubscriptionNow(url: String, replaceAll: Boolean = false) {
        val useCase = subscriptionSyncUseCase ?: return
        if (_isSyncingSubscription.value) return
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) {
            emitMessage("订阅链接为空")
            return
        }
        viewModelScope.launch {
            _isSyncingSubscription.value = true
            try {
                useCase.syncManual(cleanUrl, replaceAll)
                    .onSuccess { result ->
                        diagnosticsLog?.info("sync", "同步完成: ${result.summary("同步")}")
                        _messages.send("订阅同步完成，${result.summary("同步")}")
                    }
                    .onFailure { err ->
                        diagnosticsLog?.error("sync", "同步失败: ${err.message ?: "网络异常"}")
                        _messages.send("订阅同步失败: ${err.message ?: "网络异常"}")
                    }
            } finally {
                _isSyncingSubscription.value = false
            }
        }
    }

    fun importRulesJson(rawJson: String, replaceAll: Boolean) {
        val store = siteRuleStore ?: return
        viewModelScope.launch {
            runCatching { store.importFromJson(rawJson, replaceAll = replaceAll, preserveApiSources = true) }
                .onSuccess { count -> _messages.send("已导入 $count 条站点规则") }
                .onFailure { err -> _messages.send("规则导入失败: ${err.message ?: "JSON 格式错误"}") }
        }
    }

    suspend fun exportRulesJson(includeSelfHostedApi: Boolean): String =
        siteRuleStore?.exportToJson(includeSelfHostedApi = includeSelfHostedApi).orEmpty()

    fun resetRulesToDefaults(preserveApiSources: Boolean) {
        val store = siteRuleStore ?: return
        viewModelScope.launch {
            val count = store.resetToDefaults(preserveApiSources = preserveApiSources)
            val suffix = if (preserveApiSources) "（已保留自建 API 节点）" else "（已全部重置）"
            _messages.send("已重置为内置 $count 条规则$suffix")
        }
    }

    // --- Privacy & Backup ---
    fun setNsfwSafeMode(enabled: Boolean) = update { it.copy(nsfwSafeMode = enabled) }
    fun setIncognitoMode(enabled: Boolean) = viewModelScope.launch { settingsStore.setIncognitoMode(enabled) }
    fun setSecureScreen(enabled: Boolean) = update { it.copy(secureScreen = enabled) }
    fun setAutoSecureInIncognito(enabled: Boolean) = update { it.copy(autoSecureInIncognito = enabled) }
    fun setHistoryEnabled(enabled: Boolean) = update { it.copy(historyEnabled = enabled) }
    fun setHistoryLimit(limit: Int) {
        viewModelScope.launch {
            settingsStore.updateSettings { it.copy(historyLimit = limit) }
            searchHistoryStore.trimToLimit(limit)
        }
    }

    fun clearCfSessionHost(host: String) {
        sessionStore.clear(host)
        emitMessage("已清除 $host 的过盾缓存")
    }
    fun clearCfSessions() {
        sessionStore.clearAll()
        emitMessage("已清除全部站点过盾 Cookie 缓存")
    }
    fun clearSearchHistory() = viewModelScope.launch {
        searchHistoryStore.clearAll()
        _messages.send("已清空本地搜索历史")
    }
    fun clearBookmarks() = viewModelScope.launch {
        bookmarkStore?.clearAll()
        _messages.send("已清空本地收藏夹")
    }

    fun importBookmarksJson(rawJson: String) {
        val store = bookmarkStore ?: return
        viewModelScope.launch {
            SettingsBackupCodec.decodeBookmarksJson(rawJson)
                .onSuccess { incoming ->
                    val existing = store.bookmarksFlow.first()
                    val merged = com.lanhan.cilicili.domain.model.BookmarkImportMerger.merge(existing, incoming)
                    store.upsertAll(merged.bookmarks)
                    _messages.send(merged.summary)
                }
                .onFailure { err ->
                    _messages.send("收藏导入失败: ${err.message ?: "JSON 格式无效"}")
                }
        }
    }

    fun formatPrivacyBookmarkMagnets(bookmarks: List<Bookmark>): String {
        val settings = uiState.value.settings
        return SettingsBackupCodec.formatBookmarksAsMagnetText(bookmarks) { magnet ->
            com.lanhan.cilicili.domain.parser.MagnetNormalizer.formatMagnet(
                magnetUri = magnet,
                includeDisplayName = settings.includeDisplayNameInMagnet,
                appendTrackers = settings.appendPublicTrackers,
                customTrackersRaw = settings.customTrackers,
                publicTrackersRaw = settings.remotePublicTrackers,
            )
        }
    }

    fun refreshPublicTrackers() {
        val useCase = publicTrackerRefreshUseCase ?: return
        if (trackerRefreshJob?.isActive == true) return
        trackerRefreshJob = viewModelScope.launch {
            useCase.refresh()
                .onSuccess { count -> _messages.send("已更新 $count 条公共 Tracker") }
                .onFailure { err -> _messages.send("Tracker 刷新失败: ${err.message ?: "网络异常"}") }
        }
    }

    suspend fun buildSettingsBackupJson(includeSecrets: Boolean): String =
        SettingsBackupCodec.encode(settingsStore.settingsFlow.first(), includeSecrets = includeSecrets)

    fun importSettingsBackupJson(rawJson: String) {
        viewModelScope.launch {
            val current = settingsStore.settingsFlow.first()
            SettingsBackupCodec.decodeToSettings(rawJson, current)
                .onSuccess { restored ->
                    settingsStore.updateSettings { restored }
                    searchHistoryStore.trimToLimit(restored.historyLimit)
                    _messages.send("已恢复配置备份")
                }
                .onFailure { err ->
                    _messages.send("备份导入失败: ${err.message ?: "格式无效"}")
                }
        }
    }

    fun resetAllSettings() = viewModelScope.launch {
        settingsStore.updateSettings { current ->
            AppSettings(
                builtInPublicSourcesSeeded = current.builtInPublicSourcesSeeded,
                lastSubscriptionSyncAt = current.lastSubscriptionSyncAt,
                lastSubscriptionSyncSummary = current.lastSubscriptionSyncSummary,
            )
        }
        _messages.send("已恢复全部默认设置")
    }

    // --- Updates & Diagnostics ---
    fun setIncludePreReleaseUpdates(enabled: Boolean) = update { it.copy(includePreReleaseUpdates = enabled) }
    fun clearDiagnosticLogs() {
        diagnosticsLog?.clear()
        emitMessage("已清空诊断日志")
    }
    fun formatDiagnosticLogsText(): String = diagnosticsLog?.formatAsText().orEmpty()

    fun checkForUpdate() {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            try {
                val currentVersion = currentVersionProvider()
                val includePre = settingsStore.settingsFlow.first().includePreReleaseUpdates
                updateChecker.checkForUpdate(currentVersion, includePreRelease = includePre)
                    .onSuccess { release ->
                        if (release.hasUpdate) {
                            _latestRelease.value = release
                        } else {
                            _messages.send("当前已是最新版本 (v$currentVersion)")
                        }
                    }
                    .onFailure { err ->
                        diagnosticsLog?.error("update", "检查更新失败: ${err.message ?: "网络异常"}")
                        _messages.send("检查更新失败: ${err.message ?: "网络异常"}")
                    }
            } finally {
                _isCheckingUpdate.value = false
            }
        }
    }

    fun dismissUpdateDialog() {
        _latestRelease.value = null
    }

    companion object {
        const val CONNECTIVITY_TEST_URL = "https://www.gstatic.com/generate_204"
    }
}
