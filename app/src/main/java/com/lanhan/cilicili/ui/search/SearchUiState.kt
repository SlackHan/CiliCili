package com.lanhan.cilicili.ui.search

import androidx.compose.runtime.Immutable
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.SavedFilterTerm
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.model.SiteExecutionState
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SortOption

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
    val totalSiteCount: Int = 0,
    val enabledSiteCount: Int = 0,
    val healthySiteCount: Int = 0,
    val signalBars: List<SiteSignalBar> = emptyList(),
    val sheetItem: AggregatedMagnetItem? = null,
    val cfChallengeTarget: CfChallengeTarget? = null,
)
