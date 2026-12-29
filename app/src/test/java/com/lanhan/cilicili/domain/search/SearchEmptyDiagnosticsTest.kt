package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.EmptyResultKind
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.port.FetchResult
import com.lanhan.cilicili.testutil.FakeSiteFetcher
import com.lanhan.cilicili.testutil.testSiteRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEmptyDiagnosticsTest {
    @Test
    fun `http 200 empty json array is genuine no results`() = runTest {
        val site = testSiteRule(sourceType = SiteSourceType.JSON_API).copy(groupExpr = "$")
        val orchestrator = SearchOrchestrator(
            fetcher = FakeSiteFetcher { _, url ->
                FetchResult.Success(html = "[]", finalUrl = url, latencyMs = 12L)
            },
        )
        val (status, items) = orchestrator.searchSingleSite(site, "ubuntu")
        assertTrue(items.isEmpty())
        val success = status as SiteSearchStatus.Success
        assertEquals(0, success.count)
        assertEquals(EmptyResultKind.NO_RESULTS, success.emptyKind)
    }

    @Test
    fun `http 200 unstructured html is suspected parse breakage`() = runTest {
        val site = testSiteRule(sourceType = SiteSourceType.HTML).copy(groupExpr = "css:tr.item")
        val orchestrator = SearchOrchestrator(
            fetcher = FakeSiteFetcher { _, url ->
                FetchResult.Success(html = "<html><body>login required</body></html>", finalUrl = url, latencyMs = 9L)
            },
        )
        val (status, items) = orchestrator.searchSingleSite(site, "ubuntu")
        assertTrue(items.isEmpty())
        val success = status as SiteSearchStatus.Success
        assertEquals(EmptyResultKind.PARSE_SUSPECTED, success.emptyKind)
    }
}
