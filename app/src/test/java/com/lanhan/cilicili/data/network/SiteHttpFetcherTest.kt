package com.lanhan.cilicili.data.network

import com.lanhan.cilicili.domain.model.SiteRequestDto
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteRuleDto
import com.lanhan.cilicili.domain.port.FetchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.charset.Charset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SiteHttpFetcherTest {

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
    fun `sniffs meta charset when HTTP Content-Type header omits charset`() = runTest {
        val gbkHtml = """<html><head><meta charset="gbk"></head><body>磁力搜索测试</body></html>"""
        val gbkBytes = gbkHtml.toByteArray(Charset.forName("GBK"))
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html")
                .setBody(okio.Buffer().write(gbkBytes)),
        )

        val baseUrl = server.url("/").toString().trimEnd('/')
        val rule = dummyRule(baseUrl)
        val client = HttpClientFactory.create()
        val fetcher = SiteHttpFetcher({ client }, SiteSessionStore())

        val result = fetcher.fetch(rule, "$baseUrl/test")
        assertTrue(result is FetchResult.Success)
        val html = (result as FetchResult.Success).html
        assertTrue(html.contains("磁力搜索测试"))
    }

    @Test
    fun `auto-invalidates cached CF session when server still returns challenge`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setHeader("cf-mitigated", "challenge")
                .setBody("<html><title>Just a moment...</title></html>"),
        )

        val baseUrl = server.url("/").toString().trimEnd('/')
        val sessionStore = SiteSessionStore()
        sessionStore.save(server.hostName, "cf_clearance=expired_cookie", "MockUA/1.0")
        assertNotNull(sessionStore.get(server.hostName))

        val client = HttpClientFactory.create()
        val fetcher = SiteHttpFetcher({ client }, sessionStore)

        val result = fetcher.fetch(dummyRule(baseUrl), "$baseUrl/search")
        assertTrue(result is FetchResult.ChallengeRequired)
        assertNull(sessionStore.get(server.hostName))
    }

    @Test
    fun `rejects response body exceeding configured maxResponseBytes`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("x".repeat(4096)),
        )

        val baseUrl = server.url("/").toString().trimEnd('/')
        val client = HttpClientFactory.create()
        val fetcher = SiteHttpFetcher({ client }, SiteSessionStore(), maxResponseBytes = 1024)

        val result = fetcher.fetch(dummyRule(baseUrl), "$baseUrl/huge")
        assertTrue(result is FetchResult.NetworkFailure)
        val failure = result as FetchResult.NetworkFailure
        assertTrue(failure.message.contains("上限"))
    }

    @Test
    fun `cancelling coroutine cancels underlying OkHttp call promptly`() = runTest {
        val requestStarted = CountDownLatch(1)
        val releaseServer = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requestStarted.countDown()
                releaseServer.await(10, TimeUnit.SECONDS)
                return MockResponse().setResponseCode(200).setBody("slow")
            }
        }

        val baseUrl = server.url("/").toString().trimEnd('/')
        val client = HttpClientFactory.create(timeoutSeconds = 15)
        val fetcher = SiteHttpFetcher({ client }, SiteSessionStore())

        val deferred = async {
            fetcher.fetch(dummyRule(baseUrl), "$baseUrl/slow")
        }
        var caughtCancel = false
        var elapsedMs = Long.MAX_VALUE
        try {
            assertTrue(
                "Expected request to reach MockWebServer before cancellation",
                withContext(Dispatchers.IO) { requestStarted.await(2, TimeUnit.SECONDS) },
            )
            val startMs = System.currentTimeMillis()
            deferred.cancel()
            try {
                deferred.await()
            } catch (_: CancellationException) {
                caughtCancel = true
            }
            elapsedMs = System.currentTimeMillis() - startMs
        } finally {
            deferred.cancel()
            releaseServer.countDown()
            client.dispatcher.cancelAll()
            client.connectionPool.evictAll()
        }

        assertTrue(caughtCancel)
        assertTrue("Expected prompt cancellation (< 2000ms), took ${elapsedMs}ms", elapsedMs < 2000)
    }

    @Test
    fun `returns RedirectToMagnet on 302 magnet location`() = runTest {
        val magnet = "magnet:?xt=urn:btih:1234567890abcdef1234567890abcdef12345678"
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", magnet),
        )

        val baseUrl = server.url("/").toString().trimEnd('/')
        val client = HttpClientFactory.create()
        val fetcher = SiteHttpFetcher({ client }, SiteSessionStore())

        val result = fetcher.fetch(dummyRule(baseUrl), "$baseUrl/dl")
        assertTrue(result is FetchResult.RedirectToMagnet)
        assertEquals(magnet, (result as FetchResult.RedirectToMagnet).magnetUri)
    }

    @Test
    fun `awaits deferred clientProvider initialization before issuing HTTP request`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

        val baseUrl = server.url("/").toString().trimEnd('/')
        val ready = kotlinx.coroutines.CompletableDeferred<okhttp3.OkHttpClient>()
        val fetcher = SiteHttpFetcher(
            clientProvider = { ready.await() },
            sessionStore = SiteSessionStore(),
        )

        val job = async { fetcher.fetch(dummyRule(baseUrl), "$baseUrl/gated") }
        delay(80)
        assertEquals("Request must not be sent before client is initialized", 0, server.requestCount)

        ready.complete(HttpClientFactory.create())
        val result = job.await()
        assertTrue(result is FetchResult.Success)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `applies custom User-Agent, Accept-Language, and retries transient HTTP 503`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("busy"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("recovered"))

        val baseUrl = server.url("/").toString().trimEnd('/')
        val client = HttpClientFactory.create()
        val fetcher = SiteHttpFetcher(
            clientProvider = { client },
            sessionStore = SiteSessionStore(),
            requestConfigProvider = {
                NetworkRequestConfig(
                    customUserAgent = "CustomBot/2.0",
                    acceptLanguage = "en-US,en;q=0.9",
                    retryCount = 1,
                )
            },
        )

        val result = fetcher.fetch(dummyRule(baseUrl), "$baseUrl/retry")
        assertTrue(result is FetchResult.Success)
        assertEquals("recovered", (result as FetchResult.Success).html)
        assertEquals(2, server.requestCount)
        val firstReq = server.takeRequest()
        assertEquals("CustomBot/2.0", firstReq.getHeader("User-Agent"))
        assertEquals("en-US,en;q=0.9", firstReq.getHeader("Accept-Language"))
    }

    private fun dummyRule(baseUrl: String): SiteRule = SiteRule.fromDto(
        SiteRuleDto(
            id = 1L,
            name = "TestSite",
            request = SiteRequestDto(mainUrl = baseUrl, searchUrl = "$baseUrl/s?q=[keyword]"),
        ),
        sortOrder = 0,
    )
}
