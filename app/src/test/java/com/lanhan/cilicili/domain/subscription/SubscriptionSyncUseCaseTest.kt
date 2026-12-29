package com.lanhan.cilicili.domain.subscription

import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.testutil.FakeRemoteTextFetcher
import com.lanhan.cilicili.testutil.FakeSiteRuleStore
import com.lanhan.cilicili.testutil.FakeSettingsStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionSyncUseCaseTest {

    @Test
    fun `runStartupBootstrap seeds rules once and skips sync within interval`() = runTest {
        val now = 100_000_000L
        val ruleStore = FakeSiteRuleStore()
        val settingsStore = FakeSettingsStore(
            AppSettings(
                autoSyncSubscription = true,
                subscriptionUrl = SubscriptionSources.OFFICIAL_GITHUB_RAW_URL,
                lastSubscriptionSyncAt = now - 3_600_000L, // 1h ago (< 24h)
                builtInPublicSourcesSeeded = false,
            ),
        )
        val fetcher = FakeRemoteTextFetcher()
        val useCase = SubscriptionSyncUseCase(ruleStore, settingsStore, fetcher) { now }

        useCase.runStartupBootstrap()

        assertEquals(1, ruleStore.ensureSeededCalls)
        assertEquals(1, ruleStore.seedMissingPublicSourcesCalls)
        assertTrue(settingsStore.current.builtInPublicSourcesSeeded)
        assertTrue(fetcher.requestedUrls.isEmpty())
    }

    @Test
    fun `runStartupBootstrap falls back to CDN mirror after interval and records success`() = runTest {
        val now = 200_000_000L
        val ruleStore = FakeSiteRuleStore().apply { importResultCount = 7 }
        val settingsStore = FakeSettingsStore(
            AppSettings(
                autoSyncSubscription = true,
                subscriptionUrl = SubscriptionSources.OFFICIAL_GITHUB_RAW_URL,
                lastSubscriptionSyncAt = 0L,
                builtInPublicSourcesSeeded = true,
            ),
        )
        val fetcher = FakeRemoteTextFetcher { url, _ ->
            if (url == SubscriptionSources.OFFICIAL_GITHUB_RAW_URL) {
                Result.failure(IllegalStateException("timeout"))
            } else {
                Result.success("""[{"id":1}]""")
            }
        }
        val useCase = SubscriptionSyncUseCase(ruleStore, settingsStore, fetcher) { now }

        useCase.runStartupBootstrap()

        assertEquals(
            listOf(
                SubscriptionSources.OFFICIAL_GITHUB_RAW_URL,
                SubscriptionSources.OFFICIAL_CDN_URL,
            ),
            fetcher.requestedUrls,
        )
        assertEquals(false, ruleStore.lastImportReplaceAll)
        assertEquals(true, ruleStore.lastImportDeactivateMissing)
        assertEquals(now, settingsStore.current.lastSubscriptionSyncAt)
        assertEquals("自动同步 新增 0 · 更新 7 · 停用 0", settingsStore.current.lastSubscriptionSyncSummary)
    }

    @Test
    fun `syncManual persists url and records parse failure cleanly`() = runTest {
        val ruleStore = FakeSiteRuleStore().apply {
            importException = IllegalArgumentException("bad json")
        }
        val settingsStore = FakeSettingsStore()
        val fetcher = FakeRemoteTextFetcher { _, _ -> Result.success("not-json") }
        val useCase = SubscriptionSyncUseCase(ruleStore, settingsStore, fetcher) { 123L }

        val result = useCase.syncManual("  https://custom.example/rules.json  ", replaceAll = false)

        assertTrue(result.isFailure)
        assertEquals("https://custom.example/rules.json", settingsStore.current.subscriptionUrl)
        assertTrue(settingsStore.current.lastSubscriptionSyncSummary.contains("手动同步 解析失败"))
    }
}
