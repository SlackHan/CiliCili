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
 * Parses standard RSS/Atom feeds including Nyaa and `<torrent>` namespace extensions.
 */
object RssXmlParser : SiteResponseParser {
    override val supportedTypes: Set<SiteSourceType> = setOf(SiteSourceType.RSS)

    override fun parseSearch(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()
        val doc = Jsoup.parse(trimmed, requestUrl, Parser.xmlParser())

        val items = doc.select("item").ifEmpty { doc.select("entry") }
        if (items.isEmpty()) return emptyList()

        val results = ArrayList<RawSiteResult>(items.size)
        for (item in items) {
            val title = item.selectFirst("title")?.text()?.trim().orEmpty()
            if (title.isBlank()) continue

            val torznabAttrs = parseTorznabAttrs(item)
            var nyaaSize: String? = null
            var nyaaSeeders: String? = null
            var nyaaInfoHash: String? = null
            var torrentInfoHash: String? = null
            var torrentMagnetUri: String? = null
            var torrentContentLength: String? = null
            var torrentPubDate: String? = null

            for (el in item.children()) {
                val tag = el.tagName().lowercase()
                when (tag) {
                    "nyaa:size" -> nyaaSize = el.text().trim()
                    "nyaa:seeders" -> nyaaSeeders = el.text().trim()
                    "nyaa:infohash" -> nyaaInfoHash = el.text().trim()
                    "torrent" -> {
                        for (child in el.children()) {
                            when (child.tagName().lowercase()) {
                                "infohash" -> torrentInfoHash = child.text().trim()
                                "magneturi" -> torrentMagnetUri = child.text().trim()
                                "contentlength" -> torrentContentLength = child.text().trim()
                                "pubdate" -> torrentPubDate = child.text().trim()
                            }
                        }
                    }
                }
            }

            val enclosure = item.selectFirst("enclosure")
            val enclosureUrl = enclosure?.attr("url")?.trim().orEmpty()
            val enclosureLen = enclosure?.attr("length")?.trim().orEmpty()

            val linkUrls = item.select("link").mapNotNull { el ->
                el.text().trim().ifBlank { el.attr("href").trim() }.takeIf { it.isNotEmpty() }
            }
            val guid = item.selectFirst("guid, id")?.text()?.trim().orEmpty()
            val comments = item.selectFirst("comments")?.text()?.trim().orEmpty()
            val description = item.selectFirst("description, summary, content")?.text()?.trim().orEmpty()

            val sizeCandidates = listOfNotNull(
                item.selectFirst("size")?.text()?.trim(),
                torznabAttrs["size"],
                nyaaSize,
                torrentContentLength,
                enclosureLen,
                description.takeIf { it.isNotBlank() },
            ).filter { it.isNotBlank() }

            var sizeBytes = -1L
            var sizeText = ""
            for (raw in sizeCandidates) {
                val numeric = raw.toLongOrNull()
                if (numeric != null) {
                    if (numeric > 0L) {
                        sizeBytes = numeric
                        sizeText = SizeParser.formatBytes(numeric)
                        break
                    }
                    continue
                }
                val parsed = SizeParser.parseBytes(raw)
                if (parsed > 0L) {
                    sizeBytes = parsed
                    sizeText = SizeParser.cleanSizeLabel(raw)
                    break
                }
            }

            val rawDate = item.selectFirst("pubDate, published, updated")?.text()?.trim().orEmpty()
                .ifBlank { torrentPubDate.orEmpty() }
            val dateText = formatDateLabel(rawDate)
            val seeders = torznabAttrs["seeders"]?.toIntOrNull() ?: nyaaSeeders?.toIntOrNull()

            val magnetCandidates = listOfNotNull(
                torznabAttrs["magneturl"],
                torznabAttrs["infohash"],
                nyaaInfoHash,
                torrentMagnetUri,
                torrentInfoHash,
                enclosureUrl,
            ) + linkUrls + listOf(guid, description)

            val normalized = magnetCandidates.firstNotNullOfOrNull { candidate ->
                MagnetNormalizer.normalize(candidate, title)
            }

            val fallbackDetailUrl = (linkUrls + listOf(comments, guid, enclosureUrl))
                .asSequence()
                .map { it.trim() }
                .filter { isNavigableUrl(it) }
                .map { UrlResolver.resolveUrl(rule.mainUrl, requestUrl, it) }
                .firstOrNull { isHttpUrl(it) }
                .orEmpty()

            results.add(
                RawSiteResult(
                    siteId = rule.id,
                    siteName = rule.name,
                    title = title,
                    sizeText = sizeText,
                    sizeBytes = sizeBytes,
                    dateText = dateText,
                    detailUrl = fallbackDetailUrl,
                    magnetUri = normalized?.magnetUri,
                    infoHash = normalized?.infoHash,
                    seeders = seeders,
                ),
            )
        }
        return results
    }
}
