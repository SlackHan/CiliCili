package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.TitleMetadata
import com.lanhan.cilicili.domain.parser.TitleMetadataParser

/**
 * Heuristic NSFW detector using Newznab XXX category ranges plus title/source tokens.
 * Existing user exclude terms continue to apply independently in [SearchResultProcessor].
 */
object NsfwContentFilter {

    fun isNsfw(item: AggregatedMagnetItem): Boolean =
        isNsfw(
            title = item.title,
            categories = item.categories,
            sourceNames = item.sources.map { it.siteName },
            titleTags = item.titleTags,
        )

    fun isNsfw(raw: RawSiteResult): Boolean =
        isNsfw(title = raw.title, categories = raw.categories, sourceNames = listOf(raw.siteName))

    fun isNsfw(
        title: String,
        categories: List<String>,
        sourceNames: List<String> = emptyList(),
        titleTags: TitleMetadata = TitleMetadata(),
    ): Boolean {
        if (categories.any(::isNsfwCategory)) return true
        val haystack = buildString {
            append(normalize(title))
            append(' ')
            sourceNames.forEach { append(normalize(it)).append(' ') }
            categories.forEach { append(it).append(' ') }
        }
        if (NSFW_TOKEN_REGEX.containsMatchIn(haystack)) return true
        val mediaType = titleTags.mediaType ?: TitleMetadataParser.parse(title).mediaType
        return mediaType == "成人"
    }

    internal fun isNsfwCategory(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        val numeric = trimmed.toIntOrNull()
        if (numeric != null && numeric in 6000..6999) return true
        val lower = trimmed.lowercase()
        if (lower.contains("young adult")) return false
        if (ADULT_WORD_REGEX.containsMatchIn(lower)) return true
        return NSFW_CATEGORY_LABELS.any { lower.contains(it) }
    }

    private fun normalize(text: String): String = text.replace('_', ' ').replace('.', ' ')

    private val NSFW_CATEGORY_LABELS = listOf(
        "xxx", "porn", "hentai", "erotic", "nsfw", "成人", "情色", "里番",
    )

    private val ADULT_WORD_REGEX = Regex("\\badult\\b")

    private val NSFW_TOKEN_REGEX = Regex(
        "(?i)(\\bxxx\\b|\\bporn\\b|\\bnsfw\\b|\\bhentai\\b|(?<![a-z0-9])av\\s*女优|无码|有码|里番|成人影片|情色)",
    )
}
