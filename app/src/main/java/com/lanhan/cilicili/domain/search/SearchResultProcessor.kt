package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SortOption
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

data class ProcessedSearchResults(
    val displayed: List<AggregatedMagnetItem> = emptyList(),
    val totalRelevantCount: Int = 0,
)

/**
 * Pure domain processor handling cross-site aggregation, relevance scoring,
 * secondary filtering, and normalized date/size/seeder sorting.
 */
object SearchResultProcessor {

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val HASH_QUERY_REGEX = Regex("^[0-9a-fA-F]{32,40}$")
    private val BTIH_IN_MAGNET_REGEX = Regex("btih:([0-9a-fA-F]{32,40})", RegexOption.IGNORE_CASE)
    private val ASCII_TOKEN_REGEX = Regex("[a-z0-9]+")
    private val CJK_RUN_REGEX = Regex("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsHangul}]+")
    private val SEPARATOR_STRIP_REGEX = Regex("[\\s._\\-\\[\\]()【】（）:：,，/\\\\·+]+")

    private val DATE_YMD_REGEX = Regex("(\\d{4})[\\-/.年](\\d{1,2})[\\-/.月](\\d{1,2})")
    private val TIME_HM_REGEX = Regex("(\\d{1,2}):(\\d{2})(?::(\\d{2}))?")
    private val RELATIVE_CN_REGEX = Regex("(\\d+)\\s*(秒|分钟|分|小时|时|天|日|周|星期|个月|月|年)前")
    private val RELATIVE_EN_REGEX = Regex(
        "(\\d+)\\s*(seconds?|secs?|s|minutes?|mins?|m|hours?|hrs?|h|days?|d|weeks?|wks?|w|months?|mos?|years?|yrs?|y)\\s*ago",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Executes full aggregation, single-pass relevance scoring, filtering, and sorting.
     */
    fun process(
        rawResults: List<RawSiteResult>,
        activeKeyword: String,
        minSizeFilter: MinSizeFilter = MinSizeFilter.ALL,
        sortOption: SortOption = SortOption.RELEVANCE,
        secondaryQuery: String = "",
        selectedSiteName: String? = null,
        sortAscending: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): ProcessedSearchResults {
        if (rawResults.isEmpty()) return ProcessedSearchResults()
        val aggregated = SearchOrchestrator.aggregateAndDeduplicate(rawResults)
        return filterAndSortWithStats(
            items = aggregated,
            minSizeFilter = minSizeFilter,
            sortOption = sortOption,
            secondaryQuery = secondaryQuery,
            selectedSiteName = selectedSiteName,
            activeKeyword = activeKeyword,
            sortAscending = sortAscending,
            nowMs = nowMs,
        )
    }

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
        nowMs: Long = System.currentTimeMillis(),
    ): List<AggregatedMagnetItem> = filterAndSortWithStats(
        items = items,
        minSizeFilter = minSizeFilter,
        sortOption = sortOption,
        secondaryQuery = secondaryQuery,
        selectedSiteName = selectedSiteName,
        activeKeyword = activeKeyword,
        sortAscending = sortAscending,
        nowMs = nowMs,
    ).displayed

    private fun filterAndSortWithStats(
        items: List<AggregatedMagnetItem>,
        minSizeFilter: MinSizeFilter,
        sortOption: SortOption,
        secondaryQuery: String,
        selectedSiteName: String?,
        activeKeyword: String,
        sortAscending: Boolean,
        nowMs: Long,
    ): ProcessedSearchResults {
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
        var relevantCount = 0

        for (item in items) {
            val relevance = if (activeKeyword.isBlank()) 1 else computeRelevanceScore(item, activeKeyword)
            if (relevance <= 0) continue
            relevantCount += 1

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

        val sorted = when (sortOption) {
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

            SortOption.DATE_DESC -> {
                val keyed = scored.map { (item, _) ->
                    item to parseDateSortKey(item.dateText, nowMs)
                }
                if (sortAscending) {
                    keyed.sortedWith(
                        compareBy<Pair<AggregatedMagnetItem, Long?>> { it.second == null && it.first.dateText.isBlank() }
                            .thenBy { it.second == null }
                            .thenBy { it.second ?: Long.MAX_VALUE }
                            .thenBy { it.first.dateText },
                    ).map { it.first }
                } else {
                    keyed.sortedWith(
                        compareBy<Pair<AggregatedMagnetItem, Long?>> { it.second == null && it.first.dateText.isBlank() }
                            .thenBy { it.second == null }
                            .thenByDescending { it.second ?: Long.MIN_VALUE }
                            .thenByDescending { it.first.dateText },
                    ).map { it.first }
                }
            }
        }

        return ProcessedSearchResults(
            displayed = sorted,
            totalRelevantCount = relevantCount,
        )
    }

    /**
     * Parses ISO/slash/dot dates as well as Chinese and English relative time labels
     * into epoch milliseconds so mixed HTML + API results sort chronologically.
     */
    fun parseDateSortKey(dateText: String, nowMs: Long = System.currentTimeMillis()): Long? {
        val clean = dateText.trim()
        if (clean.isEmpty()) return null
        val lower = clean.lowercase()

        when {
            lower == "刚刚" || lower == "just now" || lower == "today" || lower == "今天" -> return nowMs
            lower == "昨天" || lower == "yesterday" -> return nowMs - DAY_MS
            lower == "前天" -> return nowMs - 2 * DAY_MS
        }

        RELATIVE_CN_REGEX.find(clean)?.let { match ->
            val value = match.groupValues[1].toLongOrNull() ?: return@let
            val unitMs = when (match.groupValues[2]) {
                "秒" -> 1_000L
                "分", "分钟" -> MINUTE_MS
                "时", "小时" -> HOUR_MS
                "天", "日" -> DAY_MS
                "周", "星期" -> 7 * DAY_MS
                "月", "个月" -> 30 * DAY_MS
                "年" -> 365 * DAY_MS
                else -> return@let
            }
            return nowMs - value * unitMs
        }

        RELATIVE_EN_REGEX.find(clean)?.let { match ->
            val value = match.groupValues[1].toLongOrNull() ?: return@let
            val unit = match.groupValues[2].lowercase()
            val unitMs = when {
                unit.startsWith("s") -> 1_000L
                unit.startsWith("min") || unit == "m" -> MINUTE_MS
                unit.startsWith("h") -> HOUR_MS
                unit.startsWith("d") -> DAY_MS
                unit.startsWith("w") -> 7 * DAY_MS
                unit.startsWith("mo") -> 30 * DAY_MS
                unit.startsWith("y") -> 365 * DAY_MS
                else -> return@let
            }
            return nowMs - value * unitMs
        }

        DATE_YMD_REGEX.find(clean)?.let { match ->
            val year = match.groupValues[1].toIntOrNull() ?: return@let
            val month = match.groupValues[2].toIntOrNull() ?: return@let
            val day = match.groupValues[3].toIntOrNull() ?: return@let
            val timeMatch = TIME_HM_REGEX.find(clean, startIndex = match.range.last + 1)
            val hour = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 0
            val minute = timeMatch?.groupValues?.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            val second = timeMatch?.groupValues?.getOrNull(3)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            return runCatching {
                LocalDateTime.of(year, month, day, hour, minute, second)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()
            }.getOrNull()
        }

        return runCatching {
            LocalDate.parse(clean, DateTimeFormatter.ISO_LOCAL_DATE)
                .atStartOfDay()
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli()
        }.getOrNull()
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

    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 86_400_000L
}
