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
        probeKeyword: String = "ubuntu",
    ): Triple<SiteHealthStatus, Long?, String?> {
        val url = RuleExtractor.buildSearchUrl(site, probeKeyword, 1)
        return when (val res = fetcher.fetch(site, url)) {
            is FetchResult.Success -> {
                val parsed = runCatching {
                    parserRegistry.parseSearch(site, res.html, res.finalUrl)
                }
                parsed.fold(
                    onSuccess = { items ->
                        if (items.isNotEmpty()) {
                            Triple(SiteHealthStatus.OK, res.latencyMs, "命中 ${items.size} 条")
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
    }
}
