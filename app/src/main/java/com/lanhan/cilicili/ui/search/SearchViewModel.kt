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
import com.lanhan.cilicili.domain.search.DetailResolveResult
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import com.lanhan.cilicili.domain.search.SearchStreamEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

    private val sortAndSessionFlow = combine(_sortOption, _sortAscending, _searchSessionId) { option, asc, session ->
        Triple(option, asc, session)
    }

    val uiState: StateFlow<SearchUiState> = combine(
        _query,
        _activeKeyword,
        _currentPage,
        _isSearching,
        _isLoadingMore,
        _resolvingKey,
        _rawResults,
        _siteStates,
        sortAndSessionFlow,
        _minSizeFilter,
        _secondaryFilterQuery,
        _selectedSiteName,
        bookmarksFlow,
        _showBookmarksSheet,
        historyFlow,
        settingsFlow,
        _sheetItem,
        _cfTarget,
        allRulesFlow,
    ) { values ->
        val query = values[0] as String
        val activeKeyword = values[1] as String
        val currentPage = values[2] as Int
        val isSearching = values[3] as Boolean
        val isLoadingMore = values[4] as Boolean
        val resolvingKey = values[5] as String?
        @Suppress("UNCHECKED_CAST")
        val rawResults = values[6] as List<RawSiteResult>
        @Suppress("UNCHECKED_CAST")
        val siteStates = values[7] as List<SiteExecutionState>
        @Suppress("UNCHECKED_CAST")
        val sortAndSession = values[8] as Triple<SortOption, Boolean, Long>
        val sortOption = sortAndSession.first
        val sortAscending = sortAndSession.second
        val searchSessionId = sortAndSession.third
        val minSizeFilter = values[9] as MinSizeFilter
        val secondaryFilterQuery = values[10] as String
        val selectedSiteName = values[11] as String?
        @Suppress("UNCHECKED_CAST")
        val bookmarks = values[12] as List<BookmarkEntity>
        val showBookmarksSheet = values[13] as Boolean
        @Suppress("UNCHECKED_CAST")
        val historyEntities = values[14] as List<SearchHistoryEntity>
        val settings = values[15] as com.lanhan.cilicili.data.local.AppSettings
        val sheetItem = values[16] as AggregatedMagnetItem?
        val cfTarget = values[17] as CfChallengeTarget?
        @Suppress("UNCHECKED_CAST")
        val allRules = values[18] as List<SiteRule>

        val aggregated = SearchOrchestrator.aggregateAndDeduplicate(rawResults)
        val relevantPool = if (activeKeyword.isBlank()) {
            aggregated
        } else {
            aggregated.filter { computeRelevanceScore(it, activeKeyword) > 0 }
        }
        val filtered = filterAndSortResults(
            items = relevantPool,
            minSizeFilter = minSizeFilter,
            sortOption = sortOption,
            secondaryQuery = secondaryFilterQuery,
            selectedSiteName = selectedSiteName,
            activeKeyword = activeKeyword,
            sortAscending = sortAscending,
        )
        val bookmarkedKeySet = bookmarks.mapTo(LinkedHashSet(bookmarks.size)) { it.dedupKey }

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

        SearchUiState(
            query = query,
            activeKeyword = activeKeyword,
            currentPage = currentPage,
            isSearching = isSearching,
            isLoadingMore = isLoadingMore,
            resolvingDedupKey = resolvingKey,
            displayedResults = filtered,
            totalAggregatedCount = relevantPool.size,
            siteStates = siteStates,
            sortOption = sortOption,
            sortAscending = sortAscending,
            searchSessionId = searchSessionId,
            minSizeFilter = minSizeFilter,
            secondaryFilterQuery = secondaryFilterQuery,
            selectedSiteName = selectedSiteName,
            bookmarks = bookmarks,
            bookmarkedKeys = bookmarkedKeySet,
            showBookmarksSheet = showBookmarksSheet,
            history = historyEntities.map { it.keyword },
            incognitoMode = settings.incognitoMode,
            defaultAction = settings.defaultAction,
            dohProvider = settings.dohProvider,
            totalSiteCount = allRules.size,
            enabledSiteCount = allRules.count { it.enabled },
            healthySiteCount = allRules.count { it.healthStatus == SiteHealthStatus.OK },
            signalBars = signalSample,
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
        viewModelScope.launch {
            val current = bookmarksFlow.value
            if (current.isEmpty()) {
                _effects.send(SearchEffect.Message("收藏夹为空"))
                return@launch
            }
            val magnets = current.mapNotNull { entity ->
                entity.magnetUri?.takeIf { it.isNotBlank() }
                    ?: entity.infoHash?.takeIf { it.isNotBlank() }?.let { "magnet:?xt=urn:btih:$it" }
            }.distinct()
            if (magnets.isEmpty()) {
                _effects.send(SearchEffect.Message("收藏项需先点击单条「复制/下载」解析磁力链接"))
                return@launch
            }
            val unresolvedCount = current.size - magnets.size
            val label = if (unresolvedCount > 0) {
                "已批量复制 ${magnets.size} 条磁力链（${unresolvedCount} 条待解析）"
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

    private fun dispatchResolvedMagnet(magnetUri: String, action: MagnetIntentAction) {
        viewModelScope.launch {
            when (action) {
                MagnetIntentAction.COPY -> {
                    _effects.send(SearchEffect.CopyToClipboard(magnetUri, "已复制磁力链接"))
                }
                MagnetIntentAction.OPEN_DOWNLOADER -> {
                    _effects.send(SearchEffect.OpenMagnet(magnetUri))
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
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val HASH_QUERY_REGEX = Regex("^[0-9a-fA-F]{32,40}$")
        private val BTIH_IN_MAGNET_REGEX = Regex("btih:([0-9a-fA-F]{32,40})", RegexOption.IGNORE_CASE)
        private val ASCII_TOKEN_REGEX = Regex("[a-z0-9]+")
        private val CJK_RUN_REGEX = Regex("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsHangul}]+")
        private val SEPARATOR_STRIP_REGEX = Regex("[\\s._\\-\\[\\]()【】（）:：,，/\\\\·+]+")

        /**
         * Computes a relevance score for [item] against [activeKeyword].
         * Returns `0` when the item does not match the query at all (filtering out fallback
         * "top 100" noise returned by APIs like apibay.org on unsupported CJK keywords).
         */
        fun computeRelevanceScore(item: AggregatedMagnetItem, activeKeyword: String): Int {
            val rawKw = activeKeyword.trim()
            if (rawKw.isEmpty()) return 1

            val lowerKw = rawKw.lowercase()
            val titleLower = item.title.lowercase()

            // Direct InfoHash / magnet search
            val magnetHash = BTIH_IN_MAGNET_REGEX.find(rawKw)?.groupValues?.getOrNull(1)?.lowercase()
            val exactHash = when {
                magnetHash != null -> magnetHash
                HASH_QUERY_REGEX.matches(lowerKw) -> lowerKw
                else -> null
            }
            if (exactHash != null) {
                val itemHash = item.infoHash?.lowercase().orEmpty()
                val itemMagnet = item.magnetUri?.lowercase().orEmpty()
                return if (itemHash.contains(exactHash) || itemMagnet.contains(exactHash) || titleLower.contains(exactHash)) {
                    2000
                } else {
                    0
                }
            }

            val titleCompact = SEPARATOR_STRIP_REGEX.replace(titleLower, "")
            val kwCompact = SEPARATOR_STRIP_REGEX.replace(lowerKw, "")
            val exactMatch = kwCompact.isNotEmpty() && titleCompact.contains(kwCompact)

            val tokens = extractQueryTokens(lowerKw)
            if (tokens.isEmpty()) return 1

            val matchedCount = tokens.count { token ->
                titleLower.contains(token) || titleCompact.contains(token)
            }
            if (!exactMatch && matchedCount == 0) {
                return 0
            }

            var score = 0
            if (exactMatch) {
                score += 1000
                val idx = titleCompact.indexOf(kwCompact)
                if (idx in 0..8) score += 80
            }
            score += (matchedCount * 400) / tokens.size
            score += minOf((item.sources.size - 1).coerceAtLeast(0), 5) * 60
            score += minOf((item.seeders ?: 0).coerceAtLeast(0), 200)
            if (item.sizeBytes > 0L) score += 40
            if (item.dateText.isNotBlank()) score += 20
            return score
        }

        private fun extractQueryTokens(lowerKeyword: String): List<String> {
            val result = LinkedHashSet<String>()
            ASCII_TOKEN_REGEX.findAll(lowerKeyword).forEach { match ->
                val tok = match.value
                if (tok.isNotEmpty()) result.add(tok)
            }
            CJK_RUN_REGEX.findAll(lowerKeyword).forEach { match ->
                val run = match.value
                if (run.isNotEmpty()) {
                    result.add(run)
                    // Add 2-char bigrams for partial CJK title matching (e.g. "蜘蛛侠" -> "蜘蛛", "蛛侠")
                    if (run.length >= 3) {
                        for (i in 0..run.length - 2) {
                            result.add(run.substring(i, i + 2))
                        }
                    }
                }
            }
            return result.toList()
        }

        fun filterAndSortResults(
            items: List<AggregatedMagnetItem>,
            minSizeFilter: MinSizeFilter = MinSizeFilter.ALL,
            sortOption: SortOption = SortOption.RELEVANCE,
            secondaryQuery: String = "",
            selectedSiteName: String? = null,
            activeKeyword: String = "",
            sortAscending: Boolean = false,
        ): List<AggregatedMagnetItem> {
            val tokens = secondaryQuery
                .trim()
                .split(WHITESPACE_REGEX)
                .filter { it.isNotBlank() }

            val includeTerms = mutableListOf<String>()
            val excludeTerms = mutableListOf<String>()
            for (token in tokens) {
                if (token.startsWith("-") || token.startsWith("!")) {
                    val term = token.substring(1).trim()
                    if (term.isNotEmpty()) {
                        excludeTerms.add(term)
                    }
                } else {
                    includeTerms.add(token)
                }
            }

            val siteFilter = selectedSiteName?.takeIf { it.isNotBlank() }
            val scored = ArrayList<Pair<AggregatedMagnetItem, Int>>(items.size)

            for (item in items) {
                val relevance = if (activeKeyword.isBlank()) 1 else computeRelevanceScore(item, activeKeyword)
                if (relevance <= 0) continue

                if (minSizeFilter.minBytes > 0 && item.sizeBytes < minSizeFilter.minBytes) continue
                if (siteFilter != null && item.sources.none { it.siteName == siteFilter }) continue
                if (excludeTerms.isNotEmpty() && excludeTerms.any { term -> item.title.contains(term, ignoreCase = true) }) {
                    continue
                }
                if (includeTerms.isNotEmpty()) {
                    val allMatched = includeTerms.all { term ->
                        item.title.contains(term, ignoreCase = true) ||
                            item.sources.any { src -> src.siteName.contains(term, ignoreCase = true) }
                    }
                    if (!allMatched) continue
                }
                scored.add(item to relevance)
            }

            return when (sortOption) {
                SortOption.RELEVANCE -> scored
                    .sortedByDescending { it.second }
                    .map { it.first }

                SortOption.SEEDERS_DESC -> if (sortAscending) {
                    scored.map { it.first }.sortedWith(
                        compareBy<AggregatedMagnetItem> { it.seeders == null }
                            .thenBy { it.seeders ?: Int.MAX_VALUE },
                    )
                } else {
                    scored.map { it.first }.sortedByDescending { it.seeders ?: -1 }
                }

                SortOption.SIZE_DESC -> if (sortAscending) {
                    scored.map { it.first }.sortedWith(
                        compareBy<AggregatedMagnetItem> { it.sizeBytes <= 0L }
                            .thenBy { it.sizeBytes },
                    )
                } else {
                    scored.map { it.first }.sortedByDescending { it.sizeBytes }
                }

                SortOption.DATE_DESC -> if (sortAscending) {
                    scored.map { it.first }.sortedWith(
                        compareBy<AggregatedMagnetItem> { it.dateText.isBlank() }
                            .thenBy { it.dateText },
                    )
                } else {
                    scored.map { it.first }.sortedWith(
                        compareBy<AggregatedMagnetItem> { it.dateText.isBlank() }
                            .thenByDescending { it.dateText },
                    )
                }
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SearchViewModel(container) as T
    }
}
