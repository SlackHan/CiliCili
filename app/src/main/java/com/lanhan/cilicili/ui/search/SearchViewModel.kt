package com.lanhan.cilicili.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lanhan.cilicili.AppContainer
import com.lanhan.cilicili.data.local.BookmarkEntity
import com.lanhan.cilicili.data.local.SearchHistoryEntity
import com.lanhan.cilicili.data.local.toBookmarkEntity
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteExecutionState
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.domain.parser.MagnetNormalizer
import com.lanhan.cilicili.domain.search.DetailResolveResult
import com.lanhan.cilicili.domain.search.ProcessedSearchResults
import com.lanhan.cilicili.domain.search.SearchResultProcessor
import com.lanhan.cilicili.domain.search.SearchStreamEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class CfChallengeTarget(
    val siteId: Long,
    val siteName: String,
    val challengeUrl: String,
    val retryItem: AggregatedMagnetItem? = null,
    val retryAction: MagnetIntentAction? = null,
)

enum class MagnetIntentAction {
    COPY,
    OPEN_DOWNLOADER,
    SHOW_SHEET,
}

sealed interface SearchEffect {
    data class CopyToClipboard(val text: String, val label: String) : SearchEffect
    data class OpenMagnet(val magnetUri: String) : SearchEffect
    data class Message(val text: String) : SearchEffect
}

data class SiteSignalBar(
    val status: SiteHealthStatus,
    val latencyMs: Long?,
)

data class SearchUiState(
    val query: String = "",
    val activeKeyword: String = "",
    val currentPage: Int = 1,
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val resolvingDedupKey: String? = null,
    val displayedResults: List<AggregatedMagnetItem> = emptyList(),
    val totalAggregatedCount: Int = 0,
    val siteStates: List<SiteExecutionState> = emptyList(),
    val sortOption: SortOption = SortOption.RELEVANCE,
    val sortAscending: Boolean = false,
    val searchSessionId: Long = 0L,
    val minSizeFilter: MinSizeFilter = MinSizeFilter.ALL,
    val secondaryFilterQuery: String = "",
    val selectedSiteName: String? = null,
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val bookmarkedKeys: Set<String> = emptySet(),
    val showBookmarksSheet: Boolean = false,
    val history: List<String> = emptyList(),
    val incognitoMode: Boolean = false,
    val defaultAction: DefaultResultAction = DefaultResultAction.ASK,
    val dohProvider: DohProvider = DohProvider.SYSTEM,
    val totalSiteCount: Int = 0,
    val enabledSiteCount: Int = 0,
    val healthySiteCount: Int = 0,
    val signalBars: List<SiteSignalBar> = emptyList(),
    val sheetItem: AggregatedMagnetItem? = null,
    val cfChallengeTarget: CfChallengeTarget? = null,
)

private data class SiteOverviewSummary(
    val totalSiteCount: Int = 0,
    val enabledSiteCount: Int = 0,
    val healthySiteCount: Int = 0,
    val signalBars: List<SiteSignalBar> = emptyList(),
)

private data class FilterSortConfig(
    val activeKeyword: String = "",
    val sortOption: SortOption = SortOption.RELEVANCE,
    val sortAscending: Boolean = false,
    val minSizeFilter: MinSizeFilter = MinSizeFilter.ALL,
    val secondaryFilterQuery: String = "",
    val selectedSiteName: String? = null,
)

private data class ProcessedSearchSnapshot(
    val sessionId: Long = 0L,
    val results: ProcessedSearchResults = ProcessedSearchResults(),
)

class SearchViewModel(private val container: AppContainer) : ViewModel() {

    private val bookmarkDao = container.database.bookmarkDao()

    private val _query = MutableStateFlow("")
    private val _activeKeyword = MutableStateFlow("")
    private val _currentPage = MutableStateFlow(1)
    private val _isSearching = MutableStateFlow(false)
    private val _isLoadingMore = MutableStateFlow(false)
    private val _resolvingKey = MutableStateFlow<String?>(null)
    private val _rawResults = MutableStateFlow<List<RawSiteResult>>(emptyList())
    private val _siteStates = MutableStateFlow<List<SiteExecutionState>>(emptyList())
    private val _sortOption = MutableStateFlow(SortOption.RELEVANCE)
    private val _sortAscending = MutableStateFlow(false)
    private val _searchSessionId = MutableStateFlow(0L)
    private val _minSizeFilter = MutableStateFlow(MinSizeFilter.ALL)
    private val _secondaryFilterQuery = MutableStateFlow("")
    private val _selectedSiteName = MutableStateFlow<String?>(null)
    private val _showBookmarksSheet = MutableStateFlow(false)
    private val _sheetItem = MutableStateFlow<AggregatedMagnetItem?>(null)
    private val _cfTarget = MutableStateFlow<CfChallengeTarget?>(null)

    private val _effects = Channel<SearchEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private val allRulesFlow = container.siteRuleRepository.allRulesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val enabledRulesFlow = container.siteRuleRepository.enabledRulesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val settingsFlow = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.lanhan.cilicili.data.local.AppSettings())
    private val historyFlow = container.searchHistoryDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val bookmarksFlow = bookmarkDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var searchJob: Job? = null
    private var batchResolveJob: Job? = null

    private val filterSortConfigFlow: StateFlow<FilterSortConfig> = combine<Any?, FilterSortConfig>(
        _activeKeyword,
        _sortOption,
        _sortAscending,
        _minSizeFilter,
        _secondaryFilterQuery,
        _selectedSiteName,
    ) { values ->
        FilterSortConfig(
            activeKeyword = values[0] as String,
            sortOption = values[1] as SortOption,
            sortAscending = values[2] as Boolean,
            minSizeFilter = values[3] as MinSizeFilter,
            secondaryFilterQuery = values[4] as String,
            selectedSiteName = values[5] as String?,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FilterSortConfig())

    /**
     * Heavy deduplication, relevance scoring, and sorting run off the main thread
     * and only re-trigger when raw results, session ID, or filter/sort criteria change.
     */
    private val processedResultsFlow: StateFlow<ProcessedSearchSnapshot> = combine(
        _rawResults,
        filterSortConfigFlow,
        _searchSessionId,
    ) { rawResults, cfg, sessionId ->
        ProcessedSearchSnapshot(
            sessionId = sessionId,
            results = SearchResultProcessor.process(
                rawResults = rawResults,
                activeKeyword = cfg.activeKeyword,
                minSizeFilter = cfg.minSizeFilter,
                sortOption = cfg.sortOption,
                secondaryQuery = cfg.secondaryFilterQuery,
                selectedSiteName = cfg.selectedSiteName,
                sortAscending = cfg.sortAscending,
            ),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProcessedSearchSnapshot())

    private val siteOverviewFlow: StateFlow<SiteOverviewSummary> = combine(allRulesFlow) { (allRules) ->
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

        SiteOverviewSummary(
            totalSiteCount = allRules.size,
            enabledSiteCount = allRules.count { it.enabled },
            healthySiteCount = allRules.count { it.healthStatus == SiteHealthStatus.OK },
            signalBars = signalSample,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SiteOverviewSummary())

    val uiState: StateFlow<SearchUiState> = combine(
        _query,
        _currentPage,
        _isSearching,
        _isLoadingMore,
        _resolvingKey,
        processedResultsFlow,
        _siteStates,
        filterSortConfigFlow,
        _searchSessionId,
        bookmarksFlow,
        _showBookmarksSheet,
        historyFlow,
        settingsFlow,
        _sheetItem,
        _cfTarget,
        siteOverviewFlow,
    ) { values ->
        val query = values[0] as String
        val currentPage = values[1] as Int
        val isSearching = values[2] as Boolean
        val isLoadingMore = values[3] as Boolean
        val resolvingKey = values[4] as String?
        val snapshot = values[5] as ProcessedSearchSnapshot
        @Suppress("UNCHECKED_CAST")
        val siteStates = values[6] as List<SiteExecutionState>
        val cfg = values[7] as FilterSortConfig
        val searchSessionId = values[8] as Long
        @Suppress("UNCHECKED_CAST")
        val bookmarks = values[9] as List<BookmarkEntity>
        val showBookmarksSheet = values[10] as Boolean
        @Suppress("UNCHECKED_CAST")
        val historyEntities = values[11] as List<SearchHistoryEntity>
        val settings = values[12] as com.lanhan.cilicili.data.local.AppSettings
        val sheetItem = values[13] as AggregatedMagnetItem?
        val cfTarget = values[14] as CfChallengeTarget?
        val overview = values[15] as SiteOverviewSummary

        val processed = if (snapshot.sessionId == searchSessionId) {
            snapshot.results
        } else {
            ProcessedSearchResults()
        }
        val bookmarkedKeySet = bookmarks.mapTo(LinkedHashSet(bookmarks.size)) { it.dedupKey }

        SearchUiState(
            query = query,
            activeKeyword = cfg.activeKeyword,
            currentPage = currentPage,
            isSearching = isSearching,
            isLoadingMore = isLoadingMore,
            resolvingDedupKey = resolvingKey,
            displayedResults = processed.displayed,
            totalAggregatedCount = processed.totalRelevantCount,
            siteStates = siteStates,
            sortOption = cfg.sortOption,
            sortAscending = cfg.sortAscending,
            searchSessionId = searchSessionId,
            minSizeFilter = cfg.minSizeFilter,
            secondaryFilterQuery = cfg.secondaryFilterQuery,
            selectedSiteName = cfg.selectedSiteName,
            bookmarks = bookmarks,
            bookmarkedKeys = bookmarkedKeySet,
            showBookmarksSheet = showBookmarksSheet,
            history = historyEntities.map { it.keyword },
            incognitoMode = settings.incognitoMode,
            defaultAction = settings.defaultAction,
            dohProvider = settings.dohProvider,
            totalSiteCount = overview.totalSiteCount,
            enabledSiteCount = overview.enabledSiteCount,
            healthySiteCount = overview.healthySiteCount,
            signalBars = overview.signalBars,
            sheetItem = sheetItem,
            cfChallengeTarget = cfTarget,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchUiState())

    fun onQueryChange(newValue: String) {
        _query.value = newValue
    }

    fun onSecondaryFilterChange(newValue: String) {
        _secondaryFilterQuery.value = newValue
    }

    fun toggleSiteFilter(siteName: String?) {
        _selectedSiteName.update { current ->
            if (siteName == null || current == siteName) null else siteName
        }
    }

    fun clearSecondaryFilters() {
        _secondaryFilterQuery.value = ""
        _selectedSiteName.value = null
        _minSizeFilter.value = MinSizeFilter.ALL
    }

    fun submitSearch(keywordOverride: String? = null) {
        val keyword = (keywordOverride ?: _query.value).trim()
        if (keyword.isEmpty()) return
        if (keywordOverride != null) _query.value = keyword

        val sites = enabledRulesFlow.value
        if (sites.isEmpty()) {
            viewModelScope.launch {
                _effects.send(SearchEffect.Message("当前没有启用的站点，请先在「站点」页开启或测活"))
            }
            return
        }

        searchJob?.cancel()
        _searchSessionId.update { it + 1L }
        _activeKeyword.value = keyword
        _currentPage.value = 1
        _rawResults.value = emptyList()
        _secondaryFilterQuery.value = ""
        _selectedSiteName.value = null
        _siteStates.value = sites.map { SiteExecutionState(it, SiteSearchStatus.Pending) }
        _isSearching.value = true
        _isLoadingMore.value = false

        val settings = settingsFlow.value
        if (!settings.incognitoMode) {
            viewModelScope.launch {
                container.searchHistoryDao.upsert(
                    SearchHistoryEntity(keyword = keyword, searchedAt = System.currentTimeMillis()),
                )
            }
        }

        searchJob = viewModelScope.launch {
            try {
                container.searchOrchestrator.searchStreaming(
                    keyword = keyword,
                    page = 1,
                    sites = sites,
                    maxConcurrency = settings.maxConcurrency,
                ).collect { event ->
                    handleStreamEvent(event)
                }
            } finally {
                _isSearching.value = false
            }
        }
    }

    fun loadNextPage() {
        val keyword = _activeKeyword.value
        if (keyword.isBlank() || _isSearching.value || _isLoadingMore.value) return
        val sites = enabledRulesFlow.value
        if (sites.isEmpty()) return

        val nextPage = _currentPage.value + 1
        _currentPage.value = nextPage
        _isLoadingMore.value = true

        searchJob = viewModelScope.launch {
            try {
                container.searchOrchestrator.searchStreaming(
                    keyword = keyword,
                    page = nextPage,
                    sites = sites,
                    maxConcurrency = settingsFlow.value.maxConcurrency,
                ).collect { event ->
                    handleStreamEvent(event)
                }
            } finally {
                _isLoadingMore.value = false
            }
        }
    }

    fun cancelSearch() {
        searchJob?.cancel()
        _isSearching.value = false
        _isLoadingMore.value = false
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
        _sortAscending.value = false
    }

    fun selectOrToggleSort(option: SortOption) {
        if (option == _sortOption.value && option.supportsDirection) {
            _sortAscending.update { !it }
        } else {
            _sortOption.value = option
            _sortAscending.value = false
        }
    }

    fun setMinSizeFilter(filter: MinSizeFilter) {
        _minSizeFilter.value = filter
    }

    fun toggleIncognito() {
        viewModelScope.launch {
            container.settingsRepository.setIncognitoMode(!settingsFlow.value.incognitoMode)
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _searchSessionId.update { it + 1L }
        _query.value = ""
        _activeKeyword.value = ""
        _currentPage.value = 1
        _rawResults.value = emptyList()
        _siteStates.value = emptyList()
        _secondaryFilterQuery.value = ""
        _selectedSiteName.value = null
        _isSearching.value = false
        _isLoadingMore.value = false
    }

    fun deleteHistoryItem(keyword: String) {
        viewModelScope.launch {
            container.searchHistoryDao.delete(keyword)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.searchHistoryDao.clearAll()
        }
    }

    fun setShowBookmarksSheet(show: Boolean) {
        _showBookmarksSheet.value = show
    }

    fun toggleBookmark(item: AggregatedMagnetItem) {
        viewModelScope.launch {
            val isAlreadyBookmarked = bookmarksFlow.value.any { it.dedupKey == item.dedupKey }
            if (isAlreadyBookmarked) {
                bookmarkDao.deleteByKey(item.dedupKey)
                _effects.send(SearchEffect.Message("已从收藏夹移除"))
            } else {
                bookmarkDao.upsert(item.toBookmarkEntity())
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
            bookmarkDao.deleteByKey(dedupKey)
        }
    }

    fun clearAllBookmarks() {
        viewModelScope.launch {
            bookmarkDao.clearAll()
            _effects.send(SearchEffect.Message("已清空本地收藏夹"))
        }
    }

    fun copyAllBookmarkedMagnets() {
        if (batchResolveJob?.isActive == true) return
        batchResolveJob = viewModelScope.launch {
            val current = bookmarksFlow.value
            if (current.isEmpty()) {
                _effects.send(SearchEffect.Message("收藏夹为空"))
                return@launch
            }

            val resolvedMagnets = LinkedHashMap<String, String>()
            val pendingBookmarks = mutableListOf<BookmarkEntity>()

            for (entity in current) {
                val direct = entity.magnetUri?.takeIf { it.isNotBlank() }
                    ?: entity.infoHash?.takeIf { it.isNotBlank() }?.let {
                        MagnetNormalizer.buildMagnetUri(it, entity.title)
                    }
                if (direct != null) {
                    resolvedMagnets[entity.dedupKey] = direct
                } else if (!entity.detailUrl.isNullOrBlank()) {
                    pendingBookmarks.add(entity)
                }
            }

            if (pendingBookmarks.isNotEmpty()) {
                _effects.send(SearchEffect.Message("正在批量解析 ${pendingBookmarks.size} 条待提取磁力…"))
                val rulesById = allRulesFlow.value.associateBy { it.id }
                val semaphore = Semaphore(4)
                val resolvedPairs = coroutineScope {
                    pendingBookmarks.map { entity ->
                        async {
                            semaphore.withPermit {
                                val res = container.searchOrchestrator.resolveMagnet(
                                    item = entity.toAggregatedMagnetItem(),
                                    rulesById = rulesById,
                                )
                                entity to res
                            }
                        }
                    }.awaitAll()
                }
                for ((entity, res) in resolvedPairs) {
                    if (res is DetailResolveResult.Success) {
                        resolvedMagnets[entity.dedupKey] = res.magnetUri
                        bookmarkDao.upsert(
                            entity.copy(
                                magnetUri = res.magnetUri,
                                infoHash = res.infoHash ?: entity.infoHash,
                            ),
                        )
                    }
                }
            }

            val magnets = resolvedMagnets.values
                .map { formatOutputMagnet(it) }
                .distinct()
            if (magnets.isEmpty()) {
                _effects.send(SearchEffect.Message("未提取到可用磁力链接，部分站点可能需要过盾验证"))
                return@launch
            }
            val failedCount = (current.size - resolvedMagnets.size).coerceAtLeast(0)
            val label = if (failedCount > 0) {
                "已批量复制 ${magnets.size} 条磁力链（${failedCount} 条未能解析）"
            } else {
                "已批量复制 ${magnets.size} 条磁力链"
            }
            _effects.send(SearchEffect.CopyToClipboard(magnets.joinToString("\n"), label))
        }
    }

    fun executeBookmarkAction(bookmark: BookmarkEntity, action: MagnetIntentAction) {
        executeMagnetAction(bookmark.toAggregatedMagnetItem(), action)
    }

    fun onResultClicked(item: AggregatedMagnetItem) {
        when (settingsFlow.value.defaultAction) {
            DefaultResultAction.ASK -> _sheetItem.value = item
            DefaultResultAction.COPY -> executeMagnetAction(item, MagnetIntentAction.COPY)
            DefaultResultAction.OPEN_DOWNLOADER -> executeMagnetAction(item, MagnetIntentAction.OPEN_DOWNLOADER)
        }
    }

    fun dismissSheet() {
        _sheetItem.value = null
    }

    fun executeMagnetAction(item: AggregatedMagnetItem, action: MagnetIntentAction) {
        _sheetItem.value = null
        if (!item.magnetUri.isNullOrBlank()) {
            dispatchResolvedMagnet(item.magnetUri, action)
            return
        }
        viewModelScope.launch {
            _resolvingKey.value = item.dedupKey
            val rulesById = allRulesFlow.value.associateBy { it.id }
            val result = container.searchOrchestrator.resolveMagnet(item, rulesById)
            _resolvingKey.value = null

            when (result) {
                is DetailResolveResult.Success -> {
                    // Cache resolved magnet in rawResults so UI shows it immediately
                    _rawResults.update { list ->
                        list.map { raw ->
                            if (raw.dedupKey == item.dedupKey) {
                                raw.copy(magnetUri = result.magnetUri, infoHash = result.infoHash ?: raw.infoHash)
                            } else {
                                raw
                            }
                        }
                    }
                    // Sync resolved magnetUri back into bookmarks if this item is bookmarked
                    val existingBookmark = bookmarksFlow.value.firstOrNull { it.dedupKey == item.dedupKey }
                    if (existingBookmark != null) {
                        bookmarkDao.upsert(
                            existingBookmark.copy(
                                magnetUri = result.magnetUri,
                                infoHash = result.infoHash ?: existingBookmark.infoHash,
                            ),
                        )
                    }
                    dispatchResolvedMagnet(result.magnetUri, action)
                }
                is DetailResolveResult.ChallengeRequired -> {
                    val primary = item.primarySource
                    _cfTarget.value = CfChallengeTarget(
                        siteId = primary.siteId,
                        siteName = primary.siteName,
                        challengeUrl = result.challengeUrl,
                        retryItem = item,
                        retryAction = action,
                    )
                }
                is DetailResolveResult.Failed -> {
                    _effects.send(SearchEffect.Message("提取磁力失败: ${result.reason}"))
                }
            }
        }
    }

    fun openCfChallengeForSite(site: SiteRule, challengeUrl: String) {
        _cfTarget.value = CfChallengeTarget(
            siteId = site.id,
            siteName = site.name,
            challengeUrl = challengeUrl,
        )
    }

    fun dismissCfChallenge() {
        _cfTarget.value = null
    }

    fun onCfVerified(host: String, cookieHeader: String, userAgent: String) {
        val target = _cfTarget.value ?: return
        _cfTarget.value = null
        container.sessionStore.save(host, cookieHeader, userAgent)

        if (target.retryItem != null && target.retryAction != null) {
            executeMagnetAction(target.retryItem, target.retryAction)
            return
        }

        // Retry that single site's search with the new CF session
        val site = allRulesFlow.value.firstOrNull { it.id == target.siteId } ?: return
        val keyword = _activeKeyword.value
        if (keyword.isBlank()) return

        viewModelScope.launch {
            updateSiteState(site, SiteSearchStatus.Running)
            val (status, items) = container.searchOrchestrator.searchSingleSite(site, keyword, _currentPage.value)
            if (items.isNotEmpty()) {
                _rawResults.update { it + items }
            }
            updateSiteState(site, status)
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
            is SearchStreamEvent.SiteUpdated -> updateSiteState(event.state.site, event.state.status)
            is SearchStreamEvent.ResultsBatch -> _rawResults.update { it + event.items }
        }
    }

    private fun updateSiteState(site: SiteRule, status: SiteSearchStatus) {
        _siteStates.update { list ->
            val idx = list.indexOfFirst { it.site.id == site.id }
            if (idx >= 0) {
                list.toMutableList().apply { this[idx] = SiteExecutionState(site, status) }
            } else {
                list + SiteExecutionState(site, status)
            }
        }
    }

    companion object {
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

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SearchViewModel(container) as T
    }
}
