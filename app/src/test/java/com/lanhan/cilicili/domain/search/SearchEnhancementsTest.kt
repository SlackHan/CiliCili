package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SortOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEnhancementsTest {

    private val hashA = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    private val hashB = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
    private val hashC = "cccccccccccccccccccccccccccccccccccccccc"

    private fun raw(
        siteId: Long,
        siteName: String,
        title: String,
        hash: String,
        detailUrl: String,
        sizeGb: Long,
        seeders: Int? = null,
    ) = RawSiteResult(
        siteId = siteId,
        siteName = siteName,
        title = title,
        sizeText = "${sizeGb}.00 GB",
        sizeBytes = sizeGb * 1024L * 1024L * 1024L,
        dateText = "2026-10-28",
        detailUrl = detailUrl,
        magnetUri = "magnet:?xt=urn:btih:$hash",
        infoHash = hash,
        seeders = seeders,
    )

    @Test
    fun aggregateDeduplicatesSameSiteUrlsWhilePreservingDistinctIndexers() {
        val merged = SearchOrchestrator.aggregateAndDeduplicate(
            listOf(
                raw(10027, "磁力多", "Iron Man", hashA, "https://cili.example/1", 10),
                raw(10027, "磁力多", "Iron Man 1080p", hashA, "https://cili.example/2", 10),
                raw(20001, "Prowlarr · 1337x", "Iron Man", hashB, "https://p.example/1", 10),
                raw(20001, "Prowlarr · Nyaa", "Iron Man", hashB, "https://p.example/2", 10),
            ),
        )

        val itemA = merged.first { it.infoHash == hashA }
        assertEquals(1, itemA.sources.size)
        val itemB = merged.first { it.infoHash == hashB }
        assertEquals(2, itemB.sources.size)
    }

    @Test
    fun multiSourceAndSeedersFiltersAndSortWorkWithAvailabilityFlags() {
        val rawItems = listOf(
            raw(1, "SiteA", "Iron Man 4K", hashA, "https://a/1", 25, seeders = 0),
            raw(2, "SiteB", "Iron Man 4K", hashA, "https://b/1", 25, seeders = null),
            raw(3, "SiteC", "Iron Man Remux", hashB, "https://c/1", 8, seeders = 42),
            raw(4, "SiteA", "Iron Man Mini", hashC, "https://a/2", 2, seeders = null),
        )

        val multi = SearchResultProcessor.process(
            rawResults = rawItems,
            activeKeyword = "Iron Man",
            multiSourceOnly = true,
            sortOption = SortOption.MULTI_SOURCE_DESC,
        )
        assertTrue(multi.hasAnyMultiSource)
        assertTrue(multi.hasAnySeeders)
        assertEquals(listOf(hashA), multi.displayed.map { it.infoHash })

        val seeded = SearchResultProcessor.process(
            rawResults = rawItems,
            activeKeyword = "Iron Man",
            withSeedersOnly = true,
        )
        // Filters out null and zero-seeder entries while keeping toggle visible.
        assertTrue(seeded.hasAnySeeders)
        assertEquals(listOf(hashB), seeded.displayed.map { it.infoHash })

        val large = SearchResultProcessor.process(
            rawResults = rawItems,
            activeKeyword = "Iron Man",
            minSizeFilter = MinSizeFilter.OVER_20_GB,
        )
        assertEquals(listOf(hashA), large.displayed.map { it.infoHash })

        val noSeeders = SearchResultProcessor.process(
            rawResults = listOf(raw(1, "SiteA", "Iron Man", hashC, "https://a/3", 2, seeders = null)),
            activeKeyword = "Iron Man",
        )
        assertFalse(noSeeders.hasAnySeeders)
        assertFalse(noSeeders.hasAnyMultiSource)
    }
}
