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
    val searchQuery: String = "",
    val isCheckingHealth: Boolean = false,
    val healthProgress: HealthCheckProgress? = null,
    val subscriptionUrl: String = SubscriptionSources.DEFAULT_URL,
    val autoSyncSubscription: Boolean = true,
    val lastSubscriptionSyncAt: Long = 0L,
    val lastSubscriptionSyncSummary: String = "",
    val inspectState: SiteInspectState? = null,
    val cfVerifySite: Pair<SiteRule, String>? = null,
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
        val filtered = filterRules(allRules, local.activeFilter, local.searchQuery)
        SitesUiState(
            allRules = allRules,
            filteredRules = filtered,
            activeFilter = local.activeFilter,
            searchQuery = local.searchQuery,
            isCheckingHealth = local.isCheckingHealth,
            healthProgress = local.healthProgress,
            subscriptionUrl = settings.subscriptionUrl,
            autoSyncSubscription = settings.autoSyncSubscription,
            lastSubscriptionSyncAt = settings.lastSubscriptionSyncAt,
            lastSubscriptionSyncSummary = settings.lastSubscriptionSyncSummary,
            inspectState = local.inspectState,
            cfVerifySite = local.cfVerifySite,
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

    fun runHealthCheck(probeKeyword: String = "ubuntu") {
        val rules = allRulesFlow.value
        if (rules.isEmpty()) return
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
                    probeKeyword = probeKeyword.ifBlank { "ubuntu" },
                    maxConcurrency = settingsFlow.value.maxConcurrency,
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
            val healthyCount = allRulesFlow.value.count { it.healthStatus == SiteHealthStatus.OK }
            if (healthyCount == 0) {
                _effects.send(SitesEffect.Message("暂无标记为「可用」的站点，请先运行一键测活"))
                return@launch
            }
            siteRuleStore.enableOnlyHealthy()
            _effects.send(SitesEffect.Message("已筛选：仅保留 $healthyCount 个可用站点"))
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
        viewModelScope.launch {
            subscriptionSyncUseCase.syncManual(cleanUrl, replaceAll)
                .onSuccess { count ->
                    _effects.send(SitesEffect.Message("订阅更新成功，共导入 $count 条规则"))
                }
                .onFailure { err ->
                    _effects.send(SitesEffect.Message("订阅同步失败: ${err.message ?: "网络异常"}"))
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
        _localState.update { it.copy(inspectState = SiteInspectState(site = site)) }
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
        val keyword = current.testKeyword.trim().ifEmpty { "ubuntu" }
        _localState.update {
            it.copy(
                inspectState = current.copy(isTesting = true, testSummary = null, challengeUrl = null),
            )
        }

        viewModelScope.launch {
            val (status, items) = searchOrchestrator.searchSingleSite(current.site, keyword, 1)
            val summary = when (status) {
                is SiteSearchStatus.Success -> "成功解析 ${status.count} 条结果 (${status.latencyMs}ms)"
                is SiteSearchStatus.ChallengeRequired -> "触发反爬验证 (${status.latencyMs}ms)"
                is SiteSearchStatus.Failed -> "失败: ${status.reason} (${status.latencyMs}ms)"
                else -> "完成"
            }
            val newHealth = when (status) {
                is SiteSearchStatus.Success -> if (items.isNotEmpty()) SiteHealthStatus.OK else SiteHealthStatus.NO_RESULTS
                is SiteSearchStatus.ChallengeRequired -> SiteHealthStatus.CF_CHALLENGE
                is SiteSearchStatus.Failed -> SiteHealthStatus.NETWORK_ERROR
                else -> current.site.healthStatus
            }
            val latency = when (status) {
                is SiteSearchStatus.Success -> status.latencyMs
                is SiteSearchStatus.ChallengeRequired -> status.latencyMs
                is SiteSearchStatus.Failed -> status.latencyMs
                else -> null
            }
            siteRuleStore.updateHealth(current.site.id, newHealth, latency, summary)
            _localState.update { state ->
                state.copy(
                    inspectState = state.inspectState?.copy(
                        isTesting = false,
                        testSummary = summary,
                        previewResults = items.take(8),
                        challengeUrl = (status as? SiteSearchStatus.ChallengeRequired)?.challengeUrl,
                    ),
                )
            }
        }
    }

    fun openCfVerifyForSite(site: SiteRule, urlOverride: String? = null) {
        val targetUrl = urlOverride ?: RuleExtractor.buildSearchUrl(site, "ubuntu", 1)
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
            val (status, latency, msg) = siteHealthChecker.probeSingleSite(site)
            siteRuleStore.updateHealth(site.id, status, latency, msg)
            if (_localState.value.inspectState?.site?.id == site.id) {
                testSingleSite()
            } else {
                _effects.send(SitesEffect.Message("「${site.name}」过盾重测：${status.label} ($msg)"))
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
                SiteFilterTab.FAILED -> rule.healthStatus in FAILED_HEALTH_STATUSES
            }
        }
        .filter { rule ->
            query.isBlank() ||
                rule.name.contains(query, ignoreCase = true) ||
                rule.host.contains(query, ignoreCase = true)
        }

    companion object {
        private val FAILED_HEALTH_STATUSES = setOf(
            SiteHealthStatus.HTTP_ERROR,
            SiteHealthStatus.NETWORK_ERROR,
            SiteHealthStatus.PARSE_ERROR,
            SiteHealthStatus.NO_RESULTS,
        )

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
