package com.lanhan.cilicili.domain.search

import com.lanhan.cilicili.data.local.SiteRuleDao
import com.lanhan.cilicili.data.local.SiteRuleEntity
import com.lanhan.cilicili.data.local.SiteRuleRepository
import com.lanhan.cilicili.data.network.HttpClientFactory
import com.lanhan.cilicili.data.network.SiteHttpFetcher
import com.lanhan.cilicili.data.network.SiteSessionStore
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRequestDto
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteRuleDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SiteHealthCheckerTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `probeSingleSite falls back to anime or movie keywords when ubuntu yields no results`() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.contains("q=ubuntu") -> MockResponse().setResponseCode(200).setBody("<rss><channel></channel></rss>")
                    path.contains("q=frieren") -> MockResponse().setResponseCode(200).setBody(
                        """
                        <rss version="2.0"><channel>
                          <item>
                            <title>[SubsPlease] Frieren - 01 (1080p)</title>
                            <link>magnet:?xt=urn:btih:1111111111111111111111111111111111111111</link>
                          </item>
                        </channel></rss>
                        """.trimIndent(),
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val baseUrl = server.url("/").toString().trimEnd('/')
        val animeRssSite = SiteRule.fromDto(
            SiteRuleDto(
                id = 10109L,
                name = "AnimeRss",
                sourceType = "RSS",
                request = SiteRequestDto(
                    mainUrl = baseUrl,
                    searchUrl = "$baseUrl/rss?q=[keyword]",
                ),
            ),
            sortOrder = 0,
        )

        val client = HttpClientFactory.create()
        val checker = SiteHealthChecker(
            fetcher = SiteHttpFetcher({ client }, SiteSessionStore()),
            ruleStore = SiteRuleRepository(context = null, dao = NoOpSiteRuleDao()),
        )

        val (status, _, msg) = checker.probeSingleSite(animeRssSite, probeKeyword = "ubuntu")
        assertEquals(SiteHealthStatus.OK, status)
        assertTrue(msg.orEmpty().contains("frieren"))
    }

    @Test
    fun `probeSingleSite does not waste fallback requests on HTTP or CF errors`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setHeader("cf-mitigated", "challenge")
                .setBody("Just a moment..."),
        )

        val baseUrl = server.url("/").toString().trimEnd('/')
        val cfSite = SiteRule.fromDto(
            SiteRuleDto(
                id = 10201L,
                name = "CfSite",
                sourceType = "RSS",
                request = SiteRequestDto(
                    mainUrl = baseUrl,
                    searchUrl = "$baseUrl/rss?q=[keyword]",
                ),
            ),
            sortOrder = 0,
        )

        val client = HttpClientFactory.create()
        val checker = SiteHealthChecker(
            fetcher = SiteHttpFetcher({ client }, SiteSessionStore()),
            ruleStore = SiteRuleRepository(context = null, dao = NoOpSiteRuleDao()),
        )

        val (status, _, _) = checker.probeSingleSite(cfSite, probeKeyword = "ubuntu")
        assertEquals(SiteHealthStatus.CF_CHALLENGE, status)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `probeSingleSite uses probeUrl first and distinguishes valid empty vs fake 200 HTML`() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/latest.json") -> MockResponse().setResponseCode(200).setBody(
                        """{"status":"ok","data":{"movies":[{"title":"Sample Movie","torrents":[{"hash":"1111111111111111111111111111111111111111"}]}]}}""",
                    )
                    path.startsWith("/empty-yts") -> MockResponse().setResponseCode(200).setBody(
                        """{"status":"ok","data":{"movie_count":0}}""",
                    )
                    path.startsWith("/broken-html") -> MockResponse().setResponseCode(200).setBody(
                        "<html><body><div>Welcome to our new layout</div></body></html>",
                    )
                    path.startsWith("/empty-html") -> MockResponse().setResponseCode(200).setBody(
                        "<html><body><p>No results found for your query.</p></body></html>",
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val baseUrl = server.url("/").toString().trimEnd('/')
        val client = HttpClientFactory.create()
        val checker = SiteHealthChecker(
            fetcher = SiteHttpFetcher({ client }, SiteSessionStore()),
            ruleStore = SiteRuleRepository(context = null, dao = NoOpSiteRuleDao()),
        )

        val probeUrlSite = SiteRule.fromDto(
            SiteRuleDto(
                id = 10108L,
                name = "YTS",
                sourceType = "JSON_API",
                probeKeyword = "inception",
                probeUrl = "$baseUrl/latest.json",
                request = SiteRequestDto(
                    mainUrl = baseUrl,
                    searchUrl = "$baseUrl/search?q=[keyword]",
                ),
                expressionModel = com.lanhan.cilicili.domain.model.ExpressionModelDto(
                    group = "data.movies",
                    title = "title",
                    magnet = "torrents.0.hash",
                ),
            ),
            sortOrder = 0,
        )
        val (okStatus, _, okMsg) = checker.probeSingleSite(probeUrlSite)
        assertEquals(SiteHealthStatus.OK, okStatus)
        assertEquals(1, server.requestCount)
        assertTrue(okMsg.orEmpty().contains("探针页"))

        // Explicit custom keyword that returns YTS empty movie_count:0 stays NO_RESULTS (not PARSE_ERROR).
        val emptyYtsSite = probeUrlSite.copy(searchUrl = "$baseUrl/empty-yts?q=[keyword]")
        val (emptyStatus, _, _) = checker.probeSingleSite(emptyYtsSite, probeKeyword = "nonexistent")
        assertEquals(SiteHealthStatus.NO_RESULTS, emptyStatus)

        // Broken HTML fake-200 without empty marker fails as PARSE_ERROR.
        val brokenHtmlSite = SiteRule.fromDto(
            SiteRuleDto(
                id = 10209L,
                name = "BrokenHtml",
                sourceType = "HTML",
                request = SiteRequestDto(
                    mainUrl = baseUrl,
                    searchUrl = "$baseUrl/broken-html?q=[keyword]",
                ),
                expressionModel = com.lanhan.cilicili.domain.model.ExpressionModelDto(
                    group = "//tr",
                    title = "./td[1]",
                    magnet = "./td[2]/a/@href",
                ),
            ),
            sortOrder = 1,
        )
        val (brokenStatus, _, _) = checker.probeSingleSite(brokenHtmlSite, probeKeyword = "customterm")
        assertEquals(SiteHealthStatus.PARSE_ERROR, brokenStatus)

        // Explicit empty HTML page stays NO_RESULTS.
        val emptyHtmlSite = brokenHtmlSite.copy(searchUrl = "$baseUrl/empty-html?q=[keyword]")
        val (emptyHtmlStatus, _, _) = checker.probeSingleSite(emptyHtmlSite, probeKeyword = "customterm")
        assertEquals(SiteHealthStatus.NO_RESULTS, emptyHtmlStatus)
    }

    private class NoOpSiteRuleDao : SiteRuleDao {
        override fun observeAll(): Flow<List<SiteRuleEntity>> = emptyFlow()
        override fun observeEnabled(): Flow<List<SiteRuleEntity>> = emptyFlow()
        override suspend fun getAll(): List<SiteRuleEntity> = emptyList()
        override suspend fun count(): Int = 0
        override suspend fun upsertAll(entities: List<SiteRuleEntity>) = Unit
        override suspend fun upsert(entity: SiteRuleEntity) = Unit
        override suspend fun setEnabled(id: Long, enabled: Boolean) = Unit
        override suspend fun disableByIds(ids: List<Long>) = Unit
        override suspend fun updateHealth(id: Long, status: String, latencyMs: Long?, checkedAt: Long, errorMessage: String?) = Unit
        override suspend fun enableOnlyHealthy() = Unit
        override suspend fun disableUnavailable() = Unit
        override suspend fun enableAll() = Unit
        override suspend fun deleteById(id: Long) = Unit
        override suspend fun deleteNonApiRules() = Unit
        override suspend fun getSelfHostedApiIds(): List<Long> = emptyList()
        override suspend fun deleteAll() = Unit
    }
}
