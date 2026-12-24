package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SiteParserRegistryTest {

    @Test
    fun `default registry provides strategy for every SiteSourceType`() {
        val registry = SiteParserRegistry.default()
        for (sourceType in SiteSourceType.entries) {
            assertNotNull("Missing parser for $sourceType", registry.parserFor(sourceType))
        }
    }

    @Test
    fun `custom parser registered later overrides default strategy without modifying orchestrator`() {
        val sentinel = RawSiteResult(
            siteId = 999L,
            siteName = "Custom",
            title = "Override Result",
            sizeText = "1 GB",
            sizeBytes = 1024L * 1024 * 1024,
            dateText = "2026-12-01",
            detailUrl = "",
            magnetUri = "magnet:?xt=urn:btih:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            infoHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
        )
        val customParser = object : SiteResponseParser {
            override val supportedTypes: Set<SiteSourceType> = setOf(SiteSourceType.JSON_API)
            override fun parseSearch(rule: SiteRule, body: String, requestUrl: String): List<RawSiteResult> =
                listOf(sentinel)
        }
        val registry = SiteParserRegistry(
            parsers = listOf(GenericJsonParser, customParser),
            detailParser = HtmlSiteParser,
        )
        val rule = SiteRule(
            id = 999L,
            name = "CustomJson",
            info = "",
            enabled = true,
            sortOrder = 0,
            time = "",
            updateTime = "",
            sourceType = SiteSourceType.JSON_API,
            method = "GET",
            mainUrl = "https://example.org",
            searchUrl = "https://example.org/search?q=[keyword]",
            headers = emptyMap(),
            groupExpr = "",
            titleExpr = "",
            dateExpr = "",
            sizeExpr = "",
            urlExpr = "",
            magnetExpr = "",
        )

        val results = registry.parseSearch(rule, "{}", "https://example.org/search?q=test")
        assertEquals(listOf(sentinel), results)
    }

    @Test
    fun `siteRule host resolves urls with bracket and brace placeholders`() {
        val rule = SiteRule(
            id = 1001L,
            name = "PlaceholderHost",
            info = "",
            enabled = true,
            sortOrder = 0,
            time = "",
            updateTime = "",
            sourceType = SiteSourceType.HTML,
            method = "GET",
            mainUrl = "https://fallback.example",
            searchUrl = "https://search.example.org/s?q=[keyword]&p={page}",
            headers = emptyMap(),
            groupExpr = "",
            titleExpr = "",
            dateExpr = "",
            sizeExpr = "",
            urlExpr = "",
            magnetExpr = "",
        )
        assertEquals("search.example.org", rule.host)
    }
}
