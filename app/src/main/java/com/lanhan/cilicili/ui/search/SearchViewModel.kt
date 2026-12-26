package com.lanhan.cilicili.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SavedFilterTermCodec
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.model.SiteExecutionState
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.domain.model.toBookmark
import com.lanhan.cilicili.domain.parser.MagnetNormalizer
import com.lanhan.cilicili.domain.port.BookmarkStore
import com.lanhan.cilicili.domain.port.SearchHistoryStore
import com.lanhan.cilicili.domain.port.SessionStore
import com.lanhan.cilicili.domain.port.SettingsStore
import com.lanhan.cilicili.domain.port.SiteRuleStore
import com.lanhan.cilicili.domain.search.DetailResolveResult
import com.lanhan.cilicili.domain.search.PassiveSiteHealthTracker
import com.lanhan.cilicili.domain.search.ProcessedSearchResults
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import com.lanhan.cilicili.domain.search.SearchResultProcessor
import com.lanhan.cilicili.domain.search.SearchStreamEvent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class SearchFilterCriteria(
    val activeKeyword: String = "",
    val sortOption: SortOption = SortOption.RELEVANCE,
    val sortAscending: Boolean = false,
    val facets: SearchFacetFilter = SearchFacetFilter(),
)

private data class SearchShellState(
    val query: String = "",
    val currentPage: Int = 1,
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val resolvingDedupKey: String? = null,
    val searchSessionId: Long = 0L,
    val siteStates: List<SiteExecutionState> = emptyList(),
    val showBookmarksSheet: Boolean = false,
    val sheetItem: AggregatedMagnetItem? = null,
    val cfChallengeTarget: CfChallengeTarget? = null,
)

private data class SiteOverviewSnapshot(
    val totalSiteCount: Int = 0,
    val enabledSiteCount: Int = 0,
    val healthySiteCount: Int = 0,
    val signalBars: List<SiteSignalBar> = emptyList(),
)

private data class SearchUserData(
    val bookmarks: List<Bookmark> = emptyList(),
    val bookmarkedKeys: Set<String> = emptySet(),
    val history: List<String> = emptyList(),
    val settings: AppSettings = AppSettings(),
)

class SearchViewModel(
    private val siteRuleStore: SiteRuleStore,
    private val settingsStore: SettingsStore,
    private val bookmarkStore: BookmarkStore,
    private val searchHistoryStore: SearchHistoryStore,
    private val sessionStore: SessionStore,
    private val searchOrchestrator: SearchOrchestrator,
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val batchCoalesceMs: Long = DEFAULT_BATCH_COALESCE_MS,
) : ViewModel() {

    private val _shellState = MutableStateFlow(SearchShellState())
    private val _filterCriteria = MutableStateFlow(SearchFilterCriteria())
    private val _rawResults = MutableStateFlow<List<RawSiteResult>>(emptyList())

    private val _effects = Channel<SearchEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private val allRulesFlow = siteRuleStore.allRulesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val enabledRulesFlow = siteRuleStore.enabledRulesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val settingsFlow = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    private val historyFlow = searchHistoryStore.recentKeywordsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val bookmarksFlow = bookmarkStore.bookmarksFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var searchJob: Job? = null
    private var batchResolveJob: Job? = null
    private val passiveHealthTracker = PassiveSiteHealthTracker()

    /**
     * Runs deduplication, keyword relevance scoring, secondary filtering, and chronological
     * sorting off the Main thread via [SearchResultProcessor.process].
     */
    private val computedResultsFlow = combine(_rawResults, _filterCriteria) { rawResults, criteria ->
        rawResults to criteria
    }
        .conflate()
        .map { (rawResults, criteria) ->
            SearchResultProcessor.process(
                rawResults = rawResults,
                activeKeyword = criteria.activeKeyword,
                sortOption = criteria.sortOption,
                sortAscending = criteria.sortAscending,
                facets = criteria.facets,
            )
        }
        .onEach {
            if (batchCoalesceMs > 0L && _shellState.value.isSearching) {
                delay(batchCoalesceMs)
            }
        }
        .flowOn(computeDispatcher)

    private val siteOverviewFlow = allRulesFlow.map { allRules ->
        val signalSample = allRules
            .sortedWith(
                compareBy<SiteRule>(
                    {
                        when (it.healthStatus) {
                            SiteHealthStatus.OK -> 0
                            SiteHealthStatus.CF_CHALLENGE -> 1
                            SiteHealthStatus.UNKNOWN -> 2
                            else -> 3
                        }
                    },
                    { it.lastLatencyMs ?: Long.MAX_VALUE },
                ),
            )
            .take(7)
            .map { SiteSignalBar(status = it.healthStatus, latencyMs = it.lastLatencyMs) }

        SiteOverviewSnapshot(
            totalSiteCount = allRules.size,
            enabledSiteCount = allRules.count { it.enabled },
            healthySiteCount = allRules.count { it.healthStatus == SiteHealthStatus.OK },
            signalBars = signalSample,
        )
    }.flowOn(computeDispatcher)

    private val userDataFlow = combine(
        bookmarksFlow,
        historyFlow,
        settingsFlow,
    ) { bookmarks, history, settings ->
        SearchUserData(
            bookmarks = bookmarks,
            bookmarkedKeys = bookmarks.mapTo(LinkedHashSet(bookmarks.size)) { it.dedupKey },
            history = history,
            settings = settings,
        )
    }

    val uiState: StateFlow<SearchUiState> = combine(
        _shellState,
        _filterCriteria,
        computedResultsFlow,
        siteOverviewFlow,
        userDataFlow,
    ) { shell, criteria, results, siteOverview, userData ->
        val safeResults = if (criteria.activeKeyword.isBlank()) ProcessedSearchResults() else results
        SearchUiState(
            query = shell.query,
            activeKeyword = criteria.activeKeyword,
            currentPage = shell.currentPage,
            isSearching = shell.isSearching,
            isLoadingMore = shell.isLoadingMore,
            resolvingDedupKey = shell.resolvingDedupKey,
            displayedResults = safeResults.displayed,
            relevantResults = safeResults.relevantItems,
            totalAggregatedCount = safeResults.totalRelevantCount,
            missingDateCount = safeResults.missingDateCount,
            siteStates = shell.siteStates,
            sortOption = criteria.sortOption,
            sortAscending = criteria.sortAscending,
            searchSessionId = shell.searchSessionId,
            facets = criteria.facets,
            savedFilterTerms = userData.settings.savedFilterTerms,
            minSizeFilter = criteria.facets.minSizeFilter,
            secondaryFilterQuery = criteria.facets.secondaryQuery,
            selectedSiteName = criteria.facets.selectedSiteNames.firstOrNull(),
            multiSourceOnly = criteria.facets.multiSourceOnly,
            withSeedersOnly = criteria.facets.withSeedersOnly,
            hasAnySeeders = safeResults.hasAnySeeders,
            hasAnyMultiSource = safeResults.hasAnyMultiSource,
            bookmarks = userData.bookmarks,
            bookmarkedKeys = userData.bookmarkedKeys,
            showBookmarksSheet = shell.showBookmarksSheet,
            history = userData.history,
            incognitoMode = userData.settings.incognitoMode,
            defaultAction = userData.settings.defaultAction,
            dohProvider = userData.settings.dohProvider,
            totalSiteCount = siteOverview.totalSiteCount,
            enabledSiteCount = siteOverview.enabledSiteCount,
            healthySiteCount = siteOverview.healthySiteCount,
            signalBars = siteOverview.signalBars,
            sheetItem = shell.sheetItem,
            cfChallengeTarget = shell.cfChallengeTarget,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchUiState())

    fun onQueryChange(newValue: String) {
        _shellState.update { it.copy(query = newValue) }
    }

    fun applyFacets(facets: SearchFacetFilter) {
        _filterCriteria.update { it.copy(facets = facets) }
        val updated = SavedFilterTermCodec.splitTokens(facets.secondaryQuery).fold(settingsFlow.value.savedFilterTerms) { acc, t ->
            SavedFilterTermCodec.upsertTerm(acc, t, isExclude = false)
        }.let { list ->
            SavedFilterTermCodec.splitTokens(facets.excludeQuery).fold(list) { acc, t ->
                SavedFilterTermCodec.upsertTerm(acc, t, isExclude = true)
            }
        }
        if (updated != settingsFlow.value.savedFilterTerms) viewModelScope.launch { settingsStore.setSavedFilterTerms(updated) }
    }
    fun addSavedFilterTerm(raw: String, isExclude: Boolean) = viewModelScope.launch {
        val next = SavedFilterTermCodec.splitTokens(raw).fold(settingsFlow.value.savedFilterTerms) { acc, t -> SavedFilterTermCodec.upsertTerm(acc, t, isExclude) }
        settingsStore.setSavedFilterTerms(next)
    }
    fun togglePinFilterTerm(term: String) = viewModelScope.launch { settingsStore.setSavedFilterTerms(SavedFilterTermCodec.togglePinned(settingsFlow.value.savedFilterTerms, term)) }
    fun flipFilterTermPolarity(term: String) = viewModelScope.launch { settingsStore.setSavedFilterTerms(SavedFilterTermCodec.flipPolarity(settingsFlow.value.savedFilterTerms, term)) }
    fun deleteFilterTerm(term: String) = viewModelScope.launch { settingsStore.setSavedFilterTerms(SavedFilterTermCodec.removeTerm(settingsFlow.value.savedFilterTerms, term)) }
    fun removeFacetChip(key: String) { _filterCriteria.update { it.copy(facets = removeActiveFilterChip(it.facets, key)) } }

    fun onSecondaryFilterChange(newValue: String) {
        _filterCriteria.update { it.copy(facets = it.facets.copy(secondaryQuery = newValue)) }
    }

    fun toggleSiteFilter(siteName: String?) {
        _filterCriteria.update { current ->
            val prev = current.facets.selectedSiteNames
            val next = if (siteName == null) {
                emptySet()
            } else if (siteName in prev) {
                prev - siteName
            } else {
                prev + siteName
            }
            current.copy(facets = current.facets.copy(selectedSiteNames = next))
        }
    }

    fun clearSecondaryFilters() { _filterCriteria.update { it.copy(facets = SearchFacetFilter()) } }

    fun submitSearch(keywordOverride: String? = null) {
        val keyword = (keywordOverride ?: _shellState.value.query).trim()
        if (keyword.isEmpty()) return

        val sites = enabledRulesFlow.value
        if (sites.isEmpty()) {
            viewModelScope.launch {
                _effects.send(SearchEffect.Message("当前没有启用的站点，请先在「站点」页开启或测活"))
            }
            return
        }

        searchJob?.cancel()
        _rawResults.value = emptyList()
        val settings = settingsFlow.value
        _filterCriteria.update { it.copy(activeKeyword = keyword, facets = SavedFilterTermCodec.buildDefaultFacets(settings.savedFilterTerms)) }
        _shellState.update {
            it.copy(
                query = if (keywordOverride != null) keyword else it.query,
                currentPage = 1,
                isSearching = true,
                isLoadingMore = false,
                searchSessionId = it.searchSessionId + 1L,
                siteStates = sites.map { site -> SiteExecutionState(site, SiteSearchStatus.Pending) },
            )
        }
        if (!settings.incognitoMode) {
            viewModelScope.launch {
                searchHistoryStore.record(keyword)
            }
        }

        searchJob = viewModelScope.launch {
            try {
                searchOrchestrator.searchStreaming(
                    keyword = keyword,
                    page = 1,
                    sites = sites,
                    maxConcurrency = settings.maxConcurrency,
                ).collect { event ->
                    handleStreamEvent(event)
                }
            } finally {
                _shellState.update { it.copy(isSearching = false) }
            }
        }
    }

    fun loadNextPage() {
        val keyword = _filterCriteria.value.activeKeyword
        val shell = _shellState.value
        if (keyword.isBlank() || shell.isSearching || shell.isLoadingMore) return
        val sites = enabledRulesFlow.value
        if (sites.isEmpty()) return

        val nextPage = shell.currentPage + 1
        _shellState.update { it.copy(currentPage = nextPage, isLoadingMore = true) }

        searchJob = viewModelScope.launch {
            try {
                searchOrchestrator.searchStreaming(
                    keyword = keyword,
                    page = nextPage,
                    sites = sites,
                    maxConcurrency = settingsFlow.value.maxConcurrency,
                ).collect { event ->
                    handleStreamEvent(event)
                }
            } finally {
                _shellState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun cancelSearch() {
        searchJob?.cancel()
        _shellState.update { it.copy(isSearching = false, isLoadingMore = false) }
    }

    fun setSortOption(option: SortOption) {
        _filterCriteria.update { it.copy(sortOption = option, sortAscending = false) }
    }

    fun selectOrToggleSort(option: SortOption) {
        _filterCriteria.update { current ->
            if (option == current.sortOption && option.supportsDirection) {
                current.copy(sortAscending = !current.sortAscending)
            } else {
                current.copy(sortOption = option, sortAscending = false)
            }
        }
    }

    fun setMinSizeFilter(filter: MinSizeFilter) {
        _filterCriteria.update { it.copy(facets = it.facets.copy(minSizeFilter = filter)) }
    }

    fun toggleIncognito() {
        viewModelScope.launch {
            settingsStore.setIncognitoMode(!settingsFlow.value.incognitoMode)
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _rawResults.value = emptyList()
        _filterCriteria.update { it.copy(activeKeyword = "", facets = SearchFacetFilter()) }
        _shellState.update {
            it.copy(
                query = "",
                currentPage = 1,
                isSearching = false,
                isLoadingMore = false,
                searchSessionId = it.searchSessionId + 1L,
                siteStates = emptyList(),
            )
        }
    }

    fun deleteHistoryItem(keyword: String) {
        viewModelScope.launch {
            searchHistoryStore.delete(keyword)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            searchHistoryStore.clearAll()
        }
    }

    fun setShowBookmarksSheet(show: Boolean) {
        _shellState.update { it.copy(showBookmarksSheet = show) }
    }

    fun toggleBookmark(item: AggregatedMagnetItem) {
        viewModelScope.launch {
            val isAlreadyBookmarked = bookmarksFlow.value.any { it.dedupKey == item.dedupKey }
            if (isAlreadyBookmarked) {
                bookmarkStore.deleteByKey(item.dedupKey)
                _effects.send(SearchEffect.Message("已从收藏夹移除"))
            } else {
                bookmarkStore.upsert(item.toBookmark())
                if (settingsFlow.value.incognitoMode) {
                    _effects.send(SearchEffect.Message("无痕模式下已暂存至本地收藏夹，用完可一键清空"))
                } else {
                    _effects.send(SearchEffect.Message("已加入稍后下载收藏夹"))
                }
            }
        }
    }

    fun removeBookmark(dedupKey: String) {
        viewModelScope.launch {
            bookmarkStore.deleteByKey(dedupKey)
        }
    }

    fun clearAllBookmarks() {
        viewModelScope.launch {
            bookmarkStore.clearAll()
            _effects.send(SearchEffect.Message("已清空本地收藏夹"))
        }
    }

    fun copyAllBookmarkedMagnets() {
        if (batchResolveJob?.isActive == true) return
        batchResolveJob = viewModelScope.launch {
            val result = resolveBookmarkedMagnetsForCopy(
                bookmarks = bookmarksFlow.value,
                rulesById = allRulesFlow.value.associateBy { it.id },
                searchOrchestrator = searchOrchestrator,
                bookmarkStore = bookmarkStore,
                formatMagnet = ::formatOutputMagnet,
                onPendingFound = { count ->
                    _effects.send(SearchEffect.Message("正在批量解析 $count 条待提取磁力…"))
                },
            )
            if (result.clipboardText != null) {
                _effects.send(SearchEffect.CopyToClipboard(result.clipboardText, result.message))
            } else {
                _effects.send(SearchEffect.Message(result.message))
            }
        }
    }

    fun executeBookmarkAction(bookmark: Bookmark, action: MagnetIntentAction) {
        executeMagnetAction(bookmark.toAggregatedMagnetItem(), action)
    }

    fun onResultClicked(item: AggregatedMagnetItem) {
        when (settingsFlow.value.defaultAction) {
            DefaultResultAction.ASK -> _shellState.update { it.copy(sheetItem = item) }
            DefaultResultAction.COPY -> executeMagnetAction(item, MagnetIntentAction.COPY)
            DefaultResultAction.OPEN_DOWNLOADER -> executeMagnetAction(item, MagnetIntentAction.OPEN_DOWNLOADER)
        }
    }

    fun dismissSheet() {
        _shellState.update { it.copy(sheetItem = null) }
    }

    fun executeMagnetAction(item: AggregatedMagnetItem, action: MagnetIntentAction) {
        _shellState.update { it.copy(sheetItem = null) }
        if (!item.magnetUri.isNullOrBlank()) {
            dispatchResolvedMagnet(item.magnetUri, action)
            return
        }
        viewModelScope.launch {
            _shellState.update { it.copy(resolvingDedupKey = item.dedupKey) }
            val rulesById = allRulesFlow.value.associateBy { it.id }
            val result = searchOrchestrator.resolveMagnet(item, rulesById)
            _shellState.update { it.copy(resolvingDedupKey = null) }

            when (result) {
                is DetailResolveResult.Success -> {
                    _rawResults.update { list ->
                        list.map { raw ->
                            if (raw.dedupKey == item.dedupKey) {
                                raw.copy(magnetUri = result.magnetUri, infoHash = result.infoHash ?: raw.infoHash)
                            } else {
                                raw
                            }
                        }
                    }
                    // Update existing bookmark in place without resurrecting deleted entries.
                    bookmarkStore.updateResolvedMagnet(
                        dedupKey = item.dedupKey,
                        magnetUri = result.magnetUri,
                        infoHash = result.infoHash,
                    )
                    dispatchResolvedMagnet(result.magnetUri, action)
                }
                is DetailResolveResult.ChallengeRequired -> {
                    val primary = item.primarySource
                    _shellState.update {
                        it.copy(
                            cfChallengeTarget = CfChallengeTarget(
                                siteId = primary.siteId,
                                siteName = primary.siteName,
                                challengeUrl = result.challengeUrl,
                                retryItem = item,
                                retryAction = action,
                            ),
                        )
                    }
                }
                is DetailResolveResult.Failed -> {
                    _effects.send(SearchEffect.Message("提取磁力失败: ${result.reason}"))
                }
            }
        }
    }

    fun openCfChallengeForSite(site: SiteRule, challengeUrl: String) {
        _shellState.update {
            it.copy(
                cfChallengeTarget = CfChallengeTarget(
                    siteId = site.id,
                    siteName = site.name,
                    challengeUrl = challengeUrl,
                ),
            )
        }
    }

    fun dismissCfChallenge() {
        _shellState.update { it.copy(cfChallengeTarget = null) }
    }

    fun onCfVerified(host: String, cookieHeader: String, userAgent: String) {
        val target = _shellState.value.cfChallengeTarget ?: return
        _shellState.update { it.copy(cfChallengeTarget = null) }
        sessionStore.save(host, cookieHeader, userAgent)

        if (target.retryItem != null && target.retryAction != null) {
            executeMagnetAction(target.retryItem, target.retryAction)
            return
        }

        val site = allRulesFlow.value.firstOrNull { it.id == target.siteId } ?: return
        val keyword = _filterCriteria.value.activeKeyword
        if (keyword.isBlank()) return

        viewModelScope.launch {
            updateSiteState(site, SiteSearchStatus.Running)
            val (status, items) = searchOrchestrator.searchSingleSite(site, keyword, _shellState.value.currentPage)
            if (items.isNotEmpty()) {
                _rawResults.update { it + items }
            }
            updateSiteState(site, status)
            recordPassiveHealth(site, status)
        }
    }

    private fun formatOutputMagnet(magnetUri: String): String =
        if (settingsFlow.value.appendPublicTrackers) {
            MagnetNormalizer.appendTrackers(magnetUri)
        } else {
            magnetUri
        }

    private fun dispatchResolvedMagnet(magnetUri: String, action: MagnetIntentAction) {
        val finalMagnet = formatOutputMagnet(magnetUri)
        viewModelScope.launch {
            when (action) {
                MagnetIntentAction.COPY -> {
                    _effects.send(SearchEffect.CopyToClipboard(finalMagnet, "已复制磁力链接"))
                }
                MagnetIntentAction.OPEN_DOWNLOADER -> {
                    _effects.send(SearchEffect.OpenMagnet(finalMagnet))
                }
                MagnetIntentAction.SHOW_SHEET -> Unit
            }
        }
    }

    private fun handleStreamEvent(event: SearchStreamEvent) {
        when (event) {
            is SearchStreamEvent.SiteUpdated -> {
                updateSiteState(event.state.site, event.state.status)
                recordPassiveHealth(event.state.site, event.state.status)
            }
            is SearchStreamEvent.ResultsBatch -> _rawResults.update { it + event.items }
        }
    }

    private fun recordPassiveHealth(site: SiteRule, status: SiteSearchStatus) {
        val currentStatus = allRulesFlow.value.firstOrNull { it.id == site.id }?.healthStatus ?: site.healthStatus
        val update = passiveHealthTracker.evaluate(site.id, currentStatus, status) ?: return
        viewModelScope.launch {
            siteRuleStore.updateHealth(site.id, update.status, update.latencyMs, update.message)
        }
    }

    private fun updateSiteState(site: SiteRule, status: SiteSearchStatus) {
        _shellState.update { shell ->
            val list = shell.siteStates
            val idx = list.indexOfFirst { it.site.id == site.id }
            val updated = if (idx >= 0) {
                list.toMutableList().apply { this[idx] = SiteExecutionState(site, status) }
            } else {
                list + SiteExecutionState(site, status)
            }
            shell.copy(siteStates = updated)
        }
    }

    companion object {
        const val DEFAULT_BATCH_COALESCE_MS = 60L

        fun computeRelevanceScore(item: AggregatedMagnetItem, activeKeyword: String): Int =
            SearchResultProcessor.computeRelevanceScore(item, activeKeyword)

        fun filterAndSortResults(
            items: List<AggregatedMagnetItem>,
            minSizeFilter: MinSizeFilter = MinSizeFilter.ALL,
            sortOption: SortOption = SortOption.RELEVANCE,
            secondaryQuery: String = "",
            selectedSiteName: String? = null,
            activeKeyword: String = "",
            sortAscending: Boolean = false,
        ): List<AggregatedMagnetItem> = SearchResultProcessor.filterAndSortResults(
            items = items,
            minSizeFilter = minSizeFilter,
            sortOption = sortOption,
            secondaryQuery = secondaryQuery,
            selectedSiteName = selectedSiteName,
            activeKeyword = activeKeyword,
            sortAscending = sortAscending,
        )
    }
}
