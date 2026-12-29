package com.lanhan.cilicili.domain.tracker

import com.lanhan.cilicili.testutil.FakeRemoteTextFetcher
import com.lanhan.cilicili.testutil.FakeSettingsStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicTrackerRefreshUseCaseTest {
    @Test
    fun `refresh stores remote trackers and leaves custom trackers untouched`() = runTest {
        val settings = FakeSettingsStore(
            com.lanhan.cilicili.domain.model.AppSettings(customTrackers = "udp://custom.example:80/announce"),
        )
        val fetcher = FakeRemoteTextFetcher { _, _ ->
            Result.success("udp://remote.example:1337/announce\nhttps://tracker.example/announce")
        }
        val useCase = PublicTrackerRefreshUseCase(settings, fetcher) { 42L }
        val result = useCase.refresh()
        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrThrow())
        assertEquals(42L, settings.current.lastTrackerListRefreshAt)
        assertTrue(settings.current.remotePublicTrackers.contains("remote.example"))
        assertEquals("udp://custom.example:80/announce", settings.current.customTrackers)
    }
}
