package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.SortOption

/**
 * Compatibility facade delegating scoring, filtering, and sorting to [SearchResultProcessor].
 */
object SearchRankingEngine {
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
