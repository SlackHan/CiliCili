package com.lanhan.cilicili.ui.search

import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteSourceType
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
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelSessionGuardTest {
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
    fun `cancelling resolveMagnet clears resolvingDedupKey`() = runTest(dispatcher) {
        val detailGate = CompletableDeferred<Unit>()
        val vm = viewModel(detailGate)
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()
        vm.submitSearch("ubuntu")
        advanceUntilIdle()
        val item = vm.uiState.value.displayedResults.first()
        assertTrue(item.magnetUri.isNullOrBlank())

        vm.executeMagnetAction(item, MagnetIntentAction.COPY)
        runCurrent()
        assertEquals(item.dedupKey, vm.uiState.value.resolvingDedupKey)

        vm.cancelSearch()
        advanceUntilIdle()
        assertNull(vm.uiState.value.resolvingDedupKey)

        vm.executeMagnetAction(item, MagnetIntentAction.COPY)
        runCurrent()
        vm.clearSearch()
        advanceUntilIdle()
        assertNull(vm.uiState.value.resolvingDedupKey)

        vm.submitSearch("ubuntu")
        advanceUntilIdle()
        vm.executeMagnetAction(vm.uiState.value.displayedResults.first(), MagnetIntentAction.COPY)
        runCurrent()
        vm.submitSearch("ubuntu")
        advanceUntilIdle()
        assertNull(vm.uiState.value.resolvingDedupKey)
        collectJob.cancel()
        detailGate.complete(Unit)
    }

    @Test
    fun `search session changes do not cancel in-flight bookmark batch copy`() = runTest(dispatcher) {
        val detailGate = CompletableDeferred<Unit>()
        val bookmark = Bookmark(
            dedupKey = "pending-bookmark",
            title = "Ubuntu unresolved",
            primarySiteId = 1L,
            primarySiteName = "TestSite",
            detailUrl = "https://example.org/detail/1",
            sourceNames = listOf("TestSite"),
        )
        val vm = viewModel(detailGate, FakeBookmarkStore(listOf(bookmark)))
        val effects = mutableListOf<SearchEffect>()
        val collectState = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        val collectEffects = launch(UnconfinedTestDispatcher(testScheduler)) { vm.effects.collect { effects += it } }
        advanceUntilIdle()

        vm.copyAllBookmarkedMagnets()
        runCurrent()
        vm.cancelSearch()
        vm.clearSearch()
        vm.submitSearch("ubuntu")
        runCurrent()
        detailGate.complete(Unit)
        advanceUntilIdle()

        assertTrue(effects.any { it is SearchEffect.CopyToClipboard && it.text.contains("magnet:") })
        collectState.cancel()
        collectEffects.cancel()
    }

    @Test
    fun `superseded search cleanup does not cancel the newer reveal timer`() = runTest(dispatcher) {
        val searchGate = CompletableDeferred<Unit>()
        val revealWindowMs = 400L
        val rule = testSiteRule(
            sourceType = SiteSourceType.HTML,
            healthStatus = SiteHealthStatus.OK,
            searchUrl = "https://example.org/search?q=[keyword]",
        ).copy(
            groupExpr = "css:div.item",
            titleExpr = "css:a",
            urlExpr = "css:a@href",
            magnetExpr = "",
        )
        val fetcher = FakeSiteFetcher { _, url ->
            searchGate.await()
            FetchResult.Success(
                html = """<html><body><div class="item"><a href="https://example.org/detail/1">Ubuntu unresolved</a></div></body></html>""",
                finalUrl = url,
                latencyMs = 8L,
            )
        }
        val vm = SearchViewModel(
            siteRuleStore = FakeSiteRuleStore(listOf(rule)),
            settingsStore = FakeSettingsStore(),
            bookmarkStore = FakeBookmarkStore(),
            searchHistoryStore = FakeSearchHistoryStore(),
            sessionStore = FakeSessionStore(),
            searchOrchestrator = SearchOrchestrator(fetcher),
            computeDispatcher = dispatcher,
            batchCoalesceMs = 0L,
            revealWindowMs = revealWindowMs,
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.submitSearch("alpha")
        runCurrent()
        assertTrue(vm.uiState.value.isSearching)
        assertFalse(vm.uiState.value.revealWindowElapsed)

        vm.submitSearch("beta")
        runCurrent()
        assertEquals("beta", vm.uiState.value.activeKeyword)
        assertTrue(vm.uiState.value.isSearching)
        assertFalse(vm.uiState.value.revealWindowElapsed)

        advanceTimeBy(revealWindowMs)
        runCurrent()
        assertTrue(vm.uiState.value.isSearching)
        assertTrue(vm.uiState.value.revealWindowElapsed)

        searchGate.complete(Unit)
        advanceUntilIdle()
        collectJob.cancel()
    }

    private fun viewModel(
        detailGate: CompletableDeferred<Unit>,
        bookmarkStore: FakeBookmarkStore = FakeBookmarkStore(),
    ): SearchViewModel {
        val rule = testSiteRule(
            sourceType = SiteSourceType.HTML,
            healthStatus = SiteHealthStatus.OK,
            searchUrl = "https://example.org/search?q=[keyword]",
        ).copy(
            groupExpr = "css:div.item",
            titleExpr = "css:a",
            urlExpr = "css:a@href",
            magnetExpr = "",
        )
        val fetcher = FakeSiteFetcher { _, url ->
            if (url.contains("/detail/")) {
                detailGate.await()
                FetchResult.Success(
                    html = """<html><body><a href="magnet:?xt=urn:btih:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa">dl</a></body></html>""",
                    finalUrl = url,
                    latencyMs = 8L,
                )
            } else {
                FetchResult.Success(
                    html = """<html><body><div class="item"><a href="https://example.org/detail/1">Ubuntu unresolved</a></div></body></html>""",
                    finalUrl = url,
                    latencyMs = 8L,
                )
            }
        }
        return SearchViewModel(
            siteRuleStore = FakeSiteRuleStore(listOf(rule)),
            settingsStore = FakeSettingsStore(),
            bookmarkStore = bookmarkStore,
            searchHistoryStore = FakeSearchHistoryStore(),
            sessionStore = FakeSessionStore(),
            searchOrchestrator = SearchOrchestrator(fetcher),
            computeDispatcher = dispatcher,
            batchCoalesceMs = 0L,
        )
    }
}
