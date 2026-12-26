package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.testutil.testSiteRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRevealCoordinatorTest {

    private fun raw(
        siteId: Long,
        siteName: String,
        title: String,
        hash: String,
        seeders: Int? = null,
    ) = RawSiteResult(
        siteId = siteId,
        siteName = siteName,
        title = title,
        sizeText = "2 GB",
        sizeBytes = 2L * 1024 * 1024 * 1024,
        dateText = "2026-01-01",
        detailUrl = "https://site$siteId.example/$hash",
        magnetUri = "magnet:?xt=urn:btih:$hash",
        infoHash = hash,
        seeders = seeders,
    )

    @Test
    fun buffersUntilWindowElapsesWithHitsThenLocksOrder() {
        val h1 = "1111111111111111111111111111111111111111"
        val h2 = "2222222222222222222222222222222222222222"
        val firstBatch = listOf(raw(1L, "FastA", "Iron Man 1080p", h1, seeders = 5))

        // Before reveal window elapses, keep buffering with empty displayed list.
        val buffering = SearchRevealCoordinator.evaluate(
            rawResults = firstBatch,
            activeKeyword = "Iron Man",
            sortOption = SortOption.RELEVANCE,
            sortAscending = false,
            facets = SearchFacetFilter(),
            snapshot = SearchRevealSnapshot(sessionId = 1L),
            isSearching = true,
            windowElapsed = false,
            revealWindowMs = 1800L,
        )
        assertTrue(buffering.isBuffering)
        assertTrue(buffering.processed.displayed.isEmpty())
        assertFalse(buffering.snapshot.revealed)

        // When window elapses with relevant hits, reveal once and lock row order.
        val revealed = SearchRevealCoordinator.evaluate(
            rawResults = firstBatch + raw(2L, "FastB", "Iron Man 2008", h2, seeders = 1),
            activeKeyword = "Iron Man",
            sortOption = SortOption.RELEVANCE,
            sortAscending = false,
            facets = SearchFacetFilter(),
            snapshot = buffering.snapshot,
            isSearching = true,
            windowElapsed = true,
            revealWindowMs = 1800L,
        )
        assertFalse(revealed.isBuffering)
        assertTrue(revealed.snapshot.revealed)
        assertEquals(listOf(h1, h2), revealed.processed.displayed.map { it.dedupKey })
        assertEquals(0, revealed.pendingNewCount)
    }

    @Test
    fun keepsSkeletonWhenWindowElapsesWithZeroHitsUntilFirstHitArrives() {
        val h1 = "1111111111111111111111111111111111111111"
        val onlyJunk = listOf(raw(1L, "Junk", "Unrelated Top 100", h1))

        val stillBuffering = SearchRevealCoordinator.evaluate(
            rawResults = onlyJunk,
            activeKeyword = "Iron Man",
            sortOption = SortOption.RELEVANCE,
            sortAscending = false,
            facets = SearchFacetFilter(),
            snapshot = SearchRevealSnapshot(sessionId = 1L),
            isSearching = true,
            windowElapsed = true,
            revealWindowMs = 1800L,
        )
        assertTrue(stillBuffering.isBuffering)
        assertFalse(stillBuffering.snapshot.revealed)

        // Once search completes with zero relevant hits, reveal empty state cleanly.
        val finishedEmpty = SearchRevealCoordinator.evaluate(
            rawResults = onlyJunk,
            activeKeyword = "Iron Man",
            sortOption = SortOption.RELEVANCE,
            sortAscending = false,
            facets = SearchFacetFilter(),
            snapshot = stillBuffering.snapshot,
            isSearching = false,
            windowElapsed = true,
            revealWindowMs = 1800L,
        )
        assertFalse(finishedEmpty.isBuffering)
        assertTrue(finishedEmpty.snapshot.revealed)
        assertTrue(finishedEmpty.processed.displayed.isEmpty())
    }

    @Test
    fun lateDuplicateEnrichesInPlaceWithoutReorderingAndNewHitsQueueBehindPill() {
        val h1 = "1111111111111111111111111111111111111111"
        val h2 = "2222222222222222222222222222222222222222"
        val h3 = "3333333333333333333333333333333333333333"
        val hJunk = "4444444444444444444444444444444444444444"

        val initial = listOf(
            raw(1L, "SiteA", "Iron Man 1080p", h1, seeders = 50),
            raw(1L, "SiteA", "Iron Man 720p", h2, seeders = 2),
        )
        val revealed = SearchRevealCoordinator.evaluate(
            rawResults = initial,
            activeKeyword = "Iron Man",
            sortOption = SortOption.RELEVANCE,
            sortAscending = false,
            facets = SearchFacetFilter(),
            snapshot = SearchRevealSnapshot(sessionId = 1L),
            isSearching = true,
            windowElapsed = true,
            revealWindowMs = 1800L,
        )
        assertEquals(listOf(h1, h2), revealed.processed.displayed.map { it.dedupKey })

        // Slow site brings duplicate h2 with huge seeders (+1 source), new relevant h3, and junk.
        val expandedRaw = initial + listOf(
            raw(2L, "SlowB", "Iron Man 720p", h2, seeders = 500),
            raw(2L, "SlowB", "Iron Man 4K Remux", h3, seeders = 900),
            raw(2L, "SlowB", "Completely Unrelated", hJunk, seeders = 999),
        )
        val locked = SearchRevealCoordinator.evaluate(
            rawResults = expandedRaw,
            activeKeyword = "Iron Man",
            sortOption = SortOption.RELEVANCE,
            sortAscending = false,
            facets = SearchFacetFilter(),
            snapshot = revealed.snapshot,
            isSearching = false,
            windowElapsed = true,
            revealWindowMs = 1800L,
        )

        // Exact row order preserved (h1 stays above h2); h2 enriched to 2 sources in place.
        assertEquals(listOf(h1, h2), locked.processed.displayed.map { it.dedupKey })
        assertEquals(2, locked.processed.displayed[1].sources.size)
        assertEquals(500, locked.processed.displayed[1].seeders)
        // Only h3 counts toward the pill (junk excluded).
        assertEquals(1, locked.pendingNewCount)

        // Explicit flush merges and re-sorts cleanly.
        val flushed = SearchRevealCoordinator.evaluate(
            rawResults = expandedRaw,
            activeKeyword = "Iron Man",
            sortOption = SortOption.RELEVANCE,
            sortAscending = false,
            facets = SearchFacetFilter(),
            snapshot = locked.snapshot.copy(forceReveal = true),
            isSearching = false,
            windowElapsed = true,
            revealWindowMs = 1800L,
        )
        // Explicit flush merges h3 and lets dual-source enriched h2 rise to #1 under RELEVANCE.
        assertEquals(0, flushed.pendingNewCount)
        assertEquals(3, flushed.processed.displayed.size)
        assertEquals(h2, flushed.processed.displayed.first().dedupKey)
    }

    @Test
    fun orderSitesByPriorityDispatchesFastHealthySitesFirst() {
        val dead = testSiteRule(id = 1L, name = "Dead", healthStatus = SiteHealthStatus.NETWORK_ERROR).copy(lastLatencyMs = 5000L, sortOrder = 0)
        val cf = testSiteRule(id = 2L, name = "Cf", healthStatus = SiteHealthStatus.CF_CHALLENGE).copy(lastLatencyMs = 800L, sortOrder = 1)
        val unknown = testSiteRule(id = 3L, name = "Unknown", healthStatus = SiteHealthStatus.UNKNOWN).copy(lastLatencyMs = null, sortOrder = 2)
        val slowOk = testSiteRule(id = 4L, name = "SlowOk", healthStatus = SiteHealthStatus.OK).copy(lastLatencyMs = 1500L, sortOrder = 3)
        val fastOk = testSiteRule(id = 5L, name = "FastOk", healthStatus = SiteHealthStatus.OK).copy(lastLatencyMs = 600L, sortOrder = 4)

        val ordered = SearchOrchestrator.orderSitesByPriority(listOf(dead, cf, unknown, slowOk, fastOk))
        assertEquals(
            listOf("FastOk", "SlowOk", "Unknown", "Cf", "Dead"),
            ordered.map { it.name },
        )
    }

    @Test
    fun instantStreamingModeNeverLocksOrQueuesNewHitsBehindPill() {
        val h1 = "1111111111111111111111111111111111111111"
        val h2 = "2222222222222222222222222222222222222222"
        val h3 = "3333333333333333333333333333333333333333"

        val batch1 = listOf(raw(1L, "FastA", "Crayon Shin-chan 01", h1, seeders = 10))
        val step1 = SearchRevealCoordinator.evaluate(
            rawResults = batch1,
            activeKeyword = "Crayon",
            sortOption = SortOption.RELEVANCE,
            sortAscending = false,
            facets = SearchFacetFilter(),
            snapshot = SearchRevealSnapshot(sessionId = 1L),
            isSearching = true,
            windowElapsed = false,
            revealWindowMs = 0L,
        )
        assertFalse(step1.isBuffering)
        assertEquals(0, step1.pendingNewCount)
        assertEquals(listOf(h1), step1.processed.displayed.map { it.dedupKey })

        val batch2 = batch1 + listOf(
            raw(2L, "SlowB", "Crayon Shin-chan 02", h2, seeders = 200),
            raw(3L, "SlowC", "Crayon Shin-chan 03", h3, seeders = 50),
        )
        val step2 = SearchRevealCoordinator.evaluate(
            rawResults = batch2,
            activeKeyword = "Crayon",
            sortOption = SortOption.RELEVANCE,
            sortAscending = false,
            facets = SearchFacetFilter(),
            snapshot = step1.snapshot,
            isSearching = true,
            windowElapsed = false,
            revealWindowMs = 0L,
        )
        assertFalse(step2.isBuffering)
        assertEquals(0, step2.pendingNewCount)
        assertEquals(3, step2.processed.displayed.size)
        assertEquals(h2, step2.processed.displayed.first().dedupKey)
    }
}
