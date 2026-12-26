package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.parser.ApiParserHelpers
import com.lanhan.cilicili.domain.parser.RuleExtractor
import com.lanhan.cilicili.domain.parser.SiteParserRegistry
import com.lanhan.cilicili.domain.port.FetchResult
import com.lanhan.cilicili.domain.port.SiteFetcher
import com.lanhan.cilicili.domain.port.SiteRuleStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.util.concurrent.atomic.AtomicInteger

data class HealthCheckProgress(
    val completed: Int,
    val total: Int,
    val lastCheckedSite: String,
)

internal sealed interface ProbeTarget {
    data class DirectUrl(val url: String) : ProbeTarget
    data class Keyword(val keyword: String, val isFallback: Boolean) : ProbeTarget
}

/**
 * Concurrently probes configured sites with site-aware probe URLs/keywords, structural
 * empty-response validation, and persists health status & latency.
 */
class SiteHealthChecker(
    private val fetcher: SiteFetcher,
    private val ruleStore: SiteRuleStore,
    private val parserRegistry: SiteParserRegistry = SiteParserRegistry.default(),
) {
    fun checkAll(
        sites: List<SiteRule>,
        probeKeyword: String? = null,
        maxConcurrency: Int = 8,
        defaultProbeKeyword: String = DEFAULT_PROBE_KEYWORD,
    ): Flow<HealthCheckProgress> = channelFlow {
        val total = sites.size
        if (total == 0) return@channelFlow
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 16))
        val completed = AtomicInteger(0)

        sites.forEach { site ->
            launch {
                val (status, latency, errorMsg) = semaphore.withPermit {
                    probeSingleSite(
                        site = site,
                        probeKeyword = probeKeyword,
                        defaultProbeKeyword = defaultProbeKeyword,
                    )
                }
                ruleStore.updateHealth(
                    id = site.id,
                    status = status,
                    latencyMs = latency,
                    errorMessage = errorMsg,
                )
                send(HealthCheckProgress(completed.incrementAndGet(), total, site.name))
            }
        }
    }

    suspend fun probeSingleSite(
        site: SiteRule,
        probeKeyword: String? = null,
        fallbackKeywords: List<String>? = null,
        defaultProbeKeyword: String = DEFAULT_PROBE_KEYWORD,
    ): Triple<SiteHealthStatus, Long?, String?> {
        val targets = resolveProbeTargets(site, probeKeyword, fallbackKeywords, defaultProbeKeyword)
        var lastResult: Triple<SiteHealthStatus, Long?, String?> =
            Triple(SiteHealthStatus.UNKNOWN, null, "未检测")

        for (target in targets) {
            val (url, noteSuffix) = when (target) {
                is ProbeTarget.DirectUrl -> target.url to " (探针页)"
                is ProbeTarget.Keyword -> {
                    val suffix = if (target.isFallback) " (词:${target.keyword})" else ""
                    RuleExtractor.buildSearchUrl(site, target.keyword, 1) to suffix
                }
            }
            val result = when (val res = fetcher.fetch(site, url)) {
                is FetchResult.Success -> {
                    val parsed = runCatching {
                        parserRegistry.parseSearch(site, res.html, res.finalUrl)
                    }
                    parsed.fold(
                        onSuccess = { items ->
                            if (items.isNotEmpty()) {
                                Triple(SiteHealthStatus.OK, res.latencyMs, "命中 ${items.size} 条$noteSuffix")
                            } else if (isStructurallyValidEmptyResponse(site, res.html, res.finalUrl)) {
                                Triple(SiteHealthStatus.NO_RESULTS, res.latencyMs, "结构正常但无命中结果$noteSuffix")
                            } else {
                                Triple(SiteHealthStatus.PARSE_ERROR, res.latencyMs, "HTTP 200 但未匹配到有效结构")
                            }
                        },
                        onFailure = { err ->
                            Triple(SiteHealthStatus.PARSE_ERROR, res.latencyMs, err.message ?: "解析异常")
                        },
                    )
                }
                is FetchResult.RedirectToMagnet -> {
                    Triple(SiteHealthStatus.PARSE_ERROR, res.latencyMs, "搜索页返回重定向")
                }
                is FetchResult.ChallengeRequired -> {
                    Triple(SiteHealthStatus.CF_CHALLENGE, res.latencyMs, "HTTP ${res.statusCode} 需过盾验证")
                }
                is FetchResult.HttpFailure -> {
                    Triple(SiteHealthStatus.HTTP_ERROR, res.latencyMs, res.message)
                }
                is FetchResult.NetworkFailure -> {
                    Triple(SiteHealthStatus.NETWORK_ERROR, res.latencyMs, res.message)
                }
            }
            lastResult = result
            if (result.first != SiteHealthStatus.NO_RESULTS) {
                return result
            }
        }

        return lastResult
    }

    companion object {
        const val DEFAULT_PROBE_KEYWORD = "ubuntu"
        val DEFAULT_FALLBACK_KEYWORDS = listOf("frieren", "inception")

        private val ANIME_HINTS = listOf("nyaa", "mikan", "dmhy", "tokyotosho", "tokyo-tosho", "acgrip", "acg.rip", "动漫", "蜜柑", "动画")
        private val MOVIE_HINTS = listOf("yts", "影视", "电影")
        private val SERIES_HINTS = listOf("eztv", "美剧")
        private val EMPTY_HTML_MARKERS = listOf(
            "no results",
            "nothing found",
            "0 results",
            "did not match",
            "no torrents found",
            "没有找到",
            "未找到",
            "暂无结果",
            "暂无资源",
            "未搜索到",
        )

        internal fun resolveProbeTargets(
            site: SiteRule,
            requestedKeyword: String? = null,
            explicitFallbacks: List<String>? = null,
            defaultProbeKeyword: String = DEFAULT_PROBE_KEYWORD,
        ): List<ProbeTarget> {
            val effectiveDefault = defaultProbeKeyword.trim().ifEmpty { DEFAULT_PROBE_KEYWORD }
            val cleanedRequest = requestedKeyword?.trim().orEmpty()
            val isExplicitCustomKeyword = cleanedRequest.isNotEmpty() &&
                !cleanedRequest.equals(effectiveDefault, ignoreCase = true)

            if (isExplicitCustomKeyword) {
                val list = mutableListOf<ProbeTarget>(ProbeTarget.Keyword(cleanedRequest, isFallback = false))
                explicitFallbacks.orEmpty().forEach { fb ->
                    val clean = fb.trim()
                    if (clean.isNotEmpty() && !clean.equals(cleanedRequest, ignoreCase = true)) {
                        list.add(ProbeTarget.Keyword(clean, isFallback = true))
                    }
                }
                return list
            }

            val targets = mutableListOf<ProbeTarget>()
            val seenKeywords = LinkedHashSet<String>()
            fun addKeyword(raw: String, isFallback: Boolean) {
                val clean = raw.trim()
                if (clean.isNotEmpty() && seenKeywords.add(clean.lowercase())) {
                    targets.add(ProbeTarget.Keyword(clean, isFallback = isFallback))
                }
            }

            val probeUrl = site.probeUrl.trim()
            if (probeUrl.startsWith("http://", ignoreCase = true) ||
                probeUrl.startsWith("https://", ignoreCase = true)
            ) {
                targets.add(ProbeTarget.DirectUrl(probeUrl))
            }

            if (site.probeKeyword.isNotBlank()) {
                addKeyword(site.probeKeyword, isFallback = false)
            } else {
                inferBuiltinProbeKeyword(site)?.let { hint ->
                    addKeyword(hint, isFallback = true)
                }
            }

            addKeyword(effectiveDefault, isFallback = targets.isNotEmpty())
            val fallbacks = explicitFallbacks ?: DEFAULT_FALLBACK_KEYWORDS
            fallbacks.forEach { addKeyword(it, isFallback = true) }
            return targets
        }

        internal fun inferBuiltinProbeKeyword(site: SiteRule): String? {
            val haystack = "${site.name} ${site.host}".lowercase()
            return when {
                ANIME_HINTS.any { haystack.contains(it) } -> "frieren"
                MOVIE_HINTS.any { haystack.contains(it) } -> "inception"
                SERIES_HINTS.any { haystack.contains(it) } -> "breaking"
                else -> null
            }
        }

        /**
         * Distinguishes a structurally valid empty response (e.g. a vertical site having zero
         * matches for a query) from fake-200 pages or broken selectors.
         */
        internal fun isStructurallyValidEmptyResponse(
            site: SiteRule,
            body: String,
            requestUrl: String,
        ): Boolean {
            val trimmed = body.trim()
            if (trimmed.isEmpty()) return false
            return when (site.sourceType) {
                SiteSourceType.PROWLARR -> isValidEmptyProwlarrJson(trimmed)
                SiteSourceType.JSON_API -> isValidEmptyGenericJson(site, trimmed)
                SiteSourceType.RSS -> isValidEmptyRssXml(trimmed, requestUrl)
                SiteSourceType.TORZNAB -> isValidEmptyTorznabXml(trimmed, requestUrl)
                SiteSourceType.HTML -> isValidEmptyHtml(trimmed)
            }
        }

        private fun isValidEmptyProwlarrJson(trimmed: String): Boolean {
            val root = runCatching { ApiParserHelpers.json.parseToJsonElement(trimmed) }.getOrNull()
                ?: return false
            return root is JsonArray && root.isEmpty()
        }

        private fun isValidEmptyGenericJson(site: SiteRule, trimmed: String): Boolean {
            val root = runCatching { ApiParserHelpers.json.parseToJsonElement(trimmed) }.getOrNull()
                ?: return false
            val clean = site.groupExpr.trim()
            if (clean.isEmpty() || clean == "$") {
                return root is JsonArray && root.isEmpty()
            }
            val segments = clean.removePrefix("$.").removePrefix("$")
                .split('.')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (segments.isEmpty()) return root is JsonArray && root.isEmpty()

            var parent: JsonElement = root
            for (i in 0 until segments.lastIndex) {
                val seg = segments[i]
                parent = when (parent) {
                    is JsonObject -> parent[seg] ?: return false
                    is JsonArray -> parent.getOrNull(seg.toIntOrNull() ?: return false) ?: return false
                    else -> return false
                }
            }
            val lastKey = segments.last()
            val target = when (parent) {
                is JsonObject -> parent[lastKey]
                is JsonArray -> parent.getOrNull(lastKey.toIntOrNull() ?: return false)
                else -> return false
            }
            if (target != null) {
                // Only empty arrays count as legitimate "no results"; non-empty arrays yielding 0 parsed items indicate schema drift.
                return target is JsonArray && target.isEmpty()
            }
            // Handle YTS-style responses such as `{"status":"ok","data":{"movie_count":0}}` where the array key is omitted.
            if (root is JsonObject && parent is JsonObject) {
                val statusOk = (root["status"] as? JsonPrimitive)?.contentOrNull.equals("ok", ignoreCase = true)
                val singular = lastKey.removeSuffix("s")
                val zeroCount = listOf("${lastKey}_count", "${singular}_count", "total", "count")
                    .mapNotNull { key -> (parent[key] as? JsonPrimitive)?.intOrNull }
                    .any { it == 0 }
                return statusOk && zeroCount
            }
            return false
        }

        private fun isValidEmptyRssXml(trimmed: String, requestUrl: String): Boolean {
            val doc = runCatching { Jsoup.parse(trimmed, requestUrl, Parser.xmlParser()) }.getOrNull()
                ?: return false
            if (doc.selectFirst("error") != null) return false
            val hasFeedRoot = doc.selectFirst("channel") != null || doc.selectFirst("feed") != null
            val hasEntries = doc.selectFirst("item, entry") != null
            return hasFeedRoot && !hasEntries
        }

        private fun isValidEmptyTorznabXml(trimmed: String, requestUrl: String): Boolean {
            val doc = runCatching { Jsoup.parse(trimmed, requestUrl, Parser.xmlParser()) }.getOrNull()
                ?: return false
            if (doc.selectFirst("error") != null) return false
            return doc.selectFirst("channel") != null && doc.selectFirst("item") == null
        }

        private fun isValidEmptyHtml(trimmed: String): Boolean {
            val lower = trimmed.lowercase()
            return EMPTY_HTML_MARKERS.any { lower.contains(it) }
        }
    }
}

data class PassiveHealthUpdate(
    val status: SiteHealthStatus,
    val latencyMs: Long?,
    val message: String,
)

/**
 * Translates live search outcomes into conservative health-status updates without extra requests.
 * Zero-hit results never downgrade existing healthy/vertical sites, and healthy sites require
 * consecutive failures before flipping to an error state.
 */
class PassiveSiteHealthTracker(
    private val failureThresholdForHealthySite: Int = 2,
) {
    private val lock = Any()
    private val consecutiveFailures = HashMap<Long, Int>()

    fun evaluate(
        siteId: Long,
        previousStatus: SiteHealthStatus,
        searchStatus: SiteSearchStatus,
        failureThresholdOverride: Int = failureThresholdForHealthySite,
    ): PassiveHealthUpdate? = synchronized(lock) {
        when (searchStatus) {
            is SiteSearchStatus.Success -> {
                consecutiveFailures.remove(siteId)
                if (searchStatus.count > 0) {
                    PassiveHealthUpdate(
                        status = SiteHealthStatus.OK,
                        latencyMs = searchStatus.latencyMs,
                        message = "搜索命中 ${searchStatus.count} 条",
                    )
                } else {
                    null
                }
            }
            is SiteSearchStatus.ChallengeRequired -> {
                consecutiveFailures.remove(siteId)
                PassiveHealthUpdate(
                    status = SiteHealthStatus.CF_CHALLENGE,
                    latencyMs = searchStatus.latencyMs,
                    message = "搜索触发反爬验证",
                )
            }
            is SiteSearchStatus.Failed -> {
                val failures = (consecutiveFailures[siteId] ?: 0) + 1
                consecutiveFailures[siteId] = failures
                val threshold = failureThresholdOverride.coerceAtLeast(1)
                if (previousStatus == SiteHealthStatus.OK && failures < threshold) {
                    return null
                }
                val health = if (searchStatus.reason.startsWith("HTTP ", ignoreCase = true)) {
                    SiteHealthStatus.HTTP_ERROR
                } else {
                    SiteHealthStatus.NETWORK_ERROR
                }
                PassiveHealthUpdate(
                    status = health,
                    latencyMs = searchStatus.latencyMs,
                    message = searchStatus.reason,
                )
            }
            SiteSearchStatus.Pending, SiteSearchStatus.Running -> null
        }
    }
}
