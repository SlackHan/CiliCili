package com.lanhan.cilicili.ui.settings

import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.update.AppUpdateChecker
import com.lanhan.cilicili.testutil.FakeRemoteTextFetcher
import com.lanhan.cilicili.testutil.FakeSearchHistoryStore
import com.lanhan.cilicili.testutil.FakeSessionStore
import com.lanhan.cilicili.testutil.FakeSettingsStore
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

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
    fun `mutates settings, clears sessions, and checks release updates`() = runTest(testDispatcher) {
        val settingsStore = FakeSettingsStore()
        val sessionStore = FakeSessionStore().apply {
            save("example.org", "cf_clearance=abc", "TestUA")
        }
        val historyStore = FakeSearchHistoryStore(listOf("ubuntu", "debian"))
        val remoteFetcher = FakeRemoteTextFetcher { _, _ ->
            Result.success("""{"tag_name":"v2.0.0","name":"v2.0.0","body":"notes","assets":[]}""")
        }
        val vm = SettingsViewModel(
            settingsStore = settingsStore,
            sessionStore = sessionStore,
            searchHistoryStore = historyStore,
            updateChecker = AppUpdateChecker(remoteFetcher),
            currentVersionProvider = { "1.6.1" },
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.setDohProvider(DohProvider.CLOUDFLARE)
        vm.setColorStyle(ColorStyle.TINTED)
        vm.setProNodeMode(true)
        vm.clearCfSessions()
        vm.clearSearchHistory()
        advanceUntilIdle()

        assertEquals(DohProvider.CLOUDFLARE, vm.uiState.value.settings.dohProvider)
        assertEquals(ColorStyle.TINTED, vm.uiState.value.settings.colorStyle)
        assertTrue(vm.uiState.value.settings.proNodeMode)
        assertEquals(0, vm.uiState.value.verifiedCfHostCount)
        assertEquals(0, vm.uiState.value.historyCount)

        vm.checkForUpdate()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.latestRelease)
        assertEquals("2.0.0", vm.uiState.value.latestRelease?.versionName)

        vm.dismissUpdateDialog()
        advanceUntilIdle()
        assertNull(vm.uiState.value.latestRelease)

        // Up-to-date path emits message without opening dialog
        remoteFetcher.handler = { _, _ ->
            Result.success("""{"tag_name":"v1.6.1","name":"v1.6.1","body":"same","assets":[]}""")
        }
        vm.checkForUpdate()
        advanceUntilIdle()
        assertNull(vm.uiState.value.latestRelease)
        assertTrue(remoteFetcher.requestedUrls.size == 2)
        assertTrue(historyStore.recentKeywordsFlow.first().isEmpty())
        collectJob.cancel()
    }

    @Test
    fun `pro node mode defaults true and toggles true to false to true without dropping other settings`() = runTest(testDispatcher) {
        val settingsStore = FakeSettingsStore()
        val vm = SettingsViewModel(
            settingsStore = settingsStore,
            sessionStore = FakeSessionStore(),
            searchHistoryStore = FakeSearchHistoryStore(),
            updateChecker = AppUpdateChecker(FakeRemoteTextFetcher()),
            currentVersionProvider = { "1.8.0" },
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        advanceUntilIdle()
        assertEquals(true, vm.uiState.value.settings.proNodeMode)

        vm.setColorStyle(ColorStyle.TINTED)
        vm.setProNodeMode(false)
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.settings.proNodeMode)
        assertEquals(ColorStyle.TINTED, vm.uiState.value.settings.colorStyle)

        vm.setProNodeMode(true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.settings.proNodeMode)
        assertEquals(ColorStyle.TINTED, vm.uiState.value.settings.colorStyle)
        collectJob.cancel()
    }

    @Test
    fun `updates advanced settings, connectivity test, per-host CF clear, backup restore, and resets`() = runTest(testDispatcher) {
        val settingsStore = FakeSettingsStore()
        val sessionStore = FakeSessionStore().apply {
            save("a.example", "cf_clearance=1", "UA1")
            save("b.example", "cf_clearance=2", "UA2")
        }
        val historyStore = FakeSearchHistoryStore(listOf("k1", "k2", "k3"))
        val remoteFetcher = FakeRemoteTextFetcher { _, _ -> Result.success("") }
        val vm = SettingsViewModel(
            settingsStore = settingsStore,
            sessionStore = sessionStore,
            searchHistoryStore = historyStore,
            updateChecker = AppUpdateChecker(remoteFetcher),
            remoteTextFetcher = remoteFetcher,
            currentVersionProvider = { "1.10.0" },
        )
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.setCustomDoh("http://insecure.example/dns-query")
        advanceUntilIdle()
        assertEquals(DohProvider.SYSTEM, vm.uiState.value.settings.dohProvider)

        vm.setCustomDoh("https://dns.example.org/dns-query")
        vm.setFontScalePercent(115)
        vm.setRevealWindowMs(0)
        vm.setStrictRelevanceFilter(false)
        vm.setShowResultInfoHash(true)
        vm.setHistoryLimit(20)
        vm.setSubscriptionSyncIntervalHours(72)
        vm.addSavedFilterTerm("2160p", isExclude = false)
        vm.clearCfSessionHost("a.example")
        advanceUntilIdle()

        assertEquals(DohProvider.CUSTOM, vm.uiState.value.settings.dohProvider)
        assertEquals(115, vm.uiState.value.settings.fontScalePercent)
        assertEquals(0, vm.uiState.value.settings.revealWindowMs)
        assertEquals(false, vm.uiState.value.settings.strictRelevanceFilter)
        assertTrue(vm.uiState.value.settings.showResultInfoHash)
        assertEquals(72, vm.uiState.value.settings.subscriptionSyncIntervalHours)
        assertEquals(1, vm.uiState.value.settings.savedFilterTerms.size)
        assertEquals(listOf("b.example"), vm.uiState.value.verifiedCfHosts)

        val backup = vm.buildSettingsBackupJson(includeSecrets = false)
        vm.resetAllSettings()
        advanceUntilIdle()
        assertEquals(DohProvider.SYSTEM, vm.uiState.value.settings.dohProvider)
        assertEquals(100, vm.uiState.value.settings.fontScalePercent)

        vm.importSettingsBackupJson(backup)
        advanceUntilIdle()
        assertEquals(DohProvider.CUSTOM, vm.uiState.value.settings.dohProvider)
        assertEquals(115, vm.uiState.value.settings.fontScalePercent)

        vm.testConnectivity()
        advanceUntilIdle()
        assertEquals(true, vm.uiState.value.connectivityTest.succeeded)

        vm.ensureSectionExpanded(SettingsSearchIndex.KEY_APPEARANCE_ADVANCED)
        advanceUntilIdle()
        assertTrue(SettingsSearchIndex.KEY_APPEARANCE_ADVANCED in vm.uiState.value.expandedSections)
        vm.toggleSectionExpanded(SettingsSearchIndex.KEY_APPEARANCE_ADVANCED)
        advanceUntilIdle()
        assertTrue(SettingsSearchIndex.KEY_APPEARANCE_ADVANCED !in vm.uiState.value.expandedSections)

        vm.resetScope(SettingsResetScope.ENGINE_ADVANCED)
        advanceUntilIdle()
        assertEquals(1800, vm.uiState.value.settings.revealWindowMs)
        assertEquals(true, vm.uiState.value.settings.strictRelevanceFilter)
        assertEquals(115, vm.uiState.value.settings.fontScalePercent)
        collectJob.cancel()
    }
}
