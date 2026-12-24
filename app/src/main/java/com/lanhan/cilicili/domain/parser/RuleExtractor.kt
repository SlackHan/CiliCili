package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteRule
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Facade providing URL template expansion and delegating response/detail parsing
 * to [SiteParserRegistry] strategies.
 */
object RuleExtractor {

    private const val API_PAGE_SIZE = 50
    private val defaultRegistry: SiteParserRegistry = SiteParserRegistry.default()

    /**
     * Expands `[keyword]`, `[page]`, and `[offset]` placeholders in [SiteRule.searchUrl].
     */
    fun buildSearchUrl(rule: SiteRule, keyword: String, page: Int): String {
        val encodedKeyword = URLEncoder.encode(keyword.trim(), StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        val offset = (page - 1).coerceAtLeast(0) * API_PAGE_SIZE
        return rule.searchUrl
            .replace("[keyword]", encodedKeyword)
            .replace("[page]", page.toString())
            .replace("[offset]", offset.toString())
    }

    /**
     * Dispatches parsing of a search response body according to [SiteRule.sourceType].
     */
    fun parseSearchResponse(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult> = defaultRegistry.parseSearch(rule, body, requestUrl)

    /**
     * Parses HTML search result page [html] into [RawSiteResult] items using [rule].
     */
    fun parseSearchPage(
        rule: SiteRule,
        html: String,
        requestUrl: String,
    ): List<RawSiteResult> = HtmlSiteParser.parseSearch(rule, html, requestUrl)

    /**
     * Parses a detail page [html] for a magnet URI using [rule.magnetExpr] with fallback scanning.
     */
    fun parseDetailMagnet(
        rule: SiteRule,
        html: String,
        detailUrl: String,
        title: String? = null,
    ): String? = defaultRegistry.parseDetailMagnet(rule, html, detailUrl, title)

    internal fun resolveUrl(mainUrl: String, requestUrl: String, raw: String): String =
        UrlResolver.resolveUrl(mainUrl, requestUrl, raw)
}
