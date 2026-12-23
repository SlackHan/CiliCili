package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteSourceRef
import com.lanhan.cilicili.domain.model.SortOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class SearchResultProcessorTest {

    @Test
    fun `parseDateSortKey parses ISO, slash, Chinese relative, and English relative dates`() {
        val nowMs = LocalDateTime.of(2026, 12, 22, 12, 0, 0)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()

        val iso = SearchResultProcessor.parseDateSortKey("2026-12-20", nowMs)
        val slash = SearchResultProcessor.parseDateSortKey("2026/12/21 08:30", nowMs)
        val twoHoursAgoCn = SearchResultProcessor.parseDateSortKey("2小时前", nowMs)
        val threeDaysAgoEn = SearchResultProcessor.parseDateSortKey("3 days ago", nowMs)
        val twoMonthsAgoEn = SearchResultProcessor.parseDateSortKey("2 months ago", nowMs)
        val oneYearAgoEn = SearchResultProcessor.parseDateSortKey("1 year ago", nowMs)
        val justNowEn = SearchResultProcessor.parseDateSortKey("just now", nowMs)
        val yesterdayCn = SearchResultProcessor.parseDateSortKey("昨天", nowMs)

        assertNotNull(iso)
        assertNotNull(slash)
        assertNotNull(twoHoursAgoCn)
        assertNotNull(threeDaysAgoEn)
        assertNotNull(twoMonthsAgoEn)
        assertNotNull(oneYearAgoEn)
        assertNotNull(justNowEn)
        assertNotNull(yesterdayCn)
        assertNull(SearchResultProcessor.parseDateSortKey("", nowMs))
        assertNull(SearchResultProcessor.parseDateSortKey("unknown-date", nowMs))

        assertTrue(justNowEn!! > twoHoursAgoCn!!)
        assertTrue(twoHoursAgoCn > slash!!)
        assertTrue(slash > iso!!)
        assertTrue(iso > threeDaysAgoEn!!)
        assertTrue(threeDaysAgoEn > twoMonthsAgoEn!!)
        assertTrue(twoMonthsAgoEn > oneYearAgoEn!!)
        assertTrue(yesterdayCn!! < twoHoursAgoCn)
    }

    @Test
    fun `DATE_DESC sorts mixed relative and ISO dates chronologically and places unparseable before blank`() {
        val nowMs = LocalDateTime.of(2026, 12, 22, 12, 0, 0)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()

        val items = listOf(
            item("older_iso", "2026-12-10"),
            item("blank_date", ""),
            item("unparseable_non_empty", "TBA"),
            item("two_hours_ago", "2小时前"),
            item("five_days_ago_en", "5 days ago"),
            item("two_months_ago_en", "2 months ago"),
            item("newer_iso", "2026-12-20"),
        )

        val desc = SearchResultProcessor.filterAndSortResults(
            items = items,
            sortOption = SortOption.DATE_DESC,
            sortAscending = false,
            nowMs = nowMs,
        )
        assertEquals(
            listOf(
                "two_hours_ago",
                "newer_iso",
                "five_days_ago_en",
                "older_iso",
                "two_months_ago_en",
                "unparseable_non_empty",
                "blank_date",
            ),
            desc.map { it.dedupKey },
        )

        val asc = SearchResultProcessor.filterAndSortResults(
            items = items,
            sortOption = SortOption.DATE_DESC,
            sortAscending = true,
            nowMs = nowMs,
        )
        assertEquals(
            listOf(
                "two_months_ago_en",
                "older_iso",
                "five_days_ago_en",
                "newer_iso",
                "two_hours_ago",
                "unparseable_non_empty",
                "blank_date",
            ),
            asc.map { it.dedupKey },
        )
    }

    @Test
    fun `process aggregates deduplicates and computes totalRelevantCount in a single pass`() {
        val raw = listOf(
            RawSiteResult(
                siteId = 1L,
                siteName = "SiteA",
                title = "Ubuntu 24.04 LTS",
                sizeText = "5.0 GB",
                sizeBytes = 5_000_000_000L,
                dateText = "2026-12-20",
                detailUrl = "",
                magnetUri = "magnet:?xt=urn:btih:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                infoHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                seeders = 100,
            ),
            RawSiteResult(
                siteId = 2L,
                siteName = "SiteB",
                title = "Ubuntu 24.04 LTS Desktop",
                sizeText = "5.0 GB",
                sizeBytes = 5_000_000_000L,
                dateText = "2026-12-20",
                detailUrl = "",
                magnetUri = "magnet:?xt=urn:btih:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                infoHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                seeders = 200,
            ),
            RawSiteResult(
                siteId = 3L,
                siteName = "NoiseSite",
                title = "Completely Unrelated Top100 Movie",
                sizeText = "2.0 GB",
                sizeBytes = 2_000_000_000L,
                dateText = "2026-12-21",
                detailUrl = "",
                magnetUri = "magnet:?xt=urn:btih:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
                infoHash = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
                seeders = 9000,
            ),
        )

        val processed = SearchResultProcessor.process(
            rawResults = raw,
            activeKeyword = "ubuntu",
            secondaryQuery = "desktop",
        )
        assertEquals(1, processed.totalRelevantCount)
        assertEquals(1, processed.displayed.size)
        assertEquals(2, processed.displayed.first().sources.size)
    }

    private fun item(key: String, dateText: String): AggregatedMagnetItem = AggregatedMagnetItem(
        dedupKey = key,
        infoHash = null,
        title = "Item $key",
        sizeText = "1 GB",
        sizeBytes = 1_000_000_000L,
        dateText = dateText,
        magnetUri = null,
        sources = listOf(SiteSourceRef(1L, "Test", "", null)),
        seeders = 10,
    )
}
