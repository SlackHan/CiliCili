package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.model.SortOption

/**
 * Snapshot state tracking whether the current search session is still buffering its initial
 * reveal window or has locked row positions against mid-read jumping.
 */
data class SearchRevealSnapshot(
    val sessionId: Long = 0L,
    val revealed: Boolean = false,
    val forceReveal: Boolean = false,
    val lockedOrderKeys: List<String> = emptyList(),
)

data class StabilizedSearchResults(
    val snapshot: SearchRevealSnapshot,
    val processed: ProcessedSearchResults,
    val allRelevantResults: List<AggregatedMagnetItem>,
    val isBuffering: Boolean,
    val pendingNewCount: Int,
)

/**
 * Pure coordinator implementing bounded-window initial reveal (`Scheme C`):
 * - Buffers incoming fast sites behind the skeleton until either all sites complete or the
 *   reveal window elapses with at least one relevant item.
 * - When `revealWindowMs <= 0L` (instant streaming mode), every incoming batch merges and updates
 *   `displayed` immediately with zero row locking and zero pending-pill queueing.
 * - Once revealed with a positive window, locks row ordering so late duplicate InfoHash hits
 *   silently enrich badges, seeders, and magnets in place while brand-new relevant items wait
 *   behind a manual pill.
 * - Explicit user actions (sort/filter change, tapping the pill, CF verification, next page)
 *   set `forceReveal = true` to merge and sort cleanly in one pass.
 */
object SearchRevealCoordinator {

    const val DEFAULT_REVEAL_WINDOW_MS = 1800L

    fun evaluate(
        rawResults: List<RawSiteResult>,
        activeKeyword: String,
        sortOption: SortOption,
        sortAscending: Boolean,
        facets: SearchFacetFilter,
        snapshot: SearchRevealSnapshot,
        isSearching: Boolean,
        windowElapsed: Boolean,
        revealWindowMs: Long,
        strictRelevanceFilter: Boolean = true,
        nsfwSafeMode: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): StabilizedSearchResults {
        if (activeKeyword.isBlank()) {
            return StabilizedSearchResults(
                snapshot = snapshot,
                processed = ProcessedSearchResults(),
                allRelevantResults = emptyList(),
                isBuffering = false,
                pendingNewCount = 0,
            )
        }

        val streamingImmediate = revealWindowMs <= 0L
        val immediate = streamingImmediate || snapshot.forceReveal
        if (rawResults.isEmpty()) {
            val buffering = !immediate && isSearching
            return StabilizedSearchResults(
                snapshot = if (isSearching) {
                    snapshot.copy(revealed = false, lockedOrderKeys = emptyList())
                } else {
                    snapshot.copy(revealed = true, forceReveal = false, lockedOrderKeys = emptyList())
                },
                processed = ProcessedSearchResults(),
                allRelevantResults = emptyList(),
                isBuffering = buffering,
                pendingNewCount = 0,
            )
        }

        val full = SearchResultProcessor.process(
            rawResults = rawResults,
            activeKeyword = activeKeyword,
            sortOption = sortOption,
            sortAscending = sortAscending,
            facets = facets,
            strictRelevanceFilter = strictRelevanceFilter,
            nsfwSafeMode = nsfwSafeMode,
            nowMs = nowMs,
        )

        if (streamingImmediate) {
            return StabilizedSearchResults(
                snapshot = SearchRevealSnapshot(
                    sessionId = snapshot.sessionId,
                    revealed = true,
                    forceReveal = false,
                    lockedOrderKeys = emptyList(),
                ),
                processed = full,
                allRelevantResults = full.relevantItems,
                isBuffering = false,
                pendingNewCount = 0,
            )
        }

        if (!snapshot.revealed || snapshot.forceReveal) {
            val canRevealNow = immediate ||
                !isSearching ||
                (windowElapsed && full.totalRelevantCount > 0)
            return if (canRevealNow) {
                val lockedKeys = full.displayed.map { it.dedupKey }
                StabilizedSearchResults(
                    snapshot = SearchRevealSnapshot(
                        sessionId = snapshot.sessionId,
                        revealed = true,
                        forceReveal = false,
                        lockedOrderKeys = lockedKeys,
                    ),
                    processed = full,
                    allRelevantResults = full.relevantItems,
                    isBuffering = false,
                    pendingNewCount = 0,
                )
            } else {
                StabilizedSearchResults(
                    snapshot = snapshot,
                    processed = ProcessedSearchResults(
                        totalRelevantCount = full.totalRelevantCount,
                        hasAnySeeders = full.hasAnySeeders,
                        hasAnyMultiSource = full.hasAnyMultiSource,
                        missingDateCount = full.missingDateCount,
                    ),
                    allRelevantResults = full.relevantItems,
                    isBuffering = true,
                    pendingNewCount = 0,
                )
            }
        }

        // Revealed & locked: preserve exact row order while enriching existing rows in place.
        val displayedByKey = full.displayed.associateBy { it.dedupKey }
        val lockedKeySet = snapshot.lockedOrderKeys.toHashSet()
        val stableDisplayed = snapshot.lockedOrderKeys.mapNotNull { displayedByKey[it] }
        val pendingNewCount = full.displayed.count { it.dedupKey !in lockedKeySet }

        return StabilizedSearchResults(
            snapshot = snapshot,
            processed = full.copy(displayed = stableDisplayed),
            allRelevantResults = full.relevantItems,
            isBuffering = false,
            pendingNewCount = pendingNewCount,
        )
    }
}
