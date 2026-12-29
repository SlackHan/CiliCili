package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType

/**
 * Strategy interface for parsing search responses of one or more [SiteSourceType]s.
 */
interface SiteResponseParser {
    val supportedTypes: Set<SiteSourceType>

    fun parseSearch(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult>
}

/**
 * Strategy interface for extracting a magnet URI from a two-step detail HTML page.
 */
interface DetailMagnetParser {
    fun parseDetailMagnet(
        rule: SiteRule,
        html: String,
        detailUrl: String,
        title: String? = null,
    ): String?

    fun parseDetailFiles(
        rule: SiteRule,
        html: String,
        detailUrl: String,
    ): List<com.lanhan.cilicili.domain.model.TorrentFileEntry> = emptyList()
}

/**
 * Dispatches search and detail parsing to registered [SiteResponseParser] strategies.
 * Later entries override earlier ones for the same [SiteSourceType], allowing custom
 * extensions or test fakes without modifying core orchestration code.
 */
class SiteParserRegistry(
    parsers: List<SiteResponseParser>,
    private val detailParser: DetailMagnetParser,
) {
    private val parserMap: Map<SiteSourceType, SiteResponseParser> = buildMap {
        parsers.forEach { parser ->
            parser.supportedTypes.forEach { type ->
                put(type, parser)
            }
        }
    }

    fun parserFor(sourceType: SiteSourceType): SiteResponseParser? = parserMap[sourceType]

    fun parseSearch(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult> {
        val parser = parserMap[rule.sourceType]
            ?: error("No SiteResponseParser registered for ${rule.sourceType}")
        return parser.parseSearch(rule, body, requestUrl)
    }

    fun parseDetailMagnet(
        rule: SiteRule,
        html: String,
        detailUrl: String,
        title: String? = null,
    ): String? = detailParser.parseDetailMagnet(rule, html, detailUrl, title)

    fun parseDetailFiles(
        rule: SiteRule,
        html: String,
        detailUrl: String,
    ): List<com.lanhan.cilicili.domain.model.TorrentFileEntry> =
        detailParser.parseDetailFiles(rule, html, detailUrl)

    companion object {
        fun default(): SiteParserRegistry = SiteParserRegistry(
            parsers = listOf(
                HtmlSiteParser,
                ProwlarrJsonParser,
                TorznabXmlParser,
                GenericJsonParser,
                RssXmlParser,
            ),
            detailParser = HtmlSiteParser,
        )
    }
}
