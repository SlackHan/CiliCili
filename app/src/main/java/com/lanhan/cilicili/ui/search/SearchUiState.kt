package com.lanhan.cilicili.ui.search

import androidx.compose.runtime.Immutable
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.SavedFilterTerm
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.model.SiteExecutionState
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.domain.search.ProcessedSearchResults
import com.lanhan.cilicili.domain.search.SearchRevealSnapshot
import com.lanhan.cilicili.domain.search.StabilizedSearchResults

@Immutable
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

@Immutable
data class SiteSignalBar(
    val status: SiteHealthStatus,
    val latencyMs: Long?,
)

@Immutable
data class SearchUiState(
    val query: String = "",
    val activeKeyword: String = "",
    val currentPage: Int = 1,
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isBufferingInitialResults: Boolean = false,
    val pendingNewResultCount: Int = 0,
    val revealWindowElapsed: Boolean = false,
    val revealEpoch: Long = 0L,
    val resolvingDedupKey: String? = null,
    val displayedResults: List<AggregatedMagnetItem> = emptyList(),
    val relevantResults: List<AggregatedMagnetItem> = emptyList(),
    val totalAggregatedCount: Int = 0,
    val missingDateCount: Int = 0,
    val siteStates: List<SiteExecutionState> = emptyList(),
    val sortOption: SortOption = SortOption.RELEVANCE,
    val sortAscending: Boolean = false,
    val searchSessionId: Long = 0L,
    val facets: SearchFacetFilter = SearchFacetFilter(),
    val savedFilterTerms: List<SavedFilterTerm> = emptyList(),
    val minSizeFilter: MinSizeFilter = MinSizeFilter.ALL,
    val secondaryFilterQuery: String = "",
    val selectedSiteName: String? = null,
    val multiSourceOnly: Boolean = false,
    val withSeedersOnly: Boolean = false,
    val hasAnySeeders: Boolean = false,
    val hasAnyMultiSource: Boolean = false,
    val bookmarks: List<Bookmark> = emptyList(),
    val bookmarkedKeys: Set<String> = emptySet(),
    val showBookmarksSheet: Boolean = false,
    val history: List<String> = emptyList(),
    val incognitoMode: Boolean = false,
    val defaultAction: DefaultResultAction = DefaultResultAction.ASK,
    val dohProvider: DohProvider = DohProvider.SYSTEM,
    val downloaderPackage: String = "",
    val resultTitleMaxLines: Int = AppSettings.DEFAULT_RESULT_TITLE_MAX_LINES,
    val showResultDateAlways: Boolean = false,
    val showResultInfoHash: Boolean = false,
    val totalSiteCount: Int = 0,
    val enabledSiteCount: Int = 0,
    val healthySiteCount: Int = 0,
    val signalBars: List<SiteSignalBar> = emptyList(),
    val sheetItem: AggregatedMagnetItem? = null,
    val sheetFiles: List<com.lanhan.cilicili.domain.model.TorrentFileEntry> = emptyList(),
    val cfChallengeTarget: CfChallengeTarget? = null,
    val proxyConfig: com.lanhan.cilicili.domain.model.ProxyConfig = com.lanhan.cilicili.domain.model.ProxyConfig(),
)

internal data class SearchFilterCriteria(
    val activeKeyword: String = "",
    val sortOption: SortOption = SortOption.RELEVANCE,
    val sortAscending: Boolean = false,
    val facets: SearchFacetFilter = SearchFacetFilter(),
)

internal data class SearchShellState(
    val query: String = "",
    val currentPage: Int = 1,
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val revealWindowElapsed: Boolean = false,
    val revealFlushTick: Long = 0L,
    val revealEpoch: Long = 0L,
    val resolvingDedupKey: String? = null,
    val searchSessionId: Long = 0L,
    val siteStates: List<SiteExecutionState> = emptyList(),
    val showBookmarksSheet: Boolean = false,
    val sheetItem: AggregatedMagnetItem? = null,
    val sheetFiles: List<com.lanhan.cilicili.domain.model.TorrentFileEntry> = emptyList(),
    val cfChallengeTarget: CfChallengeTarget? = null,
)

internal data class SiteOverviewSnapshot(
    val totalSiteCount: Int = 0,
    val enabledSiteCount: Int = 0,
    val healthySiteCount: Int = 0,
    val signalBars: List<SiteSignalBar> = emptyList(),
)

internal data class SearchUserData(
    val bookmarks: List<Bookmark> = emptyList(),
    val bookmarkedKeys: Set<String> = emptySet(),
    val history: List<String> = emptyList(),
    val settings: AppSettings = AppSettings(),
)

internal fun replaceSiteExecutionState(
    list: List<SiteExecutionState>,
    site: SiteRule,
    status: SiteSearchStatus,
): List<SiteExecutionState> {
    val idx = list.indexOfFirst { it.site.id == site.id }
    return if (idx >= 0) {
        list.toMutableList().apply { this[idx] = SiteExecutionState(site, status) }
    } else {
        list + SiteExecutionState(site, status)
    }
}

internal fun buildSearchUiState(
    shell: SearchShellState,
    criteria: SearchFilterCriteria,
    stabilized: StabilizedSearchResults,
    siteOverview: SiteOverviewSnapshot,
    userData: SearchUserData,
): SearchUiState {
    val safeStabilized = if (criteria.activeKeyword.isBlank()) {
        StabilizedSearchResults(
            snapshot = SearchRevealSnapshot(sessionId = shell.searchSessionId),
            processed = ProcessedSearchResults(),
            allRelevantResults = emptyList(),
            isBuffering = false,
            pendingNewCount = 0,
        )
    } else {
        stabilized
    }
    val safeResults = safeStabilized.processed
    return SearchUiState(
        query = shell.query,
        activeKeyword = criteria.activeKeyword,
        currentPage = shell.currentPage,
        isSearching = shell.isSearching,
        isLoadingMore = shell.isLoadingMore,
        isBufferingInitialResults = safeStabilized.isBuffering,
        pendingNewResultCount = safeStabilized.pendingNewCount,
        revealWindowElapsed = shell.revealWindowElapsed,
        revealEpoch = shell.revealEpoch,
        resolvingDedupKey = shell.resolvingDedupKey,
        displayedResults = safeResults.displayed,
        relevantResults = safeStabilized.allRelevantResults,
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
        history = userData.history.take(userData.settings.historyLimit),
        incognitoMode = userData.settings.incognitoMode,
        defaultAction = userData.settings.defaultAction,
        dohProvider = userData.settings.dohProvider,
        downloaderPackage = userData.settings.downloaderPackage,
        resultTitleMaxLines = userData.settings.resultTitleMaxLines,
        showResultDateAlways = userData.settings.showResultDateAlways,
        showResultInfoHash = userData.settings.showResultInfoHash,
        totalSiteCount = siteOverview.totalSiteCount,
        enabledSiteCount = siteOverview.enabledSiteCount,
        healthySiteCount = siteOverview.healthySiteCount,
        signalBars = siteOverview.signalBars,
        sheetItem = shell.sheetItem,
        sheetFiles = shell.sheetFiles,
        cfChallengeTarget = shell.cfChallengeTarget,
        proxyConfig = userData.settings.proxyConfig,
    )
}

internal fun buildSiteOverviewSnapshot(allRules: List<SiteRule>): SiteOverviewSnapshot {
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

    return SiteOverviewSnapshot(
        totalSiteCount = allRules.size,
        enabledSiteCount = allRules.count { it.enabled },
        healthySiteCount = allRules.count { it.healthStatus == SiteHealthStatus.OK },
        signalBars = signalSample,
    )
}
