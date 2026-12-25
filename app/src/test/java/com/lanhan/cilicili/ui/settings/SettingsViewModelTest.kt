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
    fun `pro node mode toggles false to true to false without dropping other settings`() = runTest(testDispatcher) {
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
        assertEquals(false, vm.uiState.value.settings.proNodeMode)

        vm.setColorStyle(ColorStyle.TINTED)
        vm.setProNodeMode(true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.settings.proNodeMode)
        assertEquals(ColorStyle.TINTED, vm.uiState.value.settings.colorStyle)

        vm.setProNodeMode(false)
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.settings.proNodeMode)
        assertEquals(ColorStyle.TINTED, vm.uiState.value.settings.colorStyle)
        collectJob.cancel()
    }
}
