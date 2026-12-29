package com.lanhan.cilicili.testutil

import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.SavedFilterTerm
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.domain.port.BookmarkStore
import com.lanhan.cilicili.domain.port.FetchResult
import com.lanhan.cilicili.domain.port.HostSessionCredential
import com.lanhan.cilicili.domain.port.RemoteTextFetcher
import com.lanhan.cilicili.domain.port.SearchHistoryStore
import com.lanhan.cilicili.domain.port.SessionStore
import com.lanhan.cilicili.domain.port.SettingsStore
import com.lanhan.cilicili.domain.port.SiteFetcher
import com.lanhan.cilicili.domain.port.SiteRuleStore
import com.lanhan.cilicili.domain.subscription.SubscriptionSyncResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeSiteRuleStore(initial: List<SiteRule> = emptyList()) : SiteRuleStore {
    private val _rules = MutableStateFlow(initial)
    override val allRulesFlow: Flow<List<SiteRule>> = _rules
    override val enabledRulesFlow: Flow<List<SiteRule>> = _rules.map { list -> list.filter { it.enabled } }

    var ensureSeededCalls = 0
    var seedMissingPublicSourcesCalls = 0
    var lastImportedJson: String? = null
    var lastImportReplaceAll: Boolean? = null
    var lastImportDeactivateMissing: Boolean? = null
    var importResultCount: Int = 2
    var importException: Throwable? = null

    override suspend fun ensureSeeded() {
        ensureSeededCalls += 1
    }

    override suspend fun seedMissingPublicSources(): Int {
        seedMissingPublicSourcesCalls += 1
        return 1
    }

    override suspend fun resetToDefaults(preserveApiSources: Boolean): Int = _rules.value.size

    override suspend fun importFromJson(
        rawJson: String,
        replaceAll: Boolean,
        preserveApiSources: Boolean,
        deactivateMissingPublicSites: Boolean,
    ): Int {
        lastImportedJson = rawJson
        lastImportReplaceAll = replaceAll
        lastImportDeactivateMissing = deactivateMissingPublicSites
        importException?.let { throw it }
        return importResultCount
    }

    override suspend fun syncFromSubscriptionJson(
        rawJson: String,
        replaceAll: Boolean,
        preserveApiSources: Boolean,
        deactivateMissingPublicSites: Boolean,
    ): SubscriptionSyncResult {
        val count = importFromJson(rawJson, replaceAll, preserveApiSources, deactivateMissingPublicSites)
        return SubscriptionSyncResult.fromImportedCount(count)
    }

    override suspend fun exportToJson(includeSelfHostedApi: Boolean): String = "[]"

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        _rules.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled) else it } }
    }

    override suspend fun upsertRule(rule: SiteRule) {
        _rules.update { list ->
            val idx = list.indexOfFirst { it.id == rule.id }
            if (idx >= 0) list.toMutableList().apply { this[idx] = rule } else list + rule
        }
    }

    override suspend fun deleteRule(id: Long) {
        _rules.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun nextCustomRuleId(): Long =
        maxOf(20001L, (_rules.value.maxOfOrNull { it.id } ?: 20000L) + 1L)

    override suspend fun nextSortOrder(): Int =
        (_rules.value.minOfOrNull { it.sortOrder } ?: 0) - 1

    override suspend fun updateHealth(
        id: Long,
        status: SiteHealthStatus,
        latencyMs: Long?,
        errorMessage: String?,
    ) {
        _rules.update { list ->
            list.map {
                if (it.id == id) {
                    it.copy(
                        healthStatus = status,
                        lastLatencyMs = latencyMs,
                        lastErrorMessage = errorMessage,
                    )
                } else {
                    it
                }
            }
        }
    }

    override suspend fun enableOnlyHealthy() {
        _rules.update { list -> list.map { it.copy(enabled = it.healthStatus == SiteHealthStatus.OK) } }
    }

    override suspend fun disableUnavailable() {
        val unavailable = setOf(
            SiteHealthStatus.HTTP_ERROR,
            SiteHealthStatus.NETWORK_ERROR,
            SiteHealthStatus.PARSE_ERROR,
        )
        _rules.update { list ->
            list.map { if (it.healthStatus in unavailable) it.copy(enabled = false) else it }
        }
    }

    override suspend fun enableAll() {
        _rules.update { list -> list.map { it.copy(enabled = true) } }
    }
}

class FakeSettingsStore(initial: AppSettings = AppSettings()) : SettingsStore {
    private val _settings = MutableStateFlow(initial)
    override val settingsFlow: Flow<AppSettings> = _settings
    val current: AppSettings get() = _settings.value

    override suspend fun setDohProvider(provider: DohProvider) = _settings.update { it.copy(dohProvider = provider) }
    override suspend fun setProxyConfig(config: ProxyConfig) = _settings.update { it.copy(proxyConfig = config) }
    override suspend fun setMaxConcurrency(value: Int) = _settings.update { it.copy(maxConcurrency = value) }
    override suspend fun setTimeoutSeconds(value: Int) = _settings.update { it.copy(timeoutSeconds = value) }
    override suspend fun setIncognitoMode(enabled: Boolean) = _settings.update { it.copy(incognitoMode = enabled) }
    override suspend fun setAppendPublicTrackers(enabled: Boolean) = _settings.update { it.copy(appendPublicTrackers = enabled) }
    override suspend fun setDefaultAction(action: DefaultResultAction) = _settings.update { it.copy(defaultAction = action) }
    override suspend fun setThemeMode(mode: ThemeMode) = _settings.update { it.copy(themeMode = mode) }
    override suspend fun setColorStyle(style: ColorStyle) = _settings.update { it.copy(colorStyle = style) }
    override suspend fun setSeedColorArgb(argb: Long) = _settings.update { it.copy(seedColorArgb = argb) }
    override suspend fun setPureBlack(enabled: Boolean) = _settings.update { it.copy(pureBlack = enabled) }
    override suspend fun setLiquidGlass(enabled: Boolean) = _settings.update { it.copy(liquidGlass = enabled) }
    override suspend fun setDynamicColor(enabled: Boolean) = _settings.update { it.copy(dynamicColor = enabled) }
    override suspend fun setProNodeMode(enabled: Boolean) = _settings.update { it.copy(proNodeMode = enabled) }
    override suspend fun setSubscriptionUrl(url: String) = _settings.update { it.copy(subscriptionUrl = url.trim()) }
    override suspend fun setAutoSyncSubscription(enabled: Boolean) = _settings.update { it.copy(autoSyncSubscription = enabled) }
    override suspend fun recordSubscriptionSync(timestampMs: Long, summary: String) = _settings.update {
        it.copy(lastSubscriptionSyncAt = timestampMs, lastSubscriptionSyncSummary = summary)
    }
    override suspend fun recordSubscriptionSyncFailure(summary: String) = _settings.update {
        it.copy(lastSubscriptionSyncSummary = summary)
    }
    override suspend fun recordTrackerListRefresh(
        timestampMs: Long,
        trackersRaw: String,
        summary: String,
    ) = _settings.update {
        it.copy(
            lastTrackerListRefreshAt = timestampMs,
            remotePublicTrackers = trackersRaw,
            lastTrackerListRefreshSummary = summary,
        )
    }
    override suspend fun recordTrackerListRefreshFailure(summary: String) = _settings.update {
        it.copy(lastTrackerListRefreshSummary = summary)
    }
    override suspend fun markBuiltInPublicSourcesSeeded() = _settings.update {
        it.copy(builtInPublicSourcesSeeded = true)
    }
    override suspend fun setSavedFilterTerms(terms: List<SavedFilterTerm>) = _settings.update {
        it.copy(savedFilterTerms = terms)
    }
    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) = _settings.update {
        transform(it).clamped()
    }
}

class FakeBookmarkStore(initial: List<Bookmark> = emptyList()) : BookmarkStore {
    private val _items = MutableStateFlow(initial)
    override val bookmarksFlow: Flow<List<Bookmark>> = _items

    override suspend fun upsert(bookmark: Bookmark) {
        _items.update { list -> list.filterNot { it.dedupKey == bookmark.dedupKey } + bookmark }
    }

    override suspend fun updateResolvedMagnet(dedupKey: String, magnetUri: String, infoHash: String?) {
        _items.update { list ->
            list.map {
                if (it.dedupKey == dedupKey) {
                    it.copy(magnetUri = magnetUri, infoHash = infoHash ?: it.infoHash)
                } else {
                    it
                }
            }
        }
    }

    override suspend fun deleteByKey(dedupKey: String) {
        _items.update { list -> list.filterNot { it.dedupKey == dedupKey } }
    }

    override suspend fun clearAll() {
        _items.value = emptyList()
    }
}

class FakeSearchHistoryStore(initial: List<String> = emptyList()) : SearchHistoryStore {
    private val _items = MutableStateFlow(initial)
    override val recentKeywordsFlow: Flow<List<String>> = _items

    override suspend fun record(keyword: String, searchedAt: Long) {
        _items.update { list -> listOf(keyword) + list.filterNot { it == keyword } }
    }

    override suspend fun delete(keyword: String) {
        _items.update { list -> list.filterNot { it == keyword } }
    }

    override suspend fun trimToLimit(limit: Int) {
        _items.update { list -> list.take(limit.coerceAtLeast(1)) }
    }

    override suspend fun clearAll() {
        _items.value = emptyList()
    }
}

class FakeSessionStore : SessionStore {
    private val map = LinkedHashMap<String, HostSessionCredential>()
    private val _hosts = MutableStateFlow<Set<String>>(emptySet())
    override val verifiedHostsFlow: StateFlow<Set<String>> = _hosts.asStateFlow()

    override fun get(host: String): HostSessionCredential? = map[host.lowercase()]

    override fun save(host: String, cookieHeader: String, userAgent: String) {
        val key = host.lowercase()
        map[key] = HostSessionCredential(key, cookieHeader, userAgent, 1L)
        _hosts.value = map.keys.toSet()
    }

    override fun clear(host: String) {
        map.remove(host.lowercase())
        _hosts.value = map.keys.toSet()
    }

    override fun clearAll() {
        map.clear()
        _hosts.value = emptySet()
    }
}

class FakeRemoteTextFetcher(
    var handler: suspend (String, Map<String, String>) -> Result<String> = { _, _ -> Result.success("[]") },
) : RemoteTextFetcher {
    val requestedUrls = mutableListOf<String>()

    override suspend fun fetchText(url: String, headers: Map<String, String>): Result<String> {
        requestedUrls += url
        return handler(url, headers)
    }

    override suspend fun fetchTextWithFallback(
        urls: List<String>,
        headers: Map<String, String>,
    ): Result<String> {
        var lastError: Throwable? = null
        for (url in urls) {
            val res = fetchText(url, headers)
            if (res.isSuccess) return res
            lastError = res.exceptionOrNull()
        }
        return Result.failure(lastError ?: IllegalStateException("all failed"))
    }
}

class FakeSiteFetcher(
    var handler: suspend (SiteRule, String) -> FetchResult,
) : SiteFetcher {
    override suspend fun fetch(rule: SiteRule, targetUrl: String): FetchResult =
        handler(rule, targetUrl)
}

fun testSiteRule(
    id: Long = 1L,
    name: String = "TestSite",
    enabled: Boolean = true,
    sourceType: SiteSourceType = SiteSourceType.JSON_API,
    healthStatus: SiteHealthStatus = SiteHealthStatus.UNKNOWN,
    mainUrl: String = "https://example.org",
    searchUrl: String = "https://example.org/search?q=[keyword]&p=[page]",
): SiteRule = SiteRule(
    id = id,
    name = name,
    info = "",
    enabled = enabled,
    sortOrder = id.toInt(),
    time = "",
    updateTime = "",
    sourceType = sourceType,
    method = "GET",
    mainUrl = mainUrl,
    searchUrl = searchUrl,
    headers = emptyMap(),
    groupExpr = "$",
    titleExpr = "title",
    dateExpr = "date",
    sizeExpr = "size",
    urlExpr = "url",
    magnetExpr = "magnet",
    healthStatus = healthStatus,
)
