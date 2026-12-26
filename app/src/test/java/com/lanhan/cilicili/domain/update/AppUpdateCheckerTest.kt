package com.lanhan.cilicili.domain.update

import com.lanhan.cilicili.data.network.HttpClientFactory
import com.lanhan.cilicili.data.network.SiteHttpFetcher
import com.lanhan.cilicili.data.network.SiteSessionStore
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `isNewerVersion handles v prefix, equal versions, and multi-digit segments`() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.2.2", "v1.3.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.2.2", "V1.3.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.2.2", "1.2.2"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.2.2", "v1.2.2"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.2.10", "1.2.2"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.2.2", "1.2.10"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.3.0", "v1.2.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.9.9", "v2.0.0"))
    }

    @Test
    fun `isNewerVersion strips pre-release and build metadata suffixes`() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.2.2", "v1.3.0-rc.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.2.2-beta.1", "v1.2.3+20261121"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.3.0", "v1.3.0-alpha.2+build.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.3.0", ""))
        assertFalse(AppUpdateChecker.isNewerVersion("1.3.0", "invalid-tag"))
    }

    @Test
    fun `parseReleaseJson selects apk asset download url and marks update available`() {
        val sampleJson = """
            {
              "tag_name": "v1.3.0",
              "name": "CiliCili v1.3.0 · 精密仪表体验升级",
              "body": "- 新增应用内检查更新\n- 新增本地稍后下载收藏夹\n- 新增搜索结果二次过滤与排除词",
              "published_at": "2026-11-21T12:00:00Z",
              "html_url": "https://github.com/SlackHan/CiliCili/releases/tag/v1.3.0",
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://github.com/SlackHan/CiliCili/releases/download/v1.3.0/checksums.txt",
                  "content_type": "text/plain"
                },
                {
                  "name": "CiliCili-v1.3.0-release.apk",
                  "browser_download_url": "https://github.com/SlackHan/CiliCili/releases/download/v1.3.0/CiliCili-v1.3.0-release.apk",
                  "content_type": "application/vnd.android.package-archive"
                }
              ]
            }
        """.trimIndent()

        val info = AppUpdateChecker.parseReleaseJson(
            rawJson = sampleJson,
            currentVersion = "1.2.2",
        )

        assertEquals("1.3.0", info.versionName)
        assertEquals("v1.3.0", info.tagName)
        assertEquals("CiliCili v1.3.0 · 精密仪表体验升级", info.title)
        assertTrue(info.changelog.contains("新增应用内检查更新"))
        assertEquals(
            "https://github.com/SlackHan/CiliCili/releases/download/v1.3.0/CiliCili-v1.3.0-release.apk",
            info.downloadUrl,
        )
        assertEquals("https://github.com/SlackHan/CiliCili/releases/tag/v1.3.0", info.htmlUrl)
        assertEquals("2026-11-21T12:00:00Z", info.publishedAt)
        assertTrue(info.hasUpdate)
    }

    @Test
    fun `parseReleaseJson falls back to html_url when no apk asset is attached`() {
        val sampleJson = """
            {
              "tag_name": "v1.2.2",
              "name": null,
              "body": null,
              "published_at": "2026-11-20T08:30:00Z",
              "html_url": "https://github.com/SlackHan/CiliCili/releases/tag/v1.2.2",
              "assets": []
            }
        """.trimIndent()

        val info = AppUpdateChecker.parseReleaseJson(
            rawJson = sampleJson,
            currentVersion = "1.2.2",
        )

        assertEquals("1.2.2", info.versionName)
        assertEquals("v1.2.2", info.tagName)
        assertEquals("v1.2.2", info.title)
        assertEquals("暂无版本变更说明", info.changelog)
        assertEquals("https://github.com/SlackHan/CiliCili/releases/tag/v1.2.2", info.downloadUrl)
        assertFalse(info.hasUpdate)
    }

    @Test
    fun `checkForUpdate falls back to releases atom when GitHub API returns HTTP 403 rate limit`() = runTest {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/latest" -> MockResponse()
                    .setResponseCode(403)
                    .setBody("""{"message":"API rate limit exceeded for 1.2.3.4"}""")
                "/releases.atom" -> MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/atom+xml; charset=utf-8")
                    .setBody(
                        """
                        <?xml version="1.0" encoding="UTF-8"?>
                        <feed xmlns="http://www.w3.org/2005/Atom">
                          <entry>
                            <id>tag:github.com,2008:Repository/1/v1.7.0-rc.1</id>
                            <updated>2026-12-24T00:00:00Z</updated>
                            <link rel="alternate" href="https://github.com/SlackHan/CiliCili/releases/tag/v1.7.0-rc.1"/>
                            <title>CiliCili v1.7.0-rc.1</title>
                            <content type="html">&lt;p&gt;Pre-release&lt;/p&gt;</content>
                          </entry>
                          <entry>
                            <id>tag:github.com,2008:Repository/1/v1.6.0</id>
                            <updated>2026-12-23T05:00:00Z</updated>
                            <link rel="alternate" href="https://github.com/SlackHan/CiliCili/releases/tag/v1.6.0"/>
                            <title>CiliCili v1.6.0</title>
                            <content type="html">&lt;ul&gt;&lt;li&gt;新增代理与公共 Tracker 注入&lt;/li&gt;&lt;/ul&gt;</content>
                          </entry>
                        </feed>
                        """.trimIndent(),
                    )
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
        try {
            val base = server.url("/").toString().trimEnd('/')
            val client = HttpClientFactory.create()
            val checker = AppUpdateChecker(
                remoteTextFetcher = SiteHttpFetcher({ client }, SiteSessionStore()),
                latestReleaseApiUrl = "$base/api/latest",
                releasesAtomUrl = "$base/releases.atom",
                latestReleaseWebUrl = "$base/releases/latest",
            )

            val result = checker.checkForUpdate("1.5.0")
            assertTrue(result.isSuccess)
            val info = result.getOrThrow()
            assertEquals("1.6.0", info.versionName)
            assertEquals("v1.6.0", info.tagName)
            assertTrue(info.hasUpdate)
            assertTrue(info.changelog.contains("新增代理与公共 Tracker 注入"))
            assertEquals(
                "https://github.com/SlackHan/CiliCili/releases/download/v1.6.0/CiliCili-v1.6.0.apk",
                info.downloadUrl,
            )
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `checkForUpdate falls back to web redirect when both API and atom fail`() = runTest {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/latest" -> MockResponse().setResponseCode(403).setBody("rate limit")
                "/releases.atom" -> MockResponse().setResponseCode(503).setBody("unavailable")
                "/releases/latest" -> MockResponse()
                    .setResponseCode(302)
                    .setHeader("Location", "/SlackHan/CiliCili/releases/tag/v1.6.0")
                "/SlackHan/CiliCili/releases/tag/v1.6.0" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("<html><title>Release v1.6.0</title></html>")
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
        try {
            val base = server.url("/").toString().trimEnd('/')
            val client = HttpClientFactory.create()
            val checker = AppUpdateChecker(
                remoteTextFetcher = SiteHttpFetcher({ client }, SiteSessionStore()),
                latestReleaseApiUrl = "$base/api/latest",
                releasesAtomUrl = "$base/releases.atom",
                latestReleaseWebUrl = "$base/releases/latest",
            )

            val result = checker.checkForUpdate("1.5.0")
            assertTrue(result.isSuccess)
            val info = result.getOrThrow()
            assertEquals("1.6.0", info.versionName)
            assertEquals("v1.6.0", info.tagName)
            assertTrue(info.hasUpdate)
            assertEquals(
                "https://github.com/SlackHan/CiliCili/releases/download/v1.6.0/CiliCili-v1.6.0.apk",
                info.downloadUrl,
            )
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `checkForUpdate returns pre-release entry when includePreRelease is enabled`() = runTest {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/releases.atom" -> MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/atom+xml; charset=utf-8")
                    .setBody(
                        """
                        <?xml version="1.0" encoding="UTF-8"?>
                        <feed xmlns="http://www.w3.org/2005/Atom">
                          <entry>
                            <id>tag:github.com,2008:Repository/1/v2.0.0-beta.1</id>
                            <updated>2026-12-26T00:00:00Z</updated>
                            <link rel="alternate" href="https://github.com/SlackHan/CiliCili/releases/tag/v2.0.0-beta.1"/>
                            <title>CiliCili v2.0.0-beta.1</title>
                            <content type="html">&lt;p&gt;Beta&lt;/p&gt;</content>
                          </entry>
                          <entry>
                            <id>tag:github.com,2008:Repository/1/v1.9.1</id>
                            <updated>2026-12-25T00:00:00Z</updated>
                            <link rel="alternate" href="https://github.com/SlackHan/CiliCili/releases/tag/v1.9.1"/>
                            <title>CiliCili v1.9.1</title>
                            <content type="html">&lt;p&gt;Stable&lt;/p&gt;</content>
                          </entry>
                        </feed>
                        """.trimIndent(),
                    )
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
        try {
            val base = server.url("/").toString().trimEnd('/')
            val client = HttpClientFactory.create()
            val checker = AppUpdateChecker(
                remoteTextFetcher = SiteHttpFetcher({ client }, SiteSessionStore()),
                latestReleaseApiUrl = "$base/api/latest",
                releasesAtomUrl = "$base/releases.atom",
                latestReleaseWebUrl = "$base/releases/latest",
            )
            val result = checker.checkForUpdate("1.9.1", includePreRelease = true).getOrThrow()
            assertEquals("v2.0.0-beta.1", result.tagName)
            assertTrue(result.hasUpdate)
        } finally {
            server.shutdown()
        }
    }
}
