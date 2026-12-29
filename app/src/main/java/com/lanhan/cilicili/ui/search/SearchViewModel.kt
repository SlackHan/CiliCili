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
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import com.lanhan.cilicili.domain.search.SearchRevealCoordinator
import com.lanhan.cilicili.domain.search.SearchRevealSnapshot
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class RevealTrigger(
    val sessionId: Long,
    val isSearching: Boolean,
    val windowElapsed: Boolean,
    val flushTick: Long,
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
    private val revealWindowMs: Long = if (batchCoalesceMs == 0L) 0L else -1L,
) : ViewModel() {

    private val _shellState = MutableStateFlow(SearchShellState())
    private val _filterCriteria = MutableStateFlow(SearchFilterCriteria())
    private val _rawResults = MutableStateFlow<List<RawSiteResult>>(emptyList())
    private val _revealSnapshot = MutableStateFlow(SearchRevealSnapshot())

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
    private var revealTimerJob: Job? = null
    private var batchResolveJob: Job? = null
    private val retryController = SearchSiteRetryController(viewModelScope, searchOrchestrator)
    private var userChangedSort = false
    private val passiveHealthTracker = PassiveSiteHealthTracker()

    init {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { s ->
                if (!userChangedSort && _filterCriteria.value.activeKeyword.isBlank()) {
                    _filterCriteria.update { it.copy(sortOption = s.defaultSortOption, sortAscending = s.defaultSortAscending) }
                }
            }
        }
    }

    private fun effectiveRevealWindowMs(): Long =
        if (revealWindowMs >= 0L) revealWindowMs else settingsFlow.value.revealWindowMs.toLong()

    private val revealTriggerFlow = _shellState
        .map { RevealTrigger(it.searchSessionId, it.isSearching, it.revealWindowElapsed, it.revealFlushTick) }
        .distinctUntilChanged()

    /**
     * Stabilizes progressive multi-site search off the Main thread via [SearchRevealCoordinator]:
     * fast sites coalesce behind the skeleton up to [revealWindowMs], then row order locks while
     * late duplicates enrich in place and brand-new items wait behind a manual pill.
     */
    private val computedResultsFlow = combine(_rawResults, _filterCriteria, revealTriggerFlow) { raw, criteria, trigger ->
        Triple(raw, criteria, trigger)
    }
        .conflate()
        .map { (rawResults, criteria, trigger) ->
            val currentSnap = _revealSnapshot.value.let {
                if (it.sessionId == trigger.sessionId) it else SearchRevealSnapshot(sessionId = trigger.sessionId)
            }
            val result = SearchRevealCoordinator.evaluate(
                rawResults = rawResults,
                activeKeyword = criteria.activeKeyword,
                sortOption = criteria.sortOption,
                sortAscending = criteria.sortAscending,
                facets = criteria.facets,
                snapshot = currentSnap,
                isSearching = trigger.isSearching,
                windowElapsed = trigger.windowElapsed,
                revealWindowMs = effectiveRevealWindowMs(),
                strictRelevanceFilter = settingsFlow.value.strictRelevanceFilter,
                nsfwSafeMode = settingsFlow.value.nsfwSafeMode,
            )
            if (result.snapshot != currentSnap) {
                _revealSnapshot.compareAndSet(currentSnap, result.snapshot)
            }
            result
        }
        .onEach {
            if (batchCoalesceMs > 0L && _shellState.value.isSearching) {
                delay(batchCoalesceMs)
            }
        }
        .flowOn(computeDispatcher)

    private val siteOverviewFlow = allRulesFlow
        .map(::buildSiteOverviewSnapshot)
        .flowOn(computeDispatcher)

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
        ::buildSearchUiState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchUiState())

    fun onQueryChange(newValue: String) {
        _shellState.update { it.copy(query = newValue) }
    }

    private fun flushPendingReveal(scrollToTop: Boolean) {
        _revealSnapshot.update { it.copy(forceReveal = true) }
        _shellState.update {
            it.copy(
                revealFlushTick = it.revealFlushTick + 1L,
                revealEpoch = if (scrollToTop) it.revealEpoch + 1L else it.revealEpoch,
            )
        }
    }

    fun applyPendingResults() = flushPendingReveal(scrollToTop = true)

    fun applyFacets(facets: SearchFacetFilter) {
        _filterCriteria.update { it.copy(facets = facets) }
        flushPendingReveal(scrollToTop = true)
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

    fun removeFacetChip(key: String) {
        _filterCriteria.update { it.copy(facets = removeActiveFilterChip(it.facets, key)) }
        flushPendingReveal(scrollToTop = true)
    }

    fun onSecondaryFilterChange(newValue: String) {
        _filterCriteria.update { it.copy(facets = it.facets.copy(secondaryQuery = newValue)) }
        flushPendingReveal(scrollToTop = true)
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
        flushPendingReveal(scrollToTop = true)
    }

    fun clearSecondaryFilters() {
        _filterCriteria.update { it.copy(facets = SearchFacetFilter()) }
        flushPendingReveal(scrollToTop = true)
    }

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
        revealTimerJob?.cancel()
        retryController.cancelAll()
        _rawResults.value = emptyList()
        val settings = settingsFlow.value
        val nextSessionId = _shellState.value.searchSessionId + 1L
        val prioritizedSites = SearchOrchestrator.orderSitesByPriority(sites)
        val activeRevealWindowMs = effectiveRevealWindowMs()
        _revealSnapshot.value = SearchRevealSnapshot(sessionId = nextSessionId)
        _filterCriteria.update { it.copy(activeKeyword = keyword, facets = SavedFilterTermCodec.buildDefaultFacets(settings.savedFilterTerms)) }
        _shellState.update {
            it.copy(
                query = if (keywordOverride != null) keyword else it.query,
                currentPage = 1,
                isSearching = true,
                isLoadingMore = false,
                revealWindowElapsed = activeRevealWindowMs <= 0L,
                revealEpoch = it.revealEpoch + 1L,
                searchSessionId = nextSessionId,
                siteStates = prioritizedSites.map { site -> SiteExecutionState(site, SiteSearchStatus.Pending) },
            )
        }
        if (!settings.incognitoMode && settings.historyEnabled) {
            viewModelScope.launch {
                searchHistoryStore.record(keyword)
                searchHistoryStore.trimToLimit(settings.historyLimit)
            }
        }
        if (activeRevealWindowMs > 0L) {
            revealTimerJob = viewModelScope.launch {
                delay(activeRevealWindowMs)
                _shellState.update { shell ->
                    if (shell.searchSessionId == nextSessionId && shell.isSearching) shell.copy(revealWindowElapsed = true) else shell
                }
            }
        }

        searchJob = viewModelScope.launch {
            try {
                searchOrchestrator.searchStreaming(
                    keyword = keyword,
                    page = 1,
                    sites = prioritizedSites,
                    maxConcurrency = settings.maxConcurrency,
                ).collect { event ->
                    handleStreamEvent(event)
                }
            } finally {
                revealTimerJob?.cancel()
                _shellState.update { it.copy(isSearching = false, revealWindowElapsed = true) }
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
                flushPendingReveal(scrollToTop = false)
            }
        }
    }

    fun cancelSearch() {
        searchJob?.cancel()
        revealTimerJob?.cancel()
        retryController.cancelAll()
        _shellState.update { it.copy(isSearching = false, isLoadingMore = false, revealWindowElapsed = true) }
    }

    fun setSortOption(option: SortOption) {
        userChangedSort = true
        _filterCriteria.update { it.copy(sortOption = option, sortAscending = false) }
        flushPendingReveal(scrollToTop = true)
    }

    fun selectOrToggleSort(option: SortOption) {
        userChangedSort = true
        _filterCriteria.update { current ->
            if (option == current.sortOption && option.supportsDirection) {
                current.copy(sortAscending = !current.sortAscending)
            } else {
                current.copy(sortOption = option, sortAscending = false)
            }
        }
        flushPendingReveal(scrollToTop = true)
    }

    fun setMinSizeFilter(filter: MinSizeFilter) {
        _filterCriteria.update { it.copy(facets = it.facets.copy(minSizeFilter = filter)) }
        flushPendingReveal(scrollToTop = true)
    }

    fun toggleIncognito() {
        viewModelScope.launch {
            settingsStore.setIncognitoMode(!settingsFlow.value.incognitoMode)
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        revealTimerJob?.cancel()
        retryController.cancelAll()
        _rawResults.value = emptyList()
        val nextSessionId = _shellState.value.searchSessionId + 1L
        _revealSnapshot.value = SearchRevealSnapshot(sessionId = nextSessionId)
        _filterCriteria.update { it.copy(activeKeyword = "", facets = SearchFacetFilter()) }
        _shellState.update {
            it.copy(
                query = "",
                currentPage = 1,
                isSearching = false,
                isLoadingMore = false,
                revealWindowElapsed = false,
                searchSessionId = nextSessionId,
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
            DefaultResultAction.ASK -> {
                _shellState.update { it.copy(sheetItem = item, sheetFiles = emptyList()) }
                previewSheetFiles(item)
            }
            DefaultResultAction.COPY -> executeMagnetAction(item, MagnetIntentAction.COPY)
            DefaultResultAction.OPEN_DOWNLOADER -> executeMagnetAction(item, MagnetIntentAction.OPEN_DOWNLOADER)
        }
    }

    fun dismissSheet() {
        _shellState.update { it.copy(sheetItem = null, sheetFiles = emptyList()) }
    }

    fun retrySiteSearch(siteId: Long) {
        val site = allRulesFlow.value.firstOrNull { it.id == siteId } ?: return
        val keyword = _filterCriteria.value.activeKeyword
        if (keyword.isBlank()) return
        retryController.retry(site, keyword, _shellState.value.currentPage, _shellState.value.searchSessionId,
            isCurrent = { sessionId, kw, page ->
                _shellState.value.searchSessionId == sessionId && _filterCriteria.value.activeKeyword == kw && _shellState.value.currentPage == page
            },
            rawResults = _rawResults,
            onRunning = { updateSiteState(site, SiteSearchStatus.Running) },
            onSettled = { status ->
                flushPendingReveal(scrollToTop = false); updateSiteState(site, status); recordPassiveHealth(site, status)
            },
        )
    }

    private fun previewSheetFiles(item: AggregatedMagnetItem) = viewModelScope.launch {
        val preview = searchOrchestrator.previewDetailFiles(item, allRulesFlow.value.associateBy { it.id })
        if (_shellState.value.sheetItem?.dedupKey == item.dedupKey) {
            _shellState.update { it.copy(sheetFiles = preview.files) }
        }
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
                flushPendingReveal(scrollToTop = false)
            }
            updateSiteState(site, status)
            recordPassiveHealth(site, status)
        }
    }

    private fun formatOutputMagnet(magnetUri: String): String {
        val s = settingsFlow.value
        return MagnetNormalizer.formatMagnet(
            magnetUri = magnetUri,
            includeDisplayName = s.includeDisplayNameInMagnet,
            appendTrackers = s.appendPublicTrackers,
            customTrackersRaw = s.customTrackers,
            publicTrackersRaw = s.remotePublicTrackers,
        )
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
        val s = settingsFlow.value
        if (!s.passiveHealthTracking) return
        val currentStatus = allRulesFlow.value.firstOrNull { it.id == site.id }?.healthStatus ?: site.healthStatus
        val update = passiveHealthTracker.evaluate(site.id, currentStatus, status, s.passiveFailureThreshold) ?: return
        viewModelScope.launch { siteRuleStore.updateHealth(site.id, update.status, update.latencyMs, update.message) }
    }

    private fun updateSiteState(site: SiteRule, status: SiteSearchStatus) {
        _shellState.update { shell ->
            shell.copy(siteStates = replaceSiteExecutionState(shell.siteStates, site, status))
        }
    }

    companion object {
        const val DEFAULT_BATCH_COALESCE_MS = 60L
    }
}
