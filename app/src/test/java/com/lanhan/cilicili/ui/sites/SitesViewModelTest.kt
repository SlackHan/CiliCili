package com.lanhan.cilicili.ui.sites

import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteSearchStatus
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

    @Test
    fun `simple mode maps statuses, falls back enabled filter, and simplifies test summaries`() = runTest(testDispatcher) {
        assertEquals("可用", SiteHealthStatus.OK.displayLabel(proMode = false))
        assertEquals("需验证", SiteHealthStatus.CF_CHALLENGE.displayLabel(proMode = false))
        assertEquals("未检测", SiteHealthStatus.UNKNOWN.displayLabel(proMode = false))
        assertEquals("待确认", SiteHealthStatus.NO_RESULTS.displayLabel(proMode = false))
        assertEquals("不可用", SiteHealthStatus.HTTP_ERROR.displayLabel(proMode = false))
        assertEquals("不可用", SiteHealthStatus.NETWORK_ERROR.displayLabel(proMode = false))
        assertEquals("不可用", SiteHealthStatus.PARSE_ERROR.displayLabel(proMode = false))

        assertTrue(SiteHealthStatus.HTTP_ERROR.isFailed)
        assertTrue(SiteHealthStatus.PARSE_ERROR.isFailed)
        assertFalse(SiteHealthStatus.NO_RESULTS.isFailed)
        assertTrue(SiteHealthStatus.NO_RESULTS.isPendingOrUnknown)
        assertTrue(SiteHealthStatus.UNKNOWN.isPendingOrUnknown)
        assertFalse(SiteHealthStatus.CF_CHALLENGE.isFailed)
        assertFalse(SiteHealthStatus.OK.isFailed)

        assertTrue(testSiteRule(id = 20001L, sourceType = SiteSourceType.HTML).isUserCustomOrApiSource())
        assertTrue(testSiteRule(id = 10050L, sourceType = SiteSourceType.PROWLARR).isUserCustomOrApiSource())
        assertFalse(testSiteRule(id = 10105L, sourceType = SiteSourceType.JSON_API).isUserCustomOrApiSource())

        assertTrue(testSiteRule(healthStatus = SiteHealthStatus.PARSE_ERROR).canTryManualVerify())
        assertTrue(
            testSiteRule(healthStatus = SiteHealthStatus.HTTP_ERROR)
                .copy(lastErrorMessage = "HTTP 403")
                .canTryManualVerify(),
        )
        assertFalse(
            testSiteRule(healthStatus = SiteHealthStatus.HTTP_ERROR)
                .copy(lastErrorMessage = "HTTP 502")
                .canTryManualVerify(),
        )
        assertFalse(testSiteRule(healthStatus = SiteHealthStatus.OK).canTryManualVerify())
        assertFalse(testSiteRule(healthStatus = SiteHealthStatus.CF_CHALLENGE).canTryManualVerify())

        assertEquals(SiteFilterTab.ALL, effectiveSiteFilter(SiteFilterTab.ENABLED, proMode = false))
        assertEquals(SiteFilterTab.ENABLED, effectiveSiteFilter(SiteFilterTab.ENABLED, proMode = true))

        val okSimple = formatSingleSiteTestSummary(SiteSearchStatus.Success(3, 1200L), 3, proMode = false)
        assertEquals("可用 · 找到 3 条", okSimple)
        val failSimple = formatSingleSiteTestSummary(SiteSearchStatus.Failed("HTTP 502", 800L), 0, proMode = false)
        assertEquals("暂时不可用", failSimple)
        val failPro = formatSingleSiteTestSummary(SiteSearchStatus.Failed("HTTP 502", 800L), 0, proMode = true)
        assertEquals("失败: HTTP 502 (800ms)", failPro)

        val ruleStore = FakeSiteRuleStore(
            listOf(
                testSiteRule(id = 1L, name = "Enabled", enabled = true, healthStatus = SiteHealthStatus.OK),
                testSiteRule(id = 2L, name = "Disabled", enabled = false, healthStatus = SiteHealthStatus.UNKNOWN),
                testSiteRule(id = 3L, name = "VerticalEmpty", enabled = true, healthStatus = SiteHealthStatus.NO_RESULTS),
                testSiteRule(id = 4L, name = "Broken", enabled = true, healthStatus = SiteHealthStatus.HTTP_ERROR),
            ),
        )
        val settingsStore = FakeSettingsStore()
        val siteFetcher = FakeSiteFetcher { _, _ -> FetchResult.HttpFailure(502, "HTTP 502", 850L) }
        val remoteFetcher = FakeRemoteTextFetcher()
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

        settingsStore.setProNodeMode(true)
        vm.setFilter(SiteFilterTab.ENABLED)
        advanceUntilIdle()
        assertEquals(SiteFilterTab.ENABLED, vm.uiState.value.effectiveFilter)
        assertEquals(listOf("Enabled", "VerticalEmpty", "Broken"), vm.uiState.value.filteredRules.map { it.name })

        // Turning off pro mode drops the hidden ENABLED filter without losing items.
        settingsStore.setProNodeMode(false)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.proNodeMode)
        assertEquals(SiteFilterTab.ALL, vm.uiState.value.effectiveFilter)
        assertEquals(4, vm.uiState.value.filteredRules.size)

        // Closing unavailable sites disables only true failures and preserves NO_RESULTS vertical sites.
        vm.disableUnavailable()
        advanceUntilIdle()
        val afterDisable = ruleStore.allRulesFlow.first().associateBy { it.id }
        assertTrue(afterDisable.getValue(1L).enabled)
        assertTrue(afterDisable.getValue(3L).enabled)
        assertFalse(afterDisable.getValue(4L).enabled)

        // Single-site test in simple mode shows calm copy while persisting raw diagnostics.
        val enabledRule = ruleStore.allRulesFlow.first().first { it.id == 1L }
        vm.openInspect(enabledRule)
        vm.testSingleSite()
        advanceUntilIdle()
        assertEquals("暂时不可用", vm.uiState.value.inspectState?.testSummary)
        assertEquals(
            "HTTP 502",
            ruleStore.allRulesFlow.first().first { it.id == 1L }.lastErrorMessage,
        )
        collectJob.cancel()
    }

    @Test
    fun `formatSingleSiteTestSummary covers success, failure, challenge, and latency in both modes`() {
        assertEquals(
            "成功解析 3 条结果 (1200ms)",
            formatSingleSiteTestSummary(SiteSearchStatus.Success(3, 1200L), 3, proMode = true),
        )
        assertEquals(
            "成功解析 0 条结果 (40ms)",
            formatSingleSiteTestSummary(SiteSearchStatus.Success(0, 40L), 0, proMode = true),
        )
        assertEquals(
            "触发反爬验证 (640ms)",
            formatSingleSiteTestSummary(
                SiteSearchStatus.ChallengeRequired("https://example.org/cdn-cgi", 640L),
                0,
                proMode = true,
            ),
        )
        assertEquals(
            "失败: HTTP 502 (800ms)",
            formatSingleSiteTestSummary(SiteSearchStatus.Failed("HTTP 502", 800L), 0, proMode = true),
        )
        assertEquals(
            "失败:  (12ms)",
            formatSingleSiteTestSummary(SiteSearchStatus.Failed("", 12L), 0, proMode = true),
        )
        assertEquals(
            "完成",
            formatSingleSiteTestSummary(SiteSearchStatus.Pending, 0, proMode = true),
        )

        assertEquals(
            "可用 · 找到 3 条",
            formatSingleSiteTestSummary(SiteSearchStatus.Success(3, 1200L), 3, proMode = false),
        )
        assertEquals(
            "未命中测试词，状态待确认",
            formatSingleSiteTestSummary(SiteSearchStatus.Success(0, 40L), 0, proMode = false),
        )
        assertEquals(
            "需要验证后使用",
            formatSingleSiteTestSummary(
                SiteSearchStatus.ChallengeRequired("https://example.org/cdn-cgi", 640L),
                0,
                proMode = false,
            ),
        )
        assertEquals(
            "暂时不可用",
            formatSingleSiteTestSummary(SiteSearchStatus.Failed("HTTP 502", 800L), 0, proMode = false),
        )
        assertEquals(
            "暂时不可用",
            formatSingleSiteTestSummary(SiteSearchStatus.Failed("", 12L), 0, proMode = false),
        )
        assertEquals(
            "已完成检测",
            formatSingleSiteTestSummary(SiteSearchStatus.Running, 0, proMode = false),
        )
    }

    @Test
    fun `simple pro simple switching preserves diagnostics and restores enabled filter fallback`() = runTest(testDispatcher) {
        val broken = testSiteRule(
            id = 2L,
            name = "Broken",
            enabled = true,
            healthStatus = SiteHealthStatus.HTTP_ERROR,
        ).copy(lastErrorMessage = "HTTP 502 timeout", lastLatencyMs = 850L)
        val ruleStore = FakeSiteRuleStore(
            listOf(
                testSiteRule(id = 1L, name = "Enabled", enabled = true, healthStatus = SiteHealthStatus.OK)
                    .copy(lastErrorMessage = "命中 2 条", lastLatencyMs = 120L),
                broken,
                testSiteRule(id = 3L, name = "Disabled", enabled = false, healthStatus = SiteHealthStatus.UNKNOWN),
            ),
        )
        val settingsStore = FakeSettingsStore()
        settingsStore.setProNodeMode(false)
        val siteFetcher = FakeSiteFetcher { _, _ -> FetchResult.HttpFailure(502, "HTTP 502", 850L) }
        val vm = SitesViewModel(
            siteRuleStore = ruleStore,
            settingsStore = settingsStore,
            sessionStore = FakeSessionStore(),
            searchOrchestrator = SearchOrchestrator(siteFetcher),
            siteHealthChecker = SiteHealthChecker(siteFetcher, ruleStore),
            subscriptionSyncUseCase = SubscriptionSyncUseCase(ruleStore, settingsStore, FakeRemoteTextFetcher()),
            computeDispatcher = testDispatcher,
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.setFilter(SiteFilterTab.ENABLED)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.proNodeMode)
        assertEquals(SiteFilterTab.ENABLED, vm.uiState.value.activeFilter)
        assertEquals(SiteFilterTab.ALL, vm.uiState.value.effectiveFilter)
        assertEquals(listOf("Enabled", "Broken", "Disabled"), vm.uiState.value.filteredRules.map { it.name })
        assertEquals("HTTP 502 timeout", vm.uiState.value.allRules.first { it.id == 2L }.lastErrorMessage)

        settingsStore.setProNodeMode(true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.proNodeMode)
        assertEquals(SiteFilterTab.ENABLED, vm.uiState.value.activeFilter)
        assertEquals(SiteFilterTab.ENABLED, vm.uiState.value.effectiveFilter)
        assertEquals(listOf("Enabled", "Broken"), vm.uiState.value.filteredRules.map { it.name })
        assertEquals(3, vm.uiState.value.allRules.size)
        assertEquals("HTTP 502 timeout", vm.uiState.value.allRules.first { it.id == 2L }.lastErrorMessage)
        assertEquals(850L, vm.uiState.value.allRules.first { it.id == 2L }.lastLatencyMs)
        assertEquals(SiteHealthStatus.HTTP_ERROR, vm.uiState.value.allRules.first { it.id == 2L }.healthStatus)

        settingsStore.setProNodeMode(false)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.proNodeMode)
        assertEquals(SiteFilterTab.ENABLED, vm.uiState.value.activeFilter)
        assertEquals(SiteFilterTab.ALL, vm.uiState.value.effectiveFilter)
        assertEquals(listOf("Enabled", "Broken", "Disabled"), vm.uiState.value.filteredRules.map { it.name })
        assertEquals("HTTP 502 timeout", vm.uiState.value.allRules.first { it.id == 2L }.lastErrorMessage)
        assertEquals("命中 2 条", vm.uiState.value.allRules.first { it.id == 1L }.lastErrorMessage)
        collectJob.cancel()
    }

    @Test
    fun `pro mode single-site failure persists raw reason and formats diagnostic summary`() = runTest(testDispatcher) {
        val ruleStore = FakeSiteRuleStore(
            listOf(
                testSiteRule(id = 1L, name = "Broken", enabled = true, healthStatus = SiteHealthStatus.UNKNOWN),
            ),
        )
        val settingsStore = FakeSettingsStore()
        val siteFetcher = FakeSiteFetcher { _, _ -> FetchResult.HttpFailure(502, "HTTP 502", 850L) }
        val vm = SitesViewModel(
            siteRuleStore = ruleStore,
            settingsStore = settingsStore,
            sessionStore = FakeSessionStore(),
            searchOrchestrator = SearchOrchestrator(siteFetcher),
            siteHealthChecker = SiteHealthChecker(siteFetcher, ruleStore),
            subscriptionSyncUseCase = SubscriptionSyncUseCase(ruleStore, settingsStore, FakeRemoteTextFetcher()),
            computeDispatcher = testDispatcher,
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        settingsStore.setProNodeMode(true)
        advanceUntilIdle()
        vm.openInspect(ruleStore.allRulesFlow.first().first())
        vm.testSingleSite()
        advanceUntilIdle()

        assertEquals("失败: HTTP 502 (850ms)", vm.uiState.value.inspectState?.testSummary)
        val persisted = ruleStore.allRulesFlow.first().first { it.id == 1L }
        assertEquals("HTTP 502", persisted.lastErrorMessage)
        assertEquals(850L, persisted.lastLatencyMs)
        assertTrue(persisted.healthStatus.isFailed)
        collectJob.cancel()
    }

    @Test
    fun `simple mode failure keeps raw diagnostic after switching into pro inspect`() = runTest(testDispatcher) {
        val ruleStore = FakeSiteRuleStore(
            listOf(
                testSiteRule(id = 1L, name = "Broken", enabled = true, healthStatus = SiteHealthStatus.OK),
            ),
        )
        val settingsStore = FakeSettingsStore()
        settingsStore.setProNodeMode(false)
        val siteFetcher = FakeSiteFetcher { _, _ -> FetchResult.HttpFailure(502, "HTTP 502", 850L) }
        val vm = SitesViewModel(
            siteRuleStore = ruleStore,
            settingsStore = settingsStore,
            sessionStore = FakeSessionStore(),
            searchOrchestrator = SearchOrchestrator(siteFetcher),
            siteHealthChecker = SiteHealthChecker(siteFetcher, ruleStore),
            subscriptionSyncUseCase = SubscriptionSyncUseCase(ruleStore, settingsStore, FakeRemoteTextFetcher()),
            computeDispatcher = testDispatcher,
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        advanceUntilIdle()
        vm.openInspect(ruleStore.allRulesFlow.first().first())
        vm.testSingleSite()
        advanceUntilIdle()
        assertEquals("暂时不可用", vm.uiState.value.inspectState?.testSummary)
        assertEquals("HTTP 502", ruleStore.allRulesFlow.first().first().lastErrorMessage)

        settingsStore.setProNodeMode(true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.proNodeMode)
        val live = vm.uiState.value.allRules.first { it.id == 1L }
        assertEquals("HTTP 502", live.lastErrorMessage)
        assertEquals("HTTP 502 · 850ms", formatNodeCardStatusLine(live, proMode = true))
        assertEquals("不可用", formatNodeCardStatusLine(live, proMode = false))
        assertEquals("失败原因", nodeDiagnosticTitle(live.healthStatus))
        assertEquals("HTTP 502", nodeDiagnosticReason(live))
        collectJob.cancel()
    }
}
