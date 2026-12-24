package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.SortOption

/**
 * Pure domain engine responsible for keyword relevance scoring, secondary include/exclude
 * filtering, site/size filtering, and multi-criteria result sorting.
 */
object SearchRankingEngine {
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val HASH_QUERY_REGEX = Regex("^[0-9a-fA-F]{32,40}$")
    private val BTIH_IN_MAGNET_REGEX = Regex("btih:([0-9a-fA-F]{32,40})", RegexOption.IGNORE_CASE)
    private val ASCII_TOKEN_REGEX = Regex("[a-z0-9]+")
    private val CJK_RUN_REGEX = Regex("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsHangul}]+")
    private val SEPARATOR_STRIP_REGEX = Regex("[\\s._\\-\\[\\]()【】（）:：,，/\\\\·+]+")

    /**
     * Computes a relevance score for [item] against [activeKeyword].
     * Returns `0` when the item does not match the query at all (filtering out fallback
     * "top 100" noise returned by APIs like apibay.org on unsupported CJK keywords).
     */
    fun computeRelevanceScore(item: AggregatedMagnetItem, activeKeyword: String): Int {
        val rawKw = activeKeyword.trim()
        if (rawKw.isEmpty()) return 1

        val lowerKw = rawKw.lowercase()
        val titleLower = item.title.lowercase()

        // Direct InfoHash / magnet search
        val magnetHash = BTIH_IN_MAGNET_REGEX.find(rawKw)?.groupValues?.getOrNull(1)?.lowercase()
        val exactHash = when {
            magnetHash != null -> magnetHash
            HASH_QUERY_REGEX.matches(lowerKw) -> lowerKw
            else -> null
        }
        if (exactHash != null) {
            val itemHash = item.infoHash?.lowercase().orEmpty()
            val itemMagnet = item.magnetUri?.lowercase().orEmpty()
            return if (itemHash.contains(exactHash) || itemMagnet.contains(exactHash) || titleLower.contains(exactHash)) {
                2000
            } else {
                0
            }
        }

        val titleCompact = SEPARATOR_STRIP_REGEX.replace(titleLower, "")
        val kwCompact = SEPARATOR_STRIP_REGEX.replace(lowerKw, "")
        val exactMatch = kwCompact.isNotEmpty() && titleCompact.contains(kwCompact)

        val tokens = extractQueryTokens(lowerKw)
        if (tokens.isEmpty()) return 1

        val matchedCount = tokens.count { token ->
            titleLower.contains(token) || titleCompact.contains(token)
        }
        if (!exactMatch && matchedCount == 0) {
            return 0
        }

        var score = 0
        if (exactMatch) {
            score += 1000
            val idx = titleCompact.indexOf(kwCompact)
            if (idx in 0..8) score += 80
        }
        score += (matchedCount * 400) / tokens.size
        score += minOf((item.sources.size - 1).coerceAtLeast(0), 5) * 60
        score += minOf((item.seeders ?: 0).coerceAtLeast(0), 200)
        if (item.sizeBytes > 0L) score += 40
        if (item.dateText.isNotBlank()) score += 20
        return score
    }

    fun filterAndSortResults(
        items: List<AggregatedMagnetItem>,
        minSizeFilter: MinSizeFilter = MinSizeFilter.ALL,
        sortOption: SortOption = SortOption.RELEVANCE,
        secondaryQuery: String = "",
        selectedSiteName: String? = null,
        activeKeyword: String = "",
        sortAscending: Boolean = false,
    ): List<AggregatedMagnetItem> {
        val tokens = secondaryQuery
            .trim()
            .split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }

        val includeTerms = mutableListOf<String>()
        val excludeTerms = mutableListOf<String>()
        for (token in tokens) {
            if (token.startsWith("-") || token.startsWith("!")) {
                val term = token.substring(1).trim()
                if (term.isNotEmpty()) {
                    excludeTerms.add(term)
                }
            } else {
                includeTerms.add(token)
            }
        }

        val siteFilter = selectedSiteName?.takeIf { it.isNotBlank() }
        val scored = ArrayList<Pair<AggregatedMagnetItem, Int>>(items.size)

        for (item in items) {
            val relevance = if (activeKeyword.isBlank()) 1 else computeRelevanceScore(item, activeKeyword)
            if (relevance <= 0) continue

            if (minSizeFilter.minBytes > 0 && item.sizeBytes < minSizeFilter.minBytes) continue
            if (siteFilter != null && item.sources.none { it.siteName == siteFilter }) continue
            if (excludeTerms.isNotEmpty() && excludeTerms.any { term -> item.title.contains(term, ignoreCase = true) }) {
                continue
            }
            if (includeTerms.isNotEmpty()) {
                val allMatched = includeTerms.all { term ->
                    item.title.contains(term, ignoreCase = true) ||
                        item.sources.any { src -> src.siteName.contains(term, ignoreCase = true) }
                }
                if (!allMatched) continue
            }
            scored.add(item to relevance)
        }

        return when (sortOption) {
            SortOption.RELEVANCE -> scored
                .sortedByDescending { it.second }
                .map { it.first }

            SortOption.SEEDERS_DESC -> if (sortAscending) {
                scored.map { it.first }.sortedWith(
                    compareBy<AggregatedMagnetItem> { it.seeders == null }
                        .thenBy { it.seeders ?: Int.MAX_VALUE },
                )
            } else {
                scored.map { it.first }.sortedByDescending { it.seeders ?: -1 }
            }

            SortOption.SIZE_DESC -> if (sortAscending) {
                scored.map { it.first }.sortedWith(
                    compareBy<AggregatedMagnetItem> { it.sizeBytes <= 0L }
                        .thenBy { it.sizeBytes },
                )
            } else {
                scored.map { it.first }.sortedByDescending { it.sizeBytes }
            }

            SortOption.DATE_DESC -> if (sortAscending) {
                scored.map { it.first }.sortedWith(
                    compareBy<AggregatedMagnetItem> { it.dateText.isBlank() }
                        .thenBy { it.dateText },
                )
            } else {
                scored.map { it.first }.sortedWith(
                    compareBy<AggregatedMagnetItem> { it.dateText.isBlank() }
                        .thenByDescending { it.dateText },
                )
            }
        }
    }

    private fun extractQueryTokens(lowerKeyword: String): List<String> {
        val result = LinkedHashSet<String>()
        ASCII_TOKEN_REGEX.findAll(lowerKeyword).forEach { match ->
            val tok = match.value
            if (tok.isNotEmpty()) result.add(tok)
        }
        CJK_RUN_REGEX.findAll(lowerKeyword).forEach { match ->
            val run = match.value
            if (run.isNotEmpty()) {
                result.add(run)
                // Add 2-char bigrams for partial CJK title matching (e.g. "蜘蛛侠" -> "蜘蛛", "蛛侠")
                if (run.length >= 3) {
                    for (i in 0..run.length - 2) {
                        result.add(run.substring(i, i + 2))
                    }
                }
            }
        }
        return result.toList()
    }
}
