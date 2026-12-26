package com.lanhan.cilicili.ui.settings

import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsProgressiveDisclosureTest {

    @Test
    fun `reset specs count modifications accurately and reset only the targeted scope`() {
        val defaults = AppSettings()
        SettingsResetScope.entries.forEach { scope ->
            assertEquals(0, SettingsResetSpecs.modifiedCount(defaults, scope))
        }

        val modified = defaults.copy(
            themeMode = ThemeMode.DARK,
            fontScalePercent = 115,
            dohProvider = DohProvider.CLOUDFLARE,
            retryCount = 2,
            defaultSortOption = SortOption.SEEDERS_DESC,
            maxConcurrency = 12,
            revealWindowMs = 0,
            syncDeactivateMissing = false,
            secureScreen = true,
            includePreReleaseUpdates = true,
        )

        assertEquals(1, SettingsResetSpecs.modifiedCount(modified, SettingsResetScope.APPEARANCE_BASIC))
        assertEquals(1, SettingsResetSpecs.modifiedCount(modified, SettingsResetScope.APPEARANCE_ADVANCED))
        assertEquals(2, SettingsResetSpecs.modifiedCount(modified, SettingsResetScope.APPEARANCE_ALL))
        assertEquals(1, SettingsResetSpecs.modifiedCount(modified, SettingsResetScope.DNS_BASIC))
        assertEquals(1, SettingsResetSpecs.modifiedCount(modified, SettingsResetScope.DNS_ADVANCED))
        assertEquals(1, SettingsResetSpecs.modifiedCount(modified, SettingsResetScope.ENGINE_BASIC))
        assertEquals(2, SettingsResetSpecs.modifiedCount(modified, SettingsResetScope.ENGINE_ADVANCED))
        assertEquals(1, SettingsResetSpecs.modifiedCount(modified, SettingsResetScope.SUBSCRIPTION_ADVANCED))
        assertEquals(1, SettingsResetSpecs.modifiedCount(modified, SettingsResetScope.PRIVACY_ADVANCED))
        assertEquals(1, SettingsResetSpecs.modifiedCount(modified, SettingsResetScope.DIAGNOSTICS))

        val resetEngineAdv = SettingsResetSpecs.reset(modified, SettingsResetScope.ENGINE_ADVANCED)
        assertEquals(0, SettingsResetSpecs.modifiedCount(resetEngineAdv, SettingsResetScope.ENGINE_ADVANCED))
        assertEquals(AppSettings.DEFAULT_MAX_CONCURRENCY, resetEngineAdv.maxConcurrency)
        assertEquals(AppSettings.DEFAULT_REVEAL_WINDOW_MS, resetEngineAdv.revealWindowMs)
        // Other scopes remain intact
        assertEquals(SortOption.SEEDERS_DESC, resetEngineAdv.defaultSortOption)
        assertEquals(ThemeMode.DARK, resetEngineAdv.themeMode)
        assertEquals(DohProvider.CLOUDFLARE, resetEngineAdv.dohProvider)
    }

    @Test
    fun `search index resolves basic, advanced, and multi-token queries to valid routes`() {
        assertTrue(SettingsSearchIndex.search("").isEmpty())
        assertTrue(SettingsSearchIndex.search("   ").isEmpty())

        val streamHits = SettingsSearchIndex.search("即时流式")
        assertTrue(streamHits.any { it.route == SettingsRoutes.ENGINE_ADVANCED && it.isAdvanced })

        val uaHits = SettingsSearchIndex.search("ua")
        assertTrue(uaHits.any { it.route == SettingsRoutes.DNS_ADVANCED })

        val fontHits = SettingsSearchIndex.search("字体 缩放")
        assertTrue(
            fontHits.any {
                it.route == SettingsRoutes.APPEARANCE &&
                    it.expandSectionKey == SettingsSearchIndex.KEY_APPEARANCE_ADVANCED
            },
        )

        val secureHits = SettingsSearchIndex.search("flag_secure")
        assertTrue(
            secureHits.any {
                it.route == SettingsRoutes.PRIVACY &&
                    it.expandSectionKey == SettingsSearchIndex.KEY_PRIVACY_ADVANCED
            },
        )

        val resetHits = SettingsSearchIndex.search("重置")
        assertTrue(resetHits.size >= 2)
    }
}
