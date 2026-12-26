package com.lanhan.cilicili.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupCodecTest {

    @Test
    fun `roundtrips settings with secret redaction by default and preserves secrets when opted in`() {
        val original = AppSettings(
            dohProvider = DohProvider.CUSTOM,
            customDohUrl = "https://dns.example.com/dns-query",
            dohIncludeIpv6 = true,
            dohFallbackToSystem = false,
            proxyConfig = ProxyConfig(
                mode = ProxyMode.HTTP,
                host = "proxy.local",
                port = 8080,
                username = "alice",
                password = "secret-password",
            ),
            bypassPrivateNetworks = false,
            proxyBypassList = "*.internal, example.org",
            customUserAgent = "CustomAgent/1.0",
            acceptLanguage = "en-US,en;q=0.9",
            maxResponseSizeMb = 24,
            retryCount = 2,
            maxConcurrency = 14,
            timeoutSeconds = 40,
            apiReadTimeoutSeconds = 75,
            detailCacheSize = 1024,
            defaultSortOption = SortOption.SEEDERS_DESC,
            defaultSortAscending = true,
            revealWindowMs = 600,
            strictRelevanceFilter = false,
            defaultAction = DefaultResultAction.COPY,
            downloaderPackage = "org.proninyaroslav.libretorrent",
            appendPublicTrackers = false,
            customTrackers = "udp://tracker.example.org:1337/announce",
            includeDisplayNameInMagnet = false,
            defaultProbeKeyword = "debian",
            passiveHealthTracking = false,
            passiveFailureThreshold = 4,
            themeMode = ThemeMode.DARK,
            colorStyle = ColorStyle.SOFT,
            seedColorArgb = 0xFFFF4F1FL,
            pureBlack = true,
            liquidGlass = false,
            fontScalePercent = 110,
            hapticFeedback = false,
            resultTitleMaxLines = 3,
            showResultDateAlways = true,
            showResultInfoHash = true,
            proNodeMode = true,
            subscriptionSyncIntervalHours = 72,
            syncDeactivateMissing = false,
            secureScreen = true,
            historyEnabled = false,
            historyLimit = 50,
            includePreReleaseUpdates = true,
            savedFilterTerms = listOf(SavedFilterTerm("4K", isExclude = false, pinned = true)),
        )

        val redactedJson = SettingsBackupCodec.encode(original, includeSecrets = false, exportedAt = 1234L)
        assertFalse(redactedJson.contains("secret-password"))
        val decodedRedacted = SettingsBackupCodec.decodeToSettings(redactedJson, AppSettings()).getOrThrow()
        assertEquals("", decodedRedacted.proxyConfig.username)
        assertEquals("", decodedRedacted.proxyConfig.password)
        assertEquals(DohProvider.CUSTOM, decodedRedacted.dohProvider)
        assertEquals("https://dns.example.com/dns-query", decodedRedacted.customDohUrl)
        assertEquals(14, decodedRedacted.maxConcurrency)
        assertEquals(72, decodedRedacted.subscriptionSyncIntervalHours)
        assertEquals(50, decodedRedacted.historyLimit)
        assertEquals(listOf(SavedFilterTerm("4K", isExclude = false, pinned = true)), decodedRedacted.savedFilterTerms)
        assertTrue(decodedRedacted.showResultInfoHash)
        assertTrue(decodedRedacted.includePreReleaseUpdates)

        val fullJson = SettingsBackupCodec.encode(original, includeSecrets = true, exportedAt = 1234L)
        assertTrue(fullJson.contains("secret-password"))
        val decodedFull = SettingsBackupCodec.decodeToSettings(fullJson, AppSettings()).getOrThrow()
        assertEquals("alice", decodedFull.proxyConfig.username)
        assertEquals("secret-password", decodedFull.proxyConfig.password)
    }

    @Test
    fun `clamps out-of-range values and rejects unsupported backup versions`() {
        val outOfRangeJson = """
            {
              "backupVersion": 1,
              "settings": {
                "maxConcurrency": 999,
                "timeoutSeconds": 1,
                "fontScalePercent": 200,
                "resultTitleMaxLines": 99,
                "historyLimit": 500
              }
            }
        """.trimIndent()
        val decoded = SettingsBackupCodec.decodeToSettings(outOfRangeJson).getOrThrow()
        assertEquals(AppSettings.MAX_CONCURRENCY, decoded.maxConcurrency)
        assertEquals(AppSettings.MIN_TIMEOUT_SECONDS, decoded.timeoutSeconds)
        assertEquals(AppSettings.MAX_FONT_SCALE_PERCENT, decoded.fontScalePercent)
        assertEquals(AppSettings.MAX_RESULT_TITLE_LINES, decoded.resultTitleMaxLines)
        assertEquals(AppSettings.MAX_HISTORY_LIMIT, decoded.historyLimit)

        val badVersion = """{"backupVersion": 99, "settings": {}}"""
        assertTrue(SettingsBackupCodec.decodeToSettings(badVersion).isFailure)
    }

    @Test
    fun `bookmark export helpers produce distinct magnet lines and JSON array`() {
        val list = listOf(
            Bookmark("k1", "A", "magnet:?xt=urn:btih:1111", "1111", "1 GB", 1024, "", 5, 1, "S1", null, listOf("S1"), 10L),
            Bookmark("k2", "B", "magnet:?xt=urn:btih:1111", "1111", "1 GB", 1024, "", 5, 1, "S1", null, listOf("S1"), 11L),
            Bookmark("k3", "C", null, null, "2 GB", 2048, "", null, 2, "S2", null, listOf("S2"), 12L),
        )
        assertEquals("magnet:?xt=urn:btih:1111", SettingsBackupCodec.formatBookmarksAsMagnetText(list))
        val json = SettingsBackupCodec.encodeBookmarksJson(list)
        assertTrue(json.startsWith("["))
        assertTrue(json.contains("\"title\": \"A\""))
    }
}
