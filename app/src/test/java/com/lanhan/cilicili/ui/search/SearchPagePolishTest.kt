package com.lanhan.cilicili.ui.search

import com.lanhan.cilicili.domain.model.SiteExecutionState
import com.lanhan.cilicili.domain.model.SiteRequestDto
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteRuleDto
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchPagePolishTest {

    private fun state(id: Long, name: String, status: SiteSearchStatus): SiteExecutionState =
        SiteExecutionState(
            site = SiteRule.fromDto(
                SiteRuleDto(
                    id = id,
                    name = name,
                    request = SiteRequestDto(
                        mainUrl = "https://example.com/$id",
                        searchUrl = "https://example.com/$id?q=[keyword]",
                    ),
                ),
                sortOrder = id.toInt(),
            ),
            status = status,
        )

    @Test
    fun formatSiteDisplayNameStripsTrailingApiAndRssSuffixes() {
        assertEquals("Torrents-CSV", formatSiteDisplayName("Torrents-CSV API"))
        assertEquals("SolidTorrents", formatSiteDisplayName("SolidTorrents api"))
        assertEquals("BT4G", formatSiteDisplayName("BT4G 磁力 RSS"))
        assertEquals("动漫花园", formatSiteDisplayName("动漫花园 RSS"))
        assertEquals("BT4G", formatSiteDisplayName("BT4G"))
        assertEquals("API", formatSiteDisplayName("API"))
        assertEquals("APIHub", formatSiteDisplayName("APIHub"))
    }

    @Test
    fun filterAndSortSiteChipsHidesUnproductiveSitesAndSortsByHitCount() {
        val input = listOf(
            state(1, "Torrents-CSV API", SiteSearchStatus.Success(count = 1, latencyMs = 200)),
            state(2, "SolidTorrents API", SiteSearchStatus.Failed(reason = "timeout", latencyMs = 3000)),
            state(3, "BT4G", SiteSearchStatus.Success(count = 42, latencyMs = 450)),
            state(4, "EmptySite", SiteSearchStatus.Success(count = 0, latencyMs = 150)),
            state(5, "ShieldSite", SiteSearchStatus.ChallengeRequired("https://cf.example", latencyMs = 600)),
            state(6, "LoadingSite", SiteSearchStatus.Running),
            state(7, "QueuedSite", SiteSearchStatus.Pending),
            state(8, "Nyaa", SiteSearchStatus.Success(count = 12, latencyMs = 300)),
        )

        val visible = filterAndSortSiteChips(input, selectedSiteName = null)
        assertEquals(listOf("BT4G", "Nyaa", "Torrents-CSV API"), visible.map { it.site.name })

        // Selected failed site remains visible so the user can always tap to clear it.
        val withSelectedFailed = filterAndSortSiteChips(input, selectedSiteName = "SolidTorrents API")
        assertEquals(
            listOf("BT4G", "Nyaa", "Torrents-CSV API", "SolidTorrents API"),
            withSelectedFailed.map { it.site.name },
        )
    }

    @Test
    fun sortSiteStatesForDiagnosticsOrdersHitsBeforeChallengesAndFailures() {
        val input = listOf(
            state(1, "FailSlow", SiteSearchStatus.Failed(reason = "err", latencyMs = 5000)),
            state(2, "ZeroFast", SiteSearchStatus.Success(count = 0, latencyMs = 100)),
            state(3, "Pending", SiteSearchStatus.Pending),
            state(4, "Running", SiteSearchStatus.Running),
            state(5, "Shield", SiteSearchStatus.ChallengeRequired("https://cf.example", latencyMs = 300)),
            state(6, "HitFew", SiteSearchStatus.Success(count = 2, latencyMs = 200)),
            state(7, "HitMany", SiteSearchStatus.Success(count = 35, latencyMs = 400)),
            state(8, "FailFast", SiteSearchStatus.Failed(reason = "502", latencyMs = 800)),
        )

        val sorted = sortSiteStatesForDiagnostics(input)
        assertEquals(
            listOf("HitMany", "HitFew", "Shield", "Running", "Pending", "ZeroFast", "FailFast", "FailSlow"),
            sorted.map { it.site.name },
        )
    }

    @Test
    fun formatWrappableTitleInsertsBreakHintsWithoutSplittingDecimals() {
        assertEquals(
            "钢铁侠.\u200BIron.\u200BMan.\u200B2008.2160p.\u200B7.1",
            formatWrappableTitle("钢铁侠.Iron.Man.2008.2160p.7.1"),
        )
        assertEquals(
            "钢铁侠_\u200B铁人_\u200BIron.\u200BMan...",
            formatWrappableTitle("钢铁侠_铁人_Iron.Man..."),
        )
        assertEquals("2026.10", formatWrappableTitle("2026.10"))
    }

    @Test
    fun parseAndFormatUserSizeBoundsAndCustomDateChipsRoundTrip() {
        val kb = 1024L
        val mb = 1024L * kb
        val gb = 1024L * mb
        assertEquals("1.52", sanitizeDecimalInput("1.5.2a"))
        assertEquals(5L * gb, parseSizeInUnit("5", com.lanhan.cilicili.domain.model.SizeUnit.GB))
        assertEquals((1.5 * gb).toLong(), parseSizeInUnit("1.5", com.lanhan.cilicili.domain.model.SizeUnit.GB))
        assertEquals(500L * mb, parseSizeInUnit("500", com.lanhan.cilicili.domain.model.SizeUnit.MB))
        assertEquals(256L * kb, parseSizeInUnit("256", com.lanhan.cilicili.domain.model.SizeUnit.KB))
        assertEquals(null, parseSizeInUnit("  ", com.lanhan.cilicili.domain.model.SizeUnit.GB))
        assertEquals("5G", formatUserSizeBound(5L * gb))
        assertEquals("500M", formatUserSizeBound(500L * mb))
        assertEquals("256K", formatUserSizeBound(256L * kb))

        val startMs = java.time.Instant.parse("2026-01-01T00:00:00Z").toEpochMilli()
        val endMs = java.time.Instant.parse("2026-12-26T23:59:59Z").toEpochMilli()
        val facets = com.lanhan.cilicili.domain.model.SearchFacetFilter(
            secondaryQuery = "4K 中字",
            excludeQuery = "CAM",
            minSizeBytes = 20L * mb,
            maxSizeBytes = 1L * gb,
            startDateMs = startMs,
            endDateMs = endMs,
            selectedSiteNames = setOf("BT4G"),
            multiSourceOnly = true,
            withSeedersOnly = true,
        )
        val saved = listOf(
            com.lanhan.cilicili.domain.model.SavedFilterTerm("4K", isExclude = false, pinned = true),
            com.lanhan.cilicili.domain.model.SavedFilterTerm("CAM", isExclude = true, pinned = false),
        )
        val chips = activeFilterChipLabels(facets, saved)
        assertEquals(7, chips.size)
        assertEquals(Triple("inc:4K", "4K", true), chips.first { it.first == "inc:4K" })
        assertEquals(Triple("exc:CAM", "不含 CAM", false), chips.first { it.first == "exc:CAM" })
        assertEquals("20M–1G", chips.first { it.first == "size" }.second)
        assertEquals("2026-01-01 – 2026-12-26", chips.first { it.first == "date" }.second)

        val cleared = chips.fold(facets) { acc, (key, _, _) -> removeActiveFilterChip(acc, key) }
        assertEquals(0, cleared.activeFacetCount)
        assertEquals(setOf("BT4G"), cleared.selectedSiteNames)
    }
}
