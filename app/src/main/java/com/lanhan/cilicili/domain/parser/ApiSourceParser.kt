package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteRule

/**
 * Backward-compatible facade delegating structured API parsing to dedicated
 * [SiteResponseParser] strategy implementations.
 */
object ApiSourceParser {

    fun parseProwlarrJson(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult> = ProwlarrJsonParser.parseSearch(rule, body, requestUrl)

    fun parseTorznabXml(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult> = TorznabXmlParser.parseSearch(rule, body, requestUrl)

    fun parseGenericJson(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult> = GenericJsonParser.parseSearch(rule, body, requestUrl)

    fun parseRssXml(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult> = RssXmlParser.parseSearch(rule, body, requestUrl)

    internal fun formatDateLabel(raw: String): String = ApiParserHelpers.formatDateLabel(raw)
}
