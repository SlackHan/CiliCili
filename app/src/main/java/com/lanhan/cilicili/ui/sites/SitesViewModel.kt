package com.lanhan.cilicili.ui.sites

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.parser.RuleExtractor
import com.lanhan.cilicili.domain.port.SessionStore
import com.lanhan.cilicili.domain.port.SettingsStore
import com.lanhan.cilicili.domain.port.SiteRuleStore
import com.lanhan.cilicili.domain.rules.ApiSourceRuleFactory
import com.lanhan.cilicili.domain.search.HealthCheckProgress
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import com.lanhan.cilicili.domain.search.SiteHealthChecker
import com.lanhan.cilicili.domain.subscription.SubscriptionSources
import com.lanhan.cilicili.domain.subscription.SubscriptionSyncUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SiteFilterTab(val label: String) {
    ALL("全部"),
    ENABLED("已启用"),
    HEALTHY("可用"),
    CF_CHALLENGE("需过盾"),
    FAILED("失效/异常"),
}

sealed interface SitesEffect {
    data class CopyExportJson(val jsonText: String) : SitesEffect
    data class Message(val text: String) : SitesEffect
}

@Immutable
data class SiteInspectState(
    val site: SiteRule,
    val testKeyword: String = "ubuntu",
    val isTesting: Boolean = false,
    val testSummary: String? = null,
    val previewResults: List<RawSiteResult> = emptyList(),
    val challengeUrl: String? = null,
)

@Immutable
data class SitesUiState(
    val allRules: List<SiteRule> = emptyList(),
    val filteredRules: List<SiteRule> = emptyList(),
    val activeFilter: SiteFilterTab = SiteFilterTab.ALL,
    val effectiveFilter: SiteFilterTab = SiteFilterTab.ALL,
    val proNodeMode: Boolean = false,
    val searchQuery: String = "",
    val isCheckingHealth: Boolean = false,
    val healthProgress: HealthCheckProgress? = null,
    val subscriptionUrl: String = SubscriptionSources.DEFAULT_URL,
    val autoSyncSubscription: Boolean = true,
    val lastSubscriptionSyncAt: Long = 0L,
    val lastSubscriptionSyncSummary: String = "",
    val inspectState: SiteInspectState? = null,
    val cfVerifySite: Pair<SiteRule, String>? = null,
    val proxyConfig: com.lanhan.cilicili.domain.model.ProxyConfig = com.lanhan.cilicili.domain.model.ProxyConfig(),
)

private data class SitesLocalState(
    val activeFilter: SiteFilterTab = SiteFilterTab.ALL,
    val searchQuery: String = "",
    val isCheckingHealth: Boolean = false,
    val healthProgress: HealthCheckProgress? = null,
    val inspectState: SiteInspectState? = null,
    val cfVerifySite: Pair<SiteRule, String>? = null,
)

class SitesViewModel(
    private val siteRuleStore: SiteRuleStore,
    private val settingsStore: SettingsStore,
    private val sessionStore: SessionStore,
    private val searchOrchestrator: SearchOrchestrator,
    private val siteHealthChecker: SiteHealthChecker,
    private val subscriptionSyncUseCase: SubscriptionSyncUseCase,
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _localState = MutableStateFlow(SitesLocalState())
    private val _effects = Channel<SitesEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private var healthJob: Job? = null

    private val allRulesFlow = siteRuleStore.allRulesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val settingsFlow = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val uiState: StateFlow<SitesUiState> = combine(
        allRulesFlow,
        settingsFlow,
        _localState,
    ) { allRules, settings, local ->
        val effectiveFilter = effectiveSiteFilter(local.activeFilter, settings.proNodeMode)
        val filtered = filterRules(allRules, effectiveFilter, local.searchQuery)
        SitesUiState(
            allRules = allRules,
            filteredRules = filtered,
            activeFilter = local.activeFilter,
            effectiveFilter = effectiveFilter,
            proNodeMode = settings.proNodeMode,
            searchQuery = local.searchQuery,
            isCheckingHealth = local.isCheckingHealth,
            healthProgress = local.healthProgress,
            subscriptionUrl = settings.subscriptionUrl,
            autoSyncSubscription = settings.autoSyncSubscription,
            lastSubscriptionSyncAt = settings.lastSubscriptionSyncAt,
            lastSubscriptionSyncSummary = settings.lastSubscriptionSyncSummary,
            inspectState = local.inspectState,
            cfVerifySite = local.cfVerifySite,
            proxyConfig = settings.proxyConfig,
        )
    }
        .flowOn(computeDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SitesUiState())

    fun setFilter(tab: SiteFilterTab) {
        _localState.update { it.copy(activeFilter = tab) }
    }

    fun setSearchQuery(q: String) {
        _localState.update { it.copy(searchQuery = q) }
    }

    fun toggleSite(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            siteRuleStore.setEnabled(id, enabled)
        }
    }

    fun runHealthCheck(probeKeyword: String? = null) {
        val rules = allRulesFlow.value
        if (rules.isEmpty()) return
        val normalizedKeyword = probeKeyword?.trim()?.takeIf { it.isNotEmpty() }
        healthJob?.cancel()
        _localState.update {
            it.copy(
                isCheckingHealth = true,
                healthProgress = HealthCheckProgress(0, rules.size, ""),
            )
        }

        healthJob = viewModelScope.launch {
            try {
                siteHealthChecker.checkAll(
                    sites = rules,
                    probeKeyword = normalizedKeyword,
                    maxConcurrency = settingsFlow.value.maxConcurrency,
                    defaultProbeKeyword = settingsFlow.value.defaultProbeKeyword,
                ).collect { progress ->
                    _localState.update { it.copy(healthProgress = progress) }
                }
                _effects.send(SitesEffect.Message("测活完成，共检测 ${rules.size} 个站点"))
            } finally {
                _localState.update { it.copy(isCheckingHealth = false) }
            }
        }
    }

    fun cancelHealthCheck() {
        healthJob?.cancel()
        _localState.update { it.copy(isCheckingHealth = false) }
    }

    fun enableOnlyHealthy() {
        viewModelScope.launch {
            val proMode = settingsFlow.value.proNodeMode
            val healthyCount = allRulesFlow.value.count { it.healthStatus == SiteHealthStatus.OK }
            if (healthyCount == 0) {
                val msg = if (proMode) {
                    "暂无标记为「可用」的站点，请先运行一键测活"
                } else {
                    "暂无可用节点，请先点击「测活」"
                }
                _effects.send(SitesEffect.Message(msg))
                return@launch
            }
            siteRuleStore.enableOnlyHealthy()
            val msg = if (proMode) {
                "已筛选：仅保留 $healthyCount 个可用站点"
            } else {
                "已仅启用 $healthyCount 个可用节点"
            }
            _effects.send(SitesEffect.Message(msg))
        }
    }

    fun disableUnavailable() {
        viewModelScope.launch {
            val unavailableCount = allRulesFlow.value.count { it.enabled && it.healthStatus.isFailed }
            if (unavailableCount == 0) {
                _effects.send(SitesEffect.Message("没有已启用的不可用节点"))
                return@launch
            }
            siteRuleStore.disableUnavailable()
            _effects.send(SitesEffect.Message("已关闭 $unavailableCount 个不可用节点"))
        }
    }

    fun enableAll() {
        viewModelScope.launch {
            siteRuleStore.enableAll()
            _effects.send(SitesEffect.Message("已启用全部站点"))
        }
    }

    fun resetDefaults() {
        viewModelScope.launch {
            val count = siteRuleStore.resetToDefaults(preserveApiSources = true)
            _effects.send(SitesEffect.Message("已重置为内置 $count 条规则（已保留自建 API 节点）"))
        }
    }

    fun setAutoSyncSubscription(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoSyncSubscription(enabled)
        }
    }

    fun importJson(rawJson: String, replaceAll: Boolean) {
        viewModelScope.launch {
            runCatching {
                siteRuleStore.importFromJson(
                    rawJson = rawJson,
                    replaceAll = replaceAll,
                    preserveApiSources = true,
                )
            }.onSuccess { count ->
                _effects.send(SitesEffect.Message("成功导入 $count 条站点规则"))
            }.onFailure { err ->
                _effects.send(SitesEffect.Message("规则 JSON 解析失败: ${err.message}"))
            }
        }
    }

    fun importFromUrl(url: String, replaceAll: Boolean) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val proMode = settingsFlow.value.proNodeMode
        viewModelScope.launch {
            subscriptionSyncUseCase.syncManual(cleanUrl, replaceAll)
                .onSuccess { result ->
                    val msg = if (proMode) {
                        "订阅更新成功，${result.summary("同步")}"
                    } else {
                        "已更新规则，共 ${result.importedCount} 个节点"
                    }
                    _effects.send(SitesEffect.Message(msg))
                }
                .onFailure { err ->
                    val msg = if (proMode) {
                        "订阅同步失败: ${err.message ?: "网络异常"}"
                    } else {
                        "规则更新失败，请检查网络后重试"
                    }
                    _effects.send(SitesEffect.Message(msg))
                }
        }
    }

    fun exportJson() {
        viewModelScope.launch {
            val text = siteRuleStore.exportToJson()
            _effects.send(SitesEffect.CopyExportJson(text))
        }
    }

    fun openInspect(site: SiteRule) {
        val defaultKw = settingsFlow.value.defaultProbeKeyword.ifBlank { SiteHealthChecker.DEFAULT_PROBE_KEYWORD }
        _localState.update { it.copy(inspectState = SiteInspectState(site = site, testKeyword = defaultKw)) }
    }

    fun dismissInspect() {
        _localState.update { it.copy(inspectState = null) }
    }

    fun updateInspectKeyword(keyword: String) {
        _localState.update { current ->
            current.copy(inspectState = current.inspectState?.copy(testKeyword = keyword))
        }
    }

    fun saveEditedRule(updated: SiteRule) {
        viewModelScope.launch {
            siteRuleStore.upsertRule(updated)
            _localState.update { current ->
                current.copy(inspectState = current.inspectState?.copy(site = updated))
            }
            _effects.send(SitesEffect.Message("已保存「${updated.name}」规则"))
        }
    }

    fun deleteRule(id: Long) {
        viewModelScope.launch {
            siteRuleStore.deleteRule(id)
            _localState.update { it.copy(inspectState = null) }
            _effects.send(SitesEffect.Message("已删除该站点规则"))
        }
    }

    fun addApiSource(
        name: String,
        sourceType: SiteSourceType,
        serverUrl: String,
        apiKey: String,
        indexerId: String = "1",
    ) {
        val cleanUrl = serverUrl.trim()
        if (cleanUrl.isEmpty()) return
        viewModelScope.launch {
            val id = siteRuleStore.nextCustomRuleId()
            val sortOrder = siteRuleStore.nextSortOrder()
            val rule = ApiSourceRuleFactory.build(
                id = id,
                sortOrder = sortOrder,
                name = name,
                sourceType = sourceType,
                serverUrl = cleanUrl,
                apiKey = apiKey,
                indexerId = indexerId,
            )
            siteRuleStore.upsertRule(rule)
            _effects.send(SitesEffect.Message("已添加「${rule.name}」(${sourceType.label})"))
        }
    }

    fun testSingleSite() {
        val current = _localState.value.inspectState ?: return
        val liveSite = allRulesFlow.value.firstOrNull { it.id == current.site.id } ?: current.site
        val proMode = settingsFlow.value.proNodeMode
        _localState.update {
            it.copy(
                inspectState = current.copy(
                    site = liveSite,
                    isTesting = true,
                    testSummary = null,
                    challengeUrl = null,
                ),
            )
        }

        viewModelScope.launch {
            if (!proMode) {
                val (newHealth, latency, diagnosticMsg) = siteHealthChecker.probeSingleSite(
                    site = liveSite,
                    probeKeyword = null,
                    defaultProbeKeyword = settingsFlow.value.defaultProbeKeyword,
                )
                siteRuleStore.updateHealth(liveSite.id, newHealth, latency, diagnosticMsg)
                val simpleSummary = when (newHealth) {
                    SiteHealthStatus.OK -> "可用"
                    SiteHealthStatus.CF_CHALLENGE -> "需要验证后使用"
                    SiteHealthStatus.NO_RESULTS -> "未命中测试词，状态待确认"
                    SiteHealthStatus.UNKNOWN -> "未检测"
                    SiteHealthStatus.HTTP_ERROR,
                    SiteHealthStatus.NETWORK_ERROR,
                    SiteHealthStatus.PARSE_ERROR,
                    -> "暂时不可用"
                }
                _localState.update { state ->
                    state.copy(
                        inspectState = state.inspectState?.copy(
                            isTesting = false,
                            testSummary = simpleSummary,
                            previewResults = emptyList(),
                            challengeUrl = if (newHealth == SiteHealthStatus.CF_CHALLENGE) {
                                RuleExtractor.buildSearchUrl(
                                    liveSite,
                                    liveSite.probeKeyword.ifBlank { SiteHealthChecker.DEFAULT_PROBE_KEYWORD },
                                    1,
                                )
                            } else {
                                null
                            },
                        ),
                    )
                }
                return@launch
            }

            val keyword = current.testKeyword.trim().ifEmpty { SiteHealthChecker.DEFAULT_PROBE_KEYWORD }
            val (status, items) = searchOrchestrator.searchSingleSite(liveSite, keyword, 1)
            val diagnosticSummary = formatSingleSiteTestSummary(
                status = status,
                resultCount = items.size,
                proMode = true,
            )
            // Keep persisted error reasons free of inline latency suffixes since lastLatencyMs is stored separately.
            val persistedMessage = when (status) {
                is SiteSearchStatus.Success -> if (items.isNotEmpty()) "命中 ${items.size} 条" else "HTTP 200 但未匹配到有效结构"
                is SiteSearchStatus.ChallengeRequired -> "触发反爬验证"
                is SiteSearchStatus.Failed -> status.reason
                else -> "完成"
            }
            val newHealth = when (status) {
                is SiteSearchStatus.Success -> if (items.isNotEmpty()) SiteHealthStatus.OK else SiteHealthStatus.NO_RESULTS
                is SiteSearchStatus.ChallengeRequired -> SiteHealthStatus.CF_CHALLENGE
                is SiteSearchStatus.Failed -> SiteHealthStatus.NETWORK_ERROR
                else -> liveSite.healthStatus
            }
            val latency = when (status) {
                is SiteSearchStatus.Success -> status.latencyMs
                is SiteSearchStatus.ChallengeRequired -> status.latencyMs
                is SiteSearchStatus.Failed -> status.latencyMs
                else -> null
            }
            siteRuleStore.updateHealth(liveSite.id, newHealth, latency, persistedMessage)
            _localState.update { state ->
                state.copy(
                    inspectState = state.inspectState?.copy(
                        isTesting = false,
                        testSummary = diagnosticSummary,
                        previewResults = items.take(8),
                        challengeUrl = (status as? SiteSearchStatus.ChallengeRequired)?.challengeUrl,
                    ),
                )
            }
        }
    }

    fun openCfVerifyForSite(site: SiteRule, urlOverride: String? = null) {
        val probeKw = site.probeKeyword.ifBlank { SiteHealthChecker.DEFAULT_PROBE_KEYWORD }
        val targetUrl = urlOverride ?: RuleExtractor.buildSearchUrl(site, probeKw, 1)
        _localState.update { it.copy(cfVerifySite = site to targetUrl) }
    }

    fun dismissCfVerify() {
        _localState.update { it.copy(cfVerifySite = null) }
    }

    fun onCfVerified(host: String, cookieHeader: String, userAgent: String) {
        val (site, _) = _localState.value.cfVerifySite ?: return
        _localState.update { it.copy(cfVerifySite = null) }
        sessionStore.save(host, cookieHeader, userAgent)

        viewModelScope.launch {
            val (status, latency, msg) = siteHealthChecker.probeSingleSite(
                site = site,
                defaultProbeKeyword = settingsFlow.value.defaultProbeKeyword,
            )
            siteRuleStore.updateHealth(site.id, status, latency, msg)
            if (_localState.value.inspectState?.site?.id == site.id) {
                testSingleSite()
            } else {
                val feedback = if (settingsFlow.value.proNodeMode) {
                    "「${site.name}」过盾重测：${status.label} ($msg)"
                } else {
                    "「${site.name}」验证后：${status.displayLabel(proMode = false)}"
                }
                _effects.send(SitesEffect.Message(feedback))
            }
        }
    }

    private fun filterRules(
        allRules: List<SiteRule>,
        filter: SiteFilterTab,
        query: String,
    ): List<SiteRule> = allRules
        .filter { rule ->
            when (filter) {
                SiteFilterTab.ALL -> true
                SiteFilterTab.ENABLED -> rule.enabled
                SiteFilterTab.HEALTHY -> rule.healthStatus == SiteHealthStatus.OK
                SiteFilterTab.CF_CHALLENGE -> rule.healthStatus == SiteHealthStatus.CF_CHALLENGE
                SiteFilterTab.FAILED -> rule.healthStatus.isFailed
            }
        }
        .filter { rule ->
            query.isBlank() ||
                rule.name.contains(query, ignoreCase = true) ||
                rule.host.contains(query, ignoreCase = true)
        }

    companion object {
        fun buildApiSourceRule(
            id: Long,
            sortOrder: Int,
            name: String,
            sourceType: SiteSourceType,
            serverUrl: String,
            apiKey: String,
            indexerId: String = "1",
        ): SiteRule = ApiSourceRuleFactory.build(
            id = id,
            sortOrder = sortOrder,
            name = name,
            sourceType = sourceType,
            serverUrl = serverUrl,
            apiKey = apiKey,
            indexerId = indexerId,
        )
    }
}

internal val FAILED_SITE_HEALTH_STATUSES: Set<SiteHealthStatus> = setOf(
    SiteHealthStatus.HTTP_ERROR,
    SiteHealthStatus.NETWORK_ERROR,
    SiteHealthStatus.PARSE_ERROR,
)

internal val SiteHealthStatus.isFailed: Boolean
    get() = this in FAILED_SITE_HEALTH_STATUSES

internal val SiteHealthStatus.isPendingOrUnknown: Boolean
    get() = this == SiteHealthStatus.UNKNOWN || this == SiteHealthStatus.NO_RESULTS

internal fun SiteHealthStatus.displayLabel(proMode: Boolean): String = if (proMode) {
    label
} else {
    when (this) {
        SiteHealthStatus.OK -> "可用"
        SiteHealthStatus.CF_CHALLENGE -> "需验证"
        SiteHealthStatus.UNKNOWN -> "未检测"
        SiteHealthStatus.NO_RESULTS -> "待确认"
        SiteHealthStatus.HTTP_ERROR,
        SiteHealthStatus.NETWORK_ERROR,
        SiteHealthStatus.PARSE_ERROR,
        -> "不可用"
    }
}

internal fun SiteRule.isUserCustomOrApiSource(): Boolean =
    id >= 20_000L || sourceType.isSelfHostedApi

internal fun effectiveSiteFilter(activeFilter: SiteFilterTab, proMode: Boolean): SiteFilterTab =
    if (!proMode && activeFilter == SiteFilterTab.ENABLED) SiteFilterTab.ALL else activeFilter

internal fun formatSingleSiteTestSummary(
    status: SiteSearchStatus,
    resultCount: Int,
    proMode: Boolean,
): String = if (proMode) {
    when (status) {
        is SiteSearchStatus.Success -> "成功解析 ${status.count} 条结果 (${status.latencyMs}ms)"
        is SiteSearchStatus.ChallengeRequired -> "触发反爬验证 (${status.latencyMs}ms)"
        is SiteSearchStatus.Failed -> "失败: ${status.reason} (${status.latencyMs}ms)"
        else -> "完成"
    }
} else {
    when (status) {
        is SiteSearchStatus.Success -> if (resultCount > 0) "可用 · 找到 $resultCount 条" else "未命中测试词，状态待确认"
        is SiteSearchStatus.ChallengeRequired -> "需要验证后使用"
        is SiteSearchStatus.Failed -> "暂时不可用"
        else -> "已完成检测"
    }
}
