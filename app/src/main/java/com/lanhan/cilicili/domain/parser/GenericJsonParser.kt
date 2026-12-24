package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.ZERO_INFO_HASH
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.formatDateLabel
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.isHttpUrl
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.isNavigableUrl
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.json
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.resolveJsonArray
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.resolveJsonField
import kotlinx.serialization.json.JsonObject

/**
 * Parses generic configurable JSON search API responses (e.g., ApiBay, YTS-like feeds).
 */
object GenericJsonParser : SiteResponseParser {
    override val supportedTypes: Set<SiteSourceType> = setOf(SiteSourceType.JSON_API)

    override fun parseSearch(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()
        val root = json.parseToJsonElement(trimmed)
        val items = resolveJsonArray(root, rule.groupExpr) ?: return emptyList()

        val results = ArrayList<RawSiteResult>(items.size)
        for (element in items) {
            val obj = element as? JsonObject ?: continue
            val title = resolveJsonField(obj, rule.titleExpr, "title|name")
            if (title.isBlank() || title.equals("No results returned", ignoreCase = true)) continue

            val magnetCandidate = resolveJsonField(
                obj,
                rule.magnetExpr,
                "magnet|magnet_uri|magnetUrl|info_hash|infoHash|hash",
            )
            val normalized = MagnetNormalizer.normalize(magnetCandidate, title)
            if (normalized?.infoHash == ZERO_INFO_HASH) continue

            val rawSize = resolveJsonField(obj, rule.sizeExpr, "size|total_size|size_bytes")
            val numericSize = rawSize.toLongOrNull()
            val (sizeBytes, sizeText) = if (numericSize != null && numericSize > 0L) {
                numericSize to SizeParser.formatBytes(numericSize)
            } else {
                SizeParser.parseBytes(rawSize) to SizeParser.cleanSizeLabel(rawSize)
            }

            val rawDate = resolveJsonField(
                obj,
                rule.dateExpr,
                "date|added|timestamp|publishDate|created_at",
            )
            val dateText = formatDateLabel(rawDate)

            val rawUrl = resolveJsonField(obj, rule.urlExpr, "url|link|infoUrl|detail_url")
            val fallbackDetailUrl = rawUrl
                .takeIf { isNavigableUrl(it) }
                ?.let { UrlResolver.resolveUrl(rule.mainUrl, requestUrl, it) }
                ?.takeIf { isHttpUrl(it) }
                .orEmpty()

            val seeders = resolveJsonField(obj, "", "seeders|seeds|torrents.0.seeds").toIntOrNull()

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
