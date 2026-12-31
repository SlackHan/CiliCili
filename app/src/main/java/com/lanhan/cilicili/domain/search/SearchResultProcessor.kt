package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.DateRangeFilter
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.domain.model.TitleMetadata
import com.lanhan.cilicili.domain.model.TitleTag
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

data class ProcessedSearchResults(
    val displayed: List<AggregatedMagnetItem> = emptyList(),
    val relevantItems: List<AggregatedMagnetItem> = emptyList(),
    val totalRelevantCount: Int = 0,
    val hasAnySeeders: Boolean = false,
    val hasAnyMultiSource: Boolean = false,
    val missingDateCount: Int = 0,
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
        multiSourceOnly: Boolean = false,
        withSeedersOnly: Boolean = false,
        facets: SearchFacetFilter? = null,
        strictRelevanceFilter: Boolean = true,
        nsfwSafeMode: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): ProcessedSearchResults {
        if (rawResults.isEmpty()) return ProcessedSearchResults()
        val aggregated = SearchOrchestrator.aggregateAndDeduplicate(rawResults)
        val effectiveFacets = facets ?: SearchFacetFilter(
            secondaryQuery = secondaryQuery,
            minSizeFilter = minSizeFilter,
            selectedSiteNames = selectedSiteName?.takeIf { it.isNotBlank() }?.let(::setOf).orEmpty(),
            multiSourceOnly = multiSourceOnly,
            withSeedersOnly = withSeedersOnly,
        )
        return filterAndSortWithStats(
            items = aggregated,
            facets = effectiveFacets,
            sortOption = sortOption,
            activeKeyword = activeKeyword,
            sortAscending = sortAscending,
            strictRelevanceFilter = strictRelevanceFilter,
            nsfwSafeMode = nsfwSafeMode,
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
        multiSourceOnly: Boolean = false,
        withSeedersOnly: Boolean = false,
        facets: SearchFacetFilter? = null,
        nsfwSafeMode: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): List<AggregatedMagnetItem> {
        val effectiveFacets = facets ?: SearchFacetFilter(
            secondaryQuery = secondaryQuery,
            minSizeFilter = minSizeFilter,
            selectedSiteNames = selectedSiteName?.takeIf { it.isNotBlank() }?.let(::setOf).orEmpty(),
            multiSourceOnly = multiSourceOnly,
            withSeedersOnly = withSeedersOnly,
        )
        return filterAndSortWithStats(
            items = items,
            facets = effectiveFacets,
            sortOption = sortOption,
            activeKeyword = activeKeyword,
            sortAscending = sortAscending,
            nsfwSafeMode = nsfwSafeMode,
            nowMs = nowMs,
        ).displayed
    }

    /**
     * Pure in-memory count used inside the filter bottom sheet so the sticky CTA reflects the
     * exact post-apply count with zero lag and a single source of truth.
     */
    fun countMatchingFacets(
        relevantItems: List<AggregatedMagnetItem>,
        facets: SearchFacetFilter,
        nowMs: Long = System.currentTimeMillis(),
        nsfwSafeMode: Boolean = false,
    ): Int {
        if (relevantItems.isEmpty()) return 0
        val parsed = parseFacetCriteria(facets, nowMs)
        var count = 0
        for (item in relevantItems) {
            if (nsfwSafeMode && NsfwContentFilter.isNsfw(item)) continue
            if (matchesFacets(item, facets, parsed, nowMs)) count += 1
        }
        return count
    }

    private data class ParsedFacetCriteria(
        val includeTerms: List<String>,
        val excludeTerms: List<String>,
        val dateStartMs: Long?,
        val dateEndMs: Long?,
    )

    private fun parseFacetCriteria(facets: SearchFacetFilter, nowMs: Long): ParsedFacetCriteria {
        val tokens = facets.secondaryQuery.trim().split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        val includeTerms = mutableListOf<String>()
        val excludeTerms = mutableListOf<String>()
        for (token in tokens) {
            if (token.startsWith("-") || token.startsWith("!")) {
                val term = token.substring(1).trim()
                if (term.isNotEmpty()) excludeTerms.add(term)
            } else {
                includeTerms.add(token)
            }
        }
        facets.excludeQuery.trim().split(WHITESPACE_REGEX)
            .map { it.removePrefix("-").removePrefix("!").trim() }
            .filter { it.isNotEmpty() }
            .forEach { excludeTerms.add(it) }
        val dateStartMs = facets.startDateMs ?: if (facets.dateRange != DateRangeFilter.ALL) {
            nowMs - facets.dateRange.maxAgeDays * DAY_MS
        } else {
            null
        }
        return ParsedFacetCriteria(includeTerms, excludeTerms, dateStartMs, facets.endDateMs)
    }

    private fun matchesFacets(
        item: AggregatedMagnetItem,
        facets: SearchFacetFilter,
        parsed: ParsedFacetCriteria,
        nowMs: Long,
    ): Boolean {
        if (facets.multiSourceOnly && item.sources.size < 2) return false
        if (facets.withSeedersOnly && (item.seeders == null || item.seeders <= 0)) return false
        if (facets.minSizeFilter.minBytes > 0 && item.sizeBytes < facets.minSizeFilter.minBytes) return false
        val minBytes = facets.minSizeBytes
        val maxBytes = facets.maxSizeBytes
        if (minBytes != null || maxBytes != null) {
            if (item.sizeBytes <= 0L) return false
            if (minBytes != null && item.sizeBytes < minBytes) return false
            if (maxBytes != null && item.sizeBytes > maxBytes) return false
        }
        if (parsed.dateStartMs != null || parsed.dateEndMs != null) {
            val ts = parseDateSortKey(item.dateText, nowMs) ?: return false
            if (parsed.dateStartMs != null && ts < parsed.dateStartMs) return false
            if (parsed.dateEndMs != null && ts > parsed.dateEndMs) return false
        }
        if (facets.selectedSiteNames.isNotEmpty() &&
            item.sources.none { it.siteName in facets.selectedSiteNames }
        ) {
            return false
        }
        if (parsed.excludeTerms.isNotEmpty() &&
            parsed.excludeTerms.any { term -> item.title.contains(term, ignoreCase = true) }
        ) {
            return false
        }
        if (parsed.includeTerms.isNotEmpty()) {
            val allMatched = parsed.includeTerms.all { term ->
                item.title.contains(term, ignoreCase = true) ||
                    item.sources.any { src -> src.siteName.contains(term, ignoreCase = true) }
            }
            if (!allMatched) return false
        }
        val needsTagFilter = facets.selectedResolutions.isNotEmpty() ||
            facets.selectedSources.isNotEmpty() ||
            facets.selectedMediaTypes.isNotEmpty() ||
            facets.chineseSubtitleOnly
        val tags = if (needsTagFilter) item.titleTags else null
        if (tags != null && facets.selectedResolutions.isNotEmpty() &&
            !matchesSelectedResolution(tags, facets.selectedResolutions)
        ) {
            return false
        }
        if (tags != null && facets.selectedSources.isNotEmpty() &&
            !matchesSelectedSource(tags, facets.selectedSources)
        ) {
            return false
        }
        if (tags != null && facets.selectedMediaTypes.isNotEmpty() &&
            !matchesSelectedMediaType(tags, facets.selectedMediaTypes)
        ) {
            return false
        }
        if (facets.selectedCategories.isNotEmpty() &&
            item.categories.none { cat ->
                facets.selectedCategories.any { selected ->
                    cat.equals(selected, ignoreCase = true) || cat.contains(selected, ignoreCase = true)
                }
            }
        ) {
            return false
        }
        if (tags != null && facets.chineseSubtitleOnly) {
            val subtitleTag = TitleTag.fromLabel(tags.subtitle)
            if (subtitleTag?.isChineseSubtitle() != true) return false
        }
        return true
    }

    private fun matchesSelectedResolution(tags: TitleMetadata, selected: Set<String>): Boolean {
        val tag = TitleTag.fromLabel(tags.resolution) ?: return tags.resolution in selected
        return selected.any { tag.matchesResolutionChip(it) }
    }

    private fun matchesSelectedSource(tags: TitleMetadata, selectedSources: Set<String>): Boolean {
        val sourceTag = TitleTag.fromLabel(tags.source)
        val hdrTag = TitleTag.fromLabel(tags.hdr)
        return selectedSources.any { chip ->
            sourceTag?.matchesSourceChip(chip) == true || hdrTag?.matchesSourceChip(chip) == true
        }
    }

    private fun matchesSelectedMediaType(tags: TitleMetadata, selected: Set<String>): Boolean {
        val tag = TitleTag.fromLabel(tags.mediaType) ?: return tags.mediaType in selected
        return selected.any { tag.matchesMediaChip(it) }
    }

    private fun filterAndSortWithStats(
        items: List<AggregatedMagnetItem>,
        facets: SearchFacetFilter,
        sortOption: SortOption,
        activeKeyword: String,
        sortAscending: Boolean,
        strictRelevanceFilter: Boolean = true,
        nsfwSafeMode: Boolean = false,
        nowMs: Long,
    ): ProcessedSearchResults {
        val parsed = parseFacetCriteria(facets, nowMs)
        val relevantItems = ArrayList<AggregatedMagnetItem>(items.size)
        val scored = ArrayList<Pair<AggregatedMagnetItem, Int>>(items.size)
        var hasAnySeeders = false
        var hasAnyMultiSource = false
        var missingDateCount = 0

        for (item in items) {
            if (nsfwSafeMode && NsfwContentFilter.isNsfw(item)) continue
            val relevance = if (activeKeyword.isBlank()) 1 else computeRelevanceScore(item, activeKeyword)
            if (strictRelevanceFilter && relevance <= 0) continue
            relevantItems.add(item)
            if (item.seeders != null) hasAnySeeders = true
            if (item.sources.size > 1) hasAnyMultiSource = true
            if (parseDateSortKey(item.dateText, nowMs) == null) missingDateCount += 1

            if (!matchesFacets(item, facets, parsed, nowMs)) continue
            scored.add(item to relevance)
        }

        val sorted = when (sortOption) {
            SortOption.RELEVANCE -> scored
                .sortedByDescending { it.second }
                .map { it.first }

            SortOption.MULTI_SOURCE_DESC -> scored
                .sortedWith(
                    compareByDescending<Pair<AggregatedMagnetItem, Int>> { it.first.sources.size }
                        .thenByDescending { it.second },
                )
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
            relevantItems = relevantItems,
            totalRelevantCount = relevantItems.size,
            hasAnySeeders = hasAnySeeders,
            hasAnyMultiSource = hasAnyMultiSource,
            missingDateCount = missingDateCount,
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
