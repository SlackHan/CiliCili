package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.formatDateLabel
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.isHttpUrl
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.isNavigableUrl
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.parseTorznabAttrs
import org.jsoup.Jsoup
import org.jsoup.parser.Parser

/**
 * Parses Torznab/Newznab XML feed responses.
 */
object TorznabXmlParser : SiteResponseParser {
    override val supportedTypes: Set<SiteSourceType> = setOf(SiteSourceType.TORZNAB)

    override fun parseSearch(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()
        val doc = Jsoup.parse(trimmed, requestUrl, Parser.xmlParser())

        doc.selectFirst("error")?.let { err ->
            val code = err.attr("code").trim()
            val desc = err.attr("description").trim().ifBlank { err.text().trim() }
            val msg = listOfNotNull(
                code.takeIf { it.isNotBlank() }?.let { "($it)" },
                desc.takeIf { it.isNotBlank() },
            ).joinToString(" ")
            throw IllegalStateException("Torznab 错误${if (msg.isNotBlank()) ": $msg" else ""}")
        }

        val items = doc.select("item")
        if (items.isEmpty()) return emptyList()

        val results = ArrayList<RawSiteResult>(items.size)
        for (item in items) {
            val title = item.selectFirst("title")?.text()?.trim().orEmpty()
            if (title.isBlank()) continue

            val torznabAttrs = parseTorznabAttrs(item)
            val enclosure = item.selectFirst("enclosure")
            val enclosureUrl = enclosure?.attr("url")?.trim().orEmpty()
            val link = item.selectFirst("link")?.text()?.trim().orEmpty()
            val guid = item.selectFirst("guid")?.text()?.trim().orEmpty()
            val comments = item.selectFirst("comments")?.text()?.trim().orEmpty()

            val sizeBytes = listOfNotNull(
                item.selectFirst("size")?.text()?.trim()?.toLongOrNull(),
                torznabAttrs["size"]?.toLongOrNull(),
                enclosure?.attr("length")?.trim()?.toLongOrNull(),
            ).firstOrNull { it > 0L } ?: -1L
            val sizeText = SizeParser.formatBytes(sizeBytes)

            val dateText = formatDateLabel(item.selectFirst("pubDate")?.text()?.trim().orEmpty())
            val seeders = torznabAttrs["seeders"]?.toIntOrNull()

            val indexerTag = item.selectFirst("prowlarrindexer, jackettindexer")?.text()?.trim().orEmpty()
            val sourceName = if (indexerTag.isNotBlank()) "${rule.name} · $indexerTag" else rule.name

            val normalized = listOfNotNull(
                torznabAttrs["magneturl"],
                torznabAttrs["infohash"],
                enclosureUrl,
                link,
                guid,
            ).firstNotNullOfOrNull { candidate ->
                MagnetNormalizer.normalize(candidate, title)
            }

            val fallbackDetailUrl = listOf(enclosureUrl, link, comments, guid)
                .asSequence()
                .map { it.trim() }
                .filter { isNavigableUrl(it) }
                .map { UrlResolver.resolveUrl(rule.mainUrl, requestUrl, it) }
                .firstOrNull { isHttpUrl(it) }
                .orEmpty()

            results.add(
                RawSiteResult(
                    siteId = rule.id,
                    siteName = sourceName,
                    title = title,
                    sizeText = sizeText,
                    sizeBytes = sizeBytes,
                    dateText = dateText,
                    detailUrl = fallbackDetailUrl,
                    magnetUri = normalized?.magnetUri,
                    infoHash = normalized?.infoHash,
                    seeders = seeders,
                    categories = IndexerCategoryParser.fromTorznab(item, torznabAttrs),
                ),
            )
        }
        return results
    }
}
