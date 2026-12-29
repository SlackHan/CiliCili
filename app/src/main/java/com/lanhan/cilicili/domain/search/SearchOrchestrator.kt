package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.EmptyResultKind
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteExecutionState
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SiteSourceRef
import com.lanhan.cilicili.domain.model.TorrentFileEntry
import com.lanhan.cilicili.domain.parser.MagnetNormalizer
import com.lanhan.cilicili.domain.parser.TitleMetadataParser
import com.lanhan.cilicili.domain.parser.RuleExtractor
import com.lanhan.cilicili.domain.parser.SiteParserRegistry
import com.lanhan.cilicili.domain.port.FetchResult
import com.lanhan.cilicili.domain.port.SiteFetcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

sealed interface SearchStreamEvent {
    data class SiteUpdated(val state: SiteExecutionState) : SearchStreamEvent
    data class ResultsBatch(val siteId: Long, val items: List<RawSiteResult>) : SearchStreamEvent
}

sealed interface DetailResolveResult {
    data class Success(
        val magnetUri: String,
        val infoHash: String?,
        val files: List<TorrentFileEntry> = emptyList(),
    ) : DetailResolveResult
    data class ChallengeRequired(val challengeUrl: String) : DetailResolveResult
    data class Failed(val reason: String) : DetailResolveResult
}

data class DetailPreviewResult(
    val files: List<TorrentFileEntry> = emptyList(),
    val challengeUrl: String? = null,
)

/**
 * Coordinates concurrent multi-site search, progressive streaming results,
 * InfoHash deduplication, and on-demand detail-page magnet resolution.
 */
class SearchOrchestrator(
    private val fetcher: SiteFetcher,
    private val parserRegistry: SiteParserRegistry = SiteParserRegistry.default(),
    private val maxDetailCacheSize: Int = DEFAULT_DETAIL_CACHE_SIZE,
    private val maxDetailCacheSizeProvider: () -> Int = { maxDetailCacheSize },
) {
    private val cacheLock = Any()
    private val detailMagnetCache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > maxDetailCacheSizeProvider().coerceAtLeast(0)
    }

    private fun trimDetailCacheLocked() {
        val limit = maxDetailCacheSizeProvider().coerceAtLeast(0)
        if (limit == 0) {
            detailMagnetCache.clear()
            return
        }
        val iter = detailMagnetCache.entries.iterator()
        while (detailMagnetCache.size > limit && iter.hasNext()) {
            iter.next()
            iter.remove()
        }
    }

    private fun getCachedMagnet(key: String): String? = synchronized(cacheLock) {
        trimDetailCacheLocked()
        detailMagnetCache[key]
    }

    private fun putCachedMagnet(key: String, magnetUri: String) {
        val limit = maxDetailCacheSizeProvider().coerceAtLeast(0)
        if (limit <= 0) {
            synchronized(cacheLock) { detailMagnetCache.clear() }
            return
        }
        synchronized(cacheLock) {
            detailMagnetCache[key] = magnetUri
            trimDetailCacheLocked()
        }
    }

    fun searchStreaming(
        keyword: String,
        page: Int,
        sites: List<SiteRule>,
        maxConcurrency: Int,
    ): Flow<SearchStreamEvent> = channelFlow {
        if (keyword.isBlank() || sites.isEmpty()) return@channelFlow
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 16))
        val prioritizedSites = orderSitesByPriority(sites)

        prioritizedSites.forEach { site ->
            launch {
                send(SearchStreamEvent.SiteUpdated(SiteExecutionState(site, SiteSearchStatus.Running)))
                val (status, items) = semaphore.withPermit {
                    executeSingleSite(site, keyword, page)
                }
                if (items.isNotEmpty()) {
                    send(SearchStreamEvent.ResultsBatch(site.id, items))
                }
                send(SearchStreamEvent.SiteUpdated(SiteExecutionState(site, status)))
            }
        }
    }

    suspend fun searchSingleSite(
        site: SiteRule,
        keyword: String,
        page: Int = 1,
    ): Pair<SiteSearchStatus, List<RawSiteResult>> = executeSingleSite(site, keyword, page)

    /**
     * Resolves a magnet URI for a two-step result item (trying each available source's detail page).
     */
    suspend fun resolveMagnet(
        item: AggregatedMagnetItem,
        rulesById: Map<Long, SiteRule>,
    ): DetailResolveResult {
        item.magnetUri?.takeIf { it.isNotBlank() }?.let { cached ->
            return DetailResolveResult.Success(cached, item.infoHash)
        }
        val cacheKey = item.dedupKey
        getCachedMagnet(cacheKey)?.let { cached ->
            return DetailResolveResult.Success(
                magnetUri = cached,
                infoHash = MagnetNormalizer.extractHexInfoHash(cached),
            )
        }

        var challengeUrl: String? = null
        var lastError = "未找到磁力链接"

        for (source in item.sources) {
            source.magnetUri?.takeIf { it.isNotBlank() }?.let { direct ->
                putCachedMagnet(cacheKey, direct)
                return DetailResolveResult.Success(direct, MagnetNormalizer.extractHexInfoHash(direct))
            }
            val rule = rulesById[source.siteId] ?: continue
            val detailUrl = source.detailUrl
            if (detailUrl.isBlank()) continue

            when (val res = fetcher.fetch(rule, detailUrl)) {
                is FetchResult.Success -> {
                    val magnet = parserRegistry.parseDetailMagnet(rule, res.html, res.finalUrl, item.title)
                    if (!magnet.isNullOrBlank()) {
                        putCachedMagnet(cacheKey, magnet)
                        return DetailResolveResult.Success(
                            magnetUri = magnet,
                            infoHash = MagnetNormalizer.extractHexInfoHash(magnet),
                        )
                    } else {
                        lastError = "详情页未解析到磁力链接"
                    }
                }
                is FetchResult.RedirectToMagnet -> {
                    putCachedMagnet(cacheKey, res.magnetUri)
                    return DetailResolveResult.Success(
                        magnetUri = res.magnetUri,
                        infoHash = MagnetNormalizer.extractHexInfoHash(res.magnetUri),
                    )
                }
                is FetchResult.ChallengeRequired -> {
                    if (challengeUrl == null) challengeUrl = res.url
                    lastError = "站点需要过盾验证 (${res.statusCode})"
                }
                is FetchResult.HttpFailure -> lastError = res.message
                is FetchResult.NetworkFailure -> lastError = res.message
            }
        }

        if (challengeUrl != null) {
            return DetailResolveResult.ChallengeRequired(challengeUrl)
        }
        return DetailResolveResult.Failed(lastError)
    }

    suspend fun previewDetailFiles(
        item: AggregatedMagnetItem,
        rulesById: Map<Long, SiteRule>,
    ): DetailPreviewResult {
        for (source in item.sources) {
            val rule = rulesById[source.siteId] ?: continue
            if (rule.filesExpr.isBlank() || source.detailUrl.isBlank()) continue
            when (val res = fetcher.fetch(rule, source.detailUrl)) {
                is FetchResult.Success -> {
                    val files = parserRegistry.parseDetailFiles(rule, res.html, res.finalUrl)
                    if (files.isNotEmpty()) return DetailPreviewResult(files = files)
                }
                is FetchResult.ChallengeRequired -> {
                    return DetailPreviewResult(challengeUrl = res.url)
                }
                else -> Unit
            }
        }
        return DetailPreviewResult()
    }

    private suspend fun executeSingleSite(
        site: SiteRule,
        keyword: String,
        page: Int,
    ): Pair<SiteSearchStatus, List<RawSiteResult>> {
        if (page > 1 &&
            !site.searchUrl.contains("[page]") &&
            !site.searchUrl.contains("[offset]")
        ) {
            return SiteSearchStatus.Success(0, 0L) to emptyList()
        }
        val url = RuleExtractor.buildSearchUrl(site, keyword, page)
        return when (val fetchResult = fetcher.fetch(site, url)) {
            is FetchResult.Success -> {
                val parsed = runCatching {
                    parserRegistry.parseSearch(site, fetchResult.html, fetchResult.finalUrl)
                }
                parsed.fold(
                    onSuccess = { items ->
                        val emptyKind = when {
                            items.isNotEmpty() -> EmptyResultKind.HAS_RESULTS
                            SiteHealthChecker.isStructurallyValidEmptyResponse(
                                site,
                                fetchResult.html,
                                fetchResult.finalUrl,
                            ) -> EmptyResultKind.NO_RESULTS
                            else -> EmptyResultKind.PARSE_SUSPECTED
                        }
                        SiteSearchStatus.Success(items.size, fetchResult.latencyMs, emptyKind) to items
                    },
                    onFailure = { err ->
                        SiteSearchStatus.Failed(
                            reason = err.message?.takeIf { it.isNotBlank() } ?: "规则解析失败",
                            latencyMs = fetchResult.latencyMs,
                        ) to emptyList()
                    },
                )
            }
            is FetchResult.RedirectToMagnet -> {
                SiteSearchStatus.Failed("搜索页重定向到磁力链", fetchResult.latencyMs) to emptyList()
            }
            is FetchResult.ChallengeRequired -> {
                SiteSearchStatus.ChallengeRequired(fetchResult.url, fetchResult.latencyMs) to emptyList()
            }
            is FetchResult.HttpFailure -> {
                SiteSearchStatus.Failed(fetchResult.message, fetchResult.latencyMs) to emptyList()
            }
            is FetchResult.NetworkFailure -> {
                SiteSearchStatus.Failed(fetchResult.message, fetchResult.latencyMs) to emptyList()
            }
        }
    }

    companion object {
        const val DEFAULT_DETAIL_CACHE_SIZE = 512

        /**
         * Dispatches healthy, lower-latency sites first so initial concurrency slots are not
         * starved by slow/failing endpoints (compressing the fast-site arrival window).
         */
        fun orderSitesByPriority(sites: List<SiteRule>): List<SiteRule> =
            sites.sortedWith(
                compareBy<SiteRule>(
                    { site ->
                        when (site.healthStatus) {
                            SiteHealthStatus.OK -> 0
                            SiteHealthStatus.UNKNOWN, SiteHealthStatus.NO_RESULTS -> 1
                            SiteHealthStatus.CF_CHALLENGE -> 2
                            else -> 3
                        }
                    },
                    { it.lastLatencyMs ?: Long.MAX_VALUE },
                    { it.sortOrder },
                ),
            )

        /**
         * Aggregates raw results from multiple sites, merging entries that share an InfoHash.
         */
        fun aggregateAndDeduplicate(rawItems: List<RawSiteResult>): List<AggregatedMagnetItem> {
            val grouped = LinkedHashMap<String, MutableList<RawSiteResult>>()
            for (item in rawItems) {
                grouped.getOrPut(item.dedupKey) { mutableListOf() }.add(item)
            }
            return grouped.map { (key, group) ->
                val bestTitle = group.maxByOrNull { it.title.length }?.title ?: group.first().title
                val bestSizeItem = group.firstOrNull { it.sizeBytes > 0 } ?: group.first()
                val bestDate = group.firstOrNull { it.dateText.isNotBlank() }?.dateText.orEmpty()
                val bestMagnet = group.firstNotNullOfOrNull { it.magnetUri }
                val bestHash = group.firstNotNullOfOrNull { it.infoHash }
                val bestSeeders = group.mapNotNull { it.seeders }.maxOrNull()
                val categories = group.flatMap { it.categories }.distinct()
                val titleTags = TitleMetadataParser.parse(bestTitle)
                val sources = group
                    .distinctBy { it.siteId to it.siteName }
                    .map {
                        SiteSourceRef(
                            siteId = it.siteId,
                            siteName = it.siteName,
                            detailUrl = it.detailUrl,
                            magnetUri = it.magnetUri,
                        )
                    }
                AggregatedMagnetItem(
                    dedupKey = key,
                    infoHash = bestHash,
                    title = bestTitle,
                    sizeText = bestSizeItem.sizeText,
                    sizeBytes = bestSizeItem.sizeBytes,
                    dateText = bestDate,
                    magnetUri = bestMagnet,
                    sources = sources,
                    seeders = bestSeeders,
                    categories = categories,
                    titleTags = titleTags,
                )
            }
        }
    }
}
