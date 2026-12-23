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
            ruleRepository = SiteRuleRepository(context = null, dao = NoOpSiteRuleDao()),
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
            ruleRepository = SiteRuleRepository(context = null, dao = NoOpSiteRuleDao()),
        )

        val (status, _, _) = checker.probeSingleSite(cfSite, probeKeyword = "ubuntu")
        assertEquals(SiteHealthStatus.CF_CHALLENGE, status)
        assertEquals(1, server.requestCount)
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
        override suspend fun enableAll() = Unit
        override suspend fun deleteById(id: Long) = Unit
        override suspend fun deleteNonApiRules() = Unit
        override suspend fun getSelfHostedApiIds(): List<Long> = emptyList()
        override suspend fun deleteAll() = Unit
    }
}
