package com.lanhan.cilicili.ui.sites

import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.port.FetchResult
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import com.lanhan.cilicili.domain.search.SiteHealthChecker
import com.lanhan.cilicili.domain.subscription.SubscriptionSyncUseCase
import com.lanhan.cilicili.testutil.FakeRemoteTextFetcher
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SitesViewModelTest {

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
    fun `filters rules, keeps only healthy, syncs subscription, and adds api source`() = runTest(testDispatcher) {
        val ruleStore = FakeSiteRuleStore(
            listOf(
                testSiteRule(id = 1L, name = "Alpha", enabled = true, healthStatus = SiteHealthStatus.OK),
                testSiteRule(id = 2L, name = "Beta", enabled = true, healthStatus = SiteHealthStatus.NETWORK_ERROR),
            ),
        ).apply { importResultCount = 5 }
        val settingsStore = FakeSettingsStore()
        val siteFetcher = FakeSiteFetcher { _, _ -> FetchResult.Success("[]", "https://example.org", 10L) }
        val remoteFetcher = FakeRemoteTextFetcher { _, _ -> Result.success("""[{"id":1}]""") }
        val vm = SitesViewModel(
            siteRuleStore = ruleStore,
            settingsStore = settingsStore,
            sessionStore = FakeSessionStore(),
            searchOrchestrator = SearchOrchestrator(siteFetcher),
            siteHealthChecker = SiteHealthChecker(siteFetcher, ruleStore),
            subscriptionSyncUseCase = SubscriptionSyncUseCase(ruleStore, settingsStore, remoteFetcher),
            computeDispatcher = testDispatcher,
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.filteredRules.size)

        vm.setFilter(SiteFilterTab.HEALTHY)
        advanceUntilIdle()
        assertEquals(listOf("Alpha"), vm.uiState.value.filteredRules.map { it.name })

        vm.enableOnlyHealthy()
        advanceUntilIdle()
        val rulesAfter = ruleStore.allRulesFlow.first()
        assertTrue(rulesAfter.first { it.id == 1L }.enabled)
        assertFalse(rulesAfter.first { it.id == 2L }.enabled)

        vm.importFromUrl("https://mirror.example/sites_live.json", replaceAll = false)
        advanceUntilIdle()
        assertEquals("https://mirror.example/sites_live.json", settingsStore.current.subscriptionUrl)
        assertEquals(true, ruleStore.lastImportDeactivateMissing)

        vm.addApiSource(
            name = "Home Prowlarr",
            sourceType = SiteSourceType.PROWLARR,
            serverUrl = "http://100.64.0.1:9696",
            apiKey = "demo-key",
        )
        advanceUntilIdle()
        val added = ruleStore.allRulesFlow.first().first { it.name == "Home Prowlarr" }
        assertEquals(SiteSourceType.PROWLARR, added.sourceType)
        assertEquals("http://100.64.0.1:9696", added.mainUrl)
        assertEquals("demo-key", added.headers["X-Api-Key"])
        collectJob.cancel()
    }
}
