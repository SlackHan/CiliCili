package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.DateRangeFilter
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class SearchFacetFilterTest {

    private val nowMs = Instant.parse("2026-12-26T00:00:00Z").toEpochMilli()
    private val gb = 1024L * 1024L * 1024L

    private fun item(
        id: Long,
        siteName: String,
        title: String,
        hash: String,
        sizeBytes: Long,
        dateText: String,
        seeders: Int? = null,
    ) = RawSiteResult(
        siteId = id,
        siteName = siteName,
        title = title,
        sizeText = "",
        sizeBytes = sizeBytes,
        dateText = dateText,
        detailUrl = "https://example.com/$id/$hash",
        magnetUri = "magnet:?xt=urn:btih:$hash",
        infoHash = hash,
        seeders = seeders,
    )

    private val samples = listOf(
        item(1, "BT4G", "钢铁侠 2008 ULTRAHD Blu-ray 2160p", "1111111111111111111111111111111111111111", 42 * gb, "2026-12-20"),
        item(2, "Nyaa", "Iron Man 1080p BluRay 中字", "2222222222222222222222222222222222222222", 8 * gb, "2026-11-01", seeders = 18),
        item(3, "磁力多", "Iron Man 720p CAM", "3333333333333333333333333333333333333333", 2 * gb, "2024-03-10"),
        item(4, "磁力片", "Iron Man 1080p REMUX", "4444444444444444444444444444444444444444", 0L, ""),
        item(5, "BT4G", "Iron Man Sample", "5555555555555555555555555555555555555555", gb / 2, "2026-12-25"),
    )

    @Test
    fun includeAndExcludeKeywordsWorkWithoutMinusPrefix() {
        val facets = SearchFacetFilter(
            secondaryQuery = "Iron Man",
            excludeQuery = "CAM Sample",
        )
        val processed = SearchResultProcessor.process(
            rawResults = samples,
            activeKeyword = "Iron",
            facets = facets,
            nowMs = nowMs,
        )
        assertEquals(
            setOf(
                "2222222222222222222222222222222222222222",
                "4444444444444444444444444444444444444444",
            ),
            processed.displayed.map { it.infoHash }.toSet(),
        )
        assertEquals(
            processed.displayed.size,
            SearchResultProcessor.countMatchingFacets(processed.relevantItems, facets, nowMs),
        )
    }

    @Test
    fun numericMinMaxByteBoundsExcludeUnknownSizes() {
        val facets = SearchFacetFilter(
            minSizeBytes = 1 * gb,
            maxSizeBytes = 10 * gb,
        )
        val processed = SearchResultProcessor.process(
            rawResults = samples,
            activeKeyword = "Iron",
            facets = facets,
            nowMs = nowMs,
        )
        assertEquals(
            setOf(
                "2222222222222222222222222222222222222222",
                "3333333333333333333333333333333333333333",
            ),
            processed.displayed.map { it.infoHash }.toSet(),
        )
    }

    @Test
    fun dateRangeExcludesMissingDatesAndReportsMissingDateCount() {
        val allProcessed = SearchResultProcessor.process(
            rawResults = samples,
            activeKeyword = "Iron",
            nowMs = nowMs,
        )
        assertEquals(1, allProcessed.missingDateCount)

        val recent = SearchResultProcessor.process(
            rawResults = samples,
            activeKeyword = "Iron",
            facets = SearchFacetFilter(dateRange = DateRangeFilter.LAST_30_DAYS),
            nowMs = nowMs,
        )
        assertEquals(listOf("5555555555555555555555555555555555555555"), recent.displayed.map { it.infoHash })

        val customRange = SearchResultProcessor.process(
            rawResults = samples,
            activeKeyword = "Iron",
            facets = SearchFacetFilter(
                startDateMs = Instant.parse("2026-10-01T00:00:00Z").toEpochMilli(),
                endDateMs = Instant.parse("2026-12-01T23:59:59Z").toEpochMilli(),
            ),
            nowMs = nowMs,
        )
        assertEquals(listOf("2222222222222222222222222222222222222222"), customRange.displayed.map { it.infoHash })
    }
}
