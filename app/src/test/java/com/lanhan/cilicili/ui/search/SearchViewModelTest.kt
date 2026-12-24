package com.lanhan.cilicili.ui.search

import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.port.FetchResult
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import com.lanhan.cilicili.testutil.FakeBookmarkStore
import com.lanhan.cilicili.testutil.FakeSearchHistoryStore
import com.lanhan.cilicili.testutil.FakeSessionStore
import com.lanhan.cilicili.testutil.FakeSettingsStore
import com.lanhan.cilicili.testutil.FakeSiteFetcher
import com.lanhan.cilicili.testutil.FakeSiteRuleStore
import com.lanhan.cilicili.testutil.testSiteRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `typing query updates state without triggering search or history write`() = runTest(testDispatcher) {
        val historyStore = FakeSearchHistoryStore()
        val fetcher = FakeSiteFetcher { _, _ -> error("Should not fetch while typing") }
        val vm = SearchViewModel(
            siteRuleStore = FakeSiteRuleStore(listOf(testSiteRule(healthStatus = SiteHealthStatus.OK))),
            settingsStore = FakeSettingsStore(),
            bookmarkStore = FakeBookmarkStore(),
            searchHistoryStore = historyStore,
            sessionStore = FakeSessionStore(),
            searchOrchestrator = SearchOrchestrator(fetcher),
            computeDispatcher = testDispatcher,
            batchCoalesceMs = 0L,
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.onQueryChange("ubuntu")
        advanceUntilIdle()

        assertEquals("ubuntu", vm.uiState.value.query)
        assertEquals("", vm.uiState.value.activeKeyword)
        assertTrue(historyStore.recentKeywordsFlow.first().isEmpty())
        collectJob.cancel()
    }

    @Test
    fun `submitSearch streams results, filters noise, and skips history in incognito mode`() = runTest(testDispatcher) {
        val historyStore = FakeSearchHistoryStore()
        val settingsStore = FakeSettingsStore(AppSettings(incognitoMode = true))
        val fetcher = FakeSiteFetcher { _, _ ->
            FetchResult.Success(
                html = """
                    [
                      {"title":"Ubuntu 24.04 LTS","size":4000000000,"info_hash":"1111111111111111111111111111111111111111","seeders":120},
                      {"title":"Unrelated Movie 2026","size":2000000000,"info_hash":"2222222222222222222222222222222222222222","seeders":999}
                    ]
                """.trimIndent(),
                finalUrl = "https://example.org/search?q=ubuntu",
                latencyMs = 42L,
            )
        }
        val vm = SearchViewModel(
            siteRuleStore = FakeSiteRuleStore(listOf(testSiteRule(healthStatus = SiteHealthStatus.OK))),
            settingsStore = settingsStore,
            bookmarkStore = FakeBookmarkStore(),
            searchHistoryStore = historyStore,
            sessionStore = FakeSessionStore(),
            searchOrchestrator = SearchOrchestrator(fetcher),
            computeDispatcher = testDispatcher,
            batchCoalesceMs = 0L,
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        advanceUntilIdle()
        vm.submitSearch("ubuntu")
        advanceUntilIdle()

        assertEquals("ubuntu", vm.uiState.value.activeKeyword)
        assertEquals(1, vm.uiState.value.displayedResults.size)
        assertEquals("Ubuntu 24.04 LTS", vm.uiState.value.displayedResults.first().title)
        assertTrue(historyStore.recentKeywordsFlow.first().isEmpty())

        // Bookmark toggle works cleanly with domain Bookmark model
        val item = vm.uiState.value.displayedResults.first()
        vm.toggleBookmark(item)
        advanceUntilIdle()
        assertTrue(item.dedupKey in vm.uiState.value.bookmarkedKeys)
        assertEquals(1, vm.uiState.value.bookmarks.size)

        vm.toggleBookmark(item)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.bookmarkedKeys.isEmpty())
        collectJob.cancel()
    }

    @Test
    fun `passive health tracker promotes hits, ignores zero results, and tolerates one blip on healthy sites`() = runTest(testDispatcher) {
        val ruleStore = FakeSiteRuleStore(
            listOf(testSiteRule(id = 7L, name = "VerticalAnime", healthStatus = SiteHealthStatus.NO_RESULTS)),
        )
        var nextFetch: FetchResult = FetchResult.Success(
            html = """[{"title":"Frieren Ep01","size":100000000,"info_hash":"3333333333333333333333333333333333333333"}]""",
            finalUrl = "https://example.org/search?q=frieren",
            latencyMs = 123L,
        )
        val fetcher = FakeSiteFetcher { _, _ -> nextFetch }
        val vm = SearchViewModel(
            siteRuleStore = ruleStore,
            settingsStore = FakeSettingsStore(),
            bookmarkStore = FakeBookmarkStore(),
            searchHistoryStore = FakeSearchHistoryStore(),
            sessionStore = FakeSessionStore(),
            searchOrchestrator = SearchOrchestrator(fetcher),
            computeDispatcher = testDispatcher,
            batchCoalesceMs = 0L,
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        // Hit promotes NO_RESULTS -> OK
        advanceUntilIdle()
        vm.submitSearch("frieren")
        advanceUntilIdle()
        assertEquals(SiteHealthStatus.OK, ruleStore.allRulesFlow.first().first().healthStatus)

        // Zero hits on an unrelated query keeps OK intact
        nextFetch = FetchResult.Success("[]", "https://example.org/search?q=random", 55L)
        vm.submitSearch("random")
        advanceUntilIdle()
        assertEquals(SiteHealthStatus.OK, ruleStore.allRulesFlow.first().first().healthStatus)

        // Single transient failure does not flip OK; second consecutive failure does
        nextFetch = FetchResult.HttpFailure(503, "HTTP 503", 900L)
        vm.submitSearch("frieren")
        advanceUntilIdle()
        assertEquals(SiteHealthStatus.OK, ruleStore.allRulesFlow.first().first().healthStatus)

        vm.submitSearch("frieren")
        advanceUntilIdle()
        assertEquals(SiteHealthStatus.HTTP_ERROR, ruleStore.allRulesFlow.first().first().healthStatus)
        collectJob.cancel()
    }
}
