package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.formatDateLabel
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.int
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.isHttpUrl
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.isNavigableUrl
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.json
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.long
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.primitiveOrNull
import com.lanhan.cilicili.domain.parser.ApiParserHelpers.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull

/**
 * Parses Prowlarr `/api/v1/search` JSON payloads.
 */
object ProwlarrJsonParser : SiteResponseParser {
    override val supportedTypes: Set<SiteSourceType> = setOf(SiteSourceType.PROWLARR)

    override fun parseSearch(
        rule: SiteRule,
        body: String,
        requestUrl: String,
    ): List<RawSiteResult> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()
        val root = json.parseToJsonElement(trimmed)

        if (root is JsonObject) {
            val message = root["message"]?.primitiveOrNull()?.contentOrNull
                ?: root["error"]?.primitiveOrNull()?.contentOrNull
            if (!message.isNullOrBlank()) {
                throw IllegalStateException("Prowlarr 错误: $message")
            }
            return emptyList()
        }
        if (root !is JsonArray) return emptyList()

        val results = ArrayList<RawSiteResult>(root.size)
        for (element in root) {
            val obj = element as? JsonObject ?: continue
            val title = obj.str("title")
            if (title.isBlank()) continue

            val sizeBytes = obj.long("size") ?: -1L
            val sizeText = SizeParser.formatBytes(sizeBytes)
            val dateText = formatDateLabel(obj.str("publishDate"))
            val seeders = obj.int("seeders")
            val indexer = obj.str("indexer")
            val sourceName = if (indexer.isNotBlank()) "${rule.name} · $indexer" else rule.name

            val magnetField = obj.str("magnetUrl")
            val downloadUrl = obj.str("downloadUrl")
            val infoHashField = obj.str("infoHash")
            val guid = obj.str("guid")
            val infoUrl = obj.str("infoUrl")

            val normalized = listOf(magnetField, downloadUrl, infoHashField, guid)
                .firstNotNullOfOrNull { candidate ->
                    MagnetNormalizer.normalize(candidate, title)
                }

            val fallbackDetailUrl = listOf(downloadUrl, infoUrl, guid)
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
                    categories = IndexerCategoryParser.fromProwlarr(obj),
                ),
            )
        }
        return results
    }
}
