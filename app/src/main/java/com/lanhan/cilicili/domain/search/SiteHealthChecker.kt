package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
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
import java.util.concurrent.atomic.AtomicInteger

data class HealthCheckProgress(
    val completed: Int,
    val total: Int,
    val lastCheckedSite: String,
)

/**
 * Concurrently probes configured sites with a test keyword and persists health status & latency.
 */
class SiteHealthChecker(
    private val fetcher: SiteFetcher,
    private val ruleStore: SiteRuleStore,
    private val parserRegistry: SiteParserRegistry = SiteParserRegistry.default(),
) {
    fun checkAll(
        sites: List<SiteRule>,
        probeKeyword: String = "ubuntu",
        maxConcurrency: Int = 8,
    ): Flow<HealthCheckProgress> = channelFlow {
        val total = sites.size
        if (total == 0) return@channelFlow
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 12))
        val completed = AtomicInteger(0)

        sites.forEach { site ->
            launch {
                val (status, latency, errorMsg) = semaphore.withPermit {
                    probeSingleSite(site, probeKeyword)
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
        probeKeyword: String = DEFAULT_PROBE_KEYWORD,
        fallbackKeywords: List<String> = if (probeKeyword.trim().equals(DEFAULT_PROBE_KEYWORD, ignoreCase = true)) {
            DEFAULT_FALLBACK_KEYWORDS
        } else {
            emptyList()
        },
    ): Triple<SiteHealthStatus, Long?, String?> {
        val keywordsToTry = buildList {
            val primary = probeKeyword.trim().ifEmpty { DEFAULT_PROBE_KEYWORD }
            add(primary)
            fallbackKeywords.forEach { fb ->
                val clean = fb.trim()
                if (clean.isNotEmpty() && none { it.equals(clean, ignoreCase = true) }) {
                    add(clean)
                }
            }
        }

        var lastResult: Triple<SiteHealthStatus, Long?, String?> =
            Triple(SiteHealthStatus.UNKNOWN, null, "未检测")

        for ((index, keyword) in keywordsToTry.withIndex()) {
            val url = RuleExtractor.buildSearchUrl(site, keyword, 1)
            val result = when (val res = fetcher.fetch(site, url)) {
                is FetchResult.Success -> {
                    val parsed = runCatching {
                        parserRegistry.parseSearch(site, res.html, res.finalUrl)
                    }
                    parsed.fold(
                        onSuccess = { items ->
                            if (items.isNotEmpty()) {
                                val suffix = if (index > 0) " (词:$keyword)" else ""
                                Triple(SiteHealthStatus.OK, res.latencyMs, "命中 ${items.size} 条$suffix")
                            } else {
                                Triple(SiteHealthStatus.NO_RESULTS, res.latencyMs, "HTTP 200 但未解析到条目")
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
    }
}
