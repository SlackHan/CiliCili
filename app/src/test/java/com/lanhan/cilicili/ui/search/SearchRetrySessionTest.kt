package com.lanhan.cilicili.ui.search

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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class SearchRetrySessionTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `stale retry does not overwrite a newer search session`() = runTest(dispatcher) {
        val retryGate = CompletableDeferred<Unit>()
        var alphaCalls = 0
        val fetcher = FakeSiteFetcher { _, url ->
            when {
                url.contains("q=beta") -> FetchResult.Success(
                    html = """[{"title":"Beta fresh","size":1,"info_hash":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}]""",
                    finalUrl = url,
                    latencyMs = 10L,
                )
                url.contains("q=alpha") -> {
                    alphaCalls += 1
                    if (alphaCalls > 1) {
                        retryGate.await()
                        FetchResult.Success(
                            html = """[{"title":"Alpha stale","size":1,"info_hash":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}]""",
                            finalUrl = url,
                            latencyMs = 10L,
                        )
                    } else {
                        FetchResult.Success(
                            html = """[{"title":"Alpha first","size":1,"info_hash":"cccccccccccccccccccccccccccccccccccccccc"}]""",
                            finalUrl = url,
                            latencyMs = 10L,
                        )
                    }
                }
                else -> FetchResult.Success("[]", url, 10L)
            }
        }
        val vm = SearchViewModel(
            siteRuleStore = FakeSiteRuleStore(listOf(testSiteRule(healthStatus = SiteHealthStatus.OK))),
            settingsStore = FakeSettingsStore(),
            bookmarkStore = FakeBookmarkStore(),
            searchHistoryStore = FakeSearchHistoryStore(),
            sessionStore = FakeSessionStore(),
            searchOrchestrator = SearchOrchestrator(fetcher),
            computeDispatcher = dispatcher,
            batchCoalesceMs = 0L,
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.submitSearch("alpha")
        advanceUntilIdle()
        assertEquals("Alpha first", vm.uiState.value.displayedResults.first().title)

        // Force the next alpha fetch to look like a retry by rewriting the search URL match.
        // The retry uses the same keyword URL; gate it, then start a new search.
        vm.retrySiteSearch(1L)
        vm.submitSearch("beta")
        retryGate.complete(Unit)
        advanceUntilIdle()

        assertEquals("beta", vm.uiState.value.activeKeyword)
        assertTrue(vm.uiState.value.displayedResults.none { it.title.contains("stale") })
        assertEquals("Beta fresh", vm.uiState.value.displayedResults.first().title)
        collectJob.cancel()
    }
}
