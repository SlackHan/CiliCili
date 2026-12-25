package com.lanhan.cilicili.ui.prism

import android.app.Application
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * Robolectric regression coverage for the three-tier liquid glass degradation strategy,
 * asserting [liquidGlassTierLabel] and the capability helpers against the real runtime SDK:
 * API 26 frosted fallback, API 31 RenderEffect blur, API 33 and API 35 AGSL refraction.
 *
 * Kept to four distinct SDK sandboxes: Robolectric 4.14.1 can throw
 * FileSystemAlreadyExistsException when one JVM opens more than five distinct SDK sandboxes.
 * Linux defaults to native SQLite, which loads the native runtime on API 35+ and can hit the
 * same zip filesystem race while copying fonts; these SDK-int checks therefore pin legacy
 * SQLite and a stub [Application] so they never start [com.lanhan.cilicili.CiliApplication].
 * Every exact boundary (26, 29, 30, 31, 32, 33, 34, 35, 36) is covered by the plain JVM
 * [PrismLiquidGlassTierBoundaryTest].
 */
@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
@Config(application = Application::class)
class PrismLiquidGlassTierTest {

    private val frostedLabel = "高通透磨砂 + 顶底定向高光 (Android 8-11)"
    private val blurLabel = "双段式背景雾化 + 物理边缘高光 (Android 12)"
    private val agslLabel = "双段式雾化 + 实时 SDF 透镜折射 (Android 13+)"

    private fun assertTier(expected: LiquidGlassTier, expectedLabel: String) {
        assertEquals("SDK " + Build.VERSION.SDK_INT, expected, resolveLiquidGlassTier(Build.VERSION.SDK_INT))
        assertEquals("SDK " + Build.VERSION.SDK_INT, expectedLabel, liquidGlassTierLabel())
    }

    @Test
    @Config(sdk = [26], application = Application::class)
    fun api26UsesFrostedFallbackTier() {
        assertEquals(26, Build.VERSION.SDK_INT)
        assertTier(LiquidGlassTier.FrostedFallback, frostedLabel)
        assertFalse(supportsRenderEffectBlur())
        assertFalse(supportsAgslRefraction())
        assertFalse(canSampleLiveBackdrop(glassEnabled = true, useLiveBackdrop = true, hasBackdrop = true))
        assertFalse(canSampleLiveLensBackdrop(hasBackdrop = true))
    }

    @Test
    @Config(sdk = [31], application = Application::class)
    fun api31UsesRenderEffectBlurTier() {
        assertEquals(31, Build.VERSION.SDK_INT)
        assertTier(LiquidGlassTier.RenderEffectBlur, blurLabel)
        assertTrue(supportsRenderEffectBlur())
        assertFalse(supportsAgslRefraction())
        assertTrue(canSampleLiveBackdrop(glassEnabled = true, useLiveBackdrop = true, hasBackdrop = true))
        assertFalse(canSampleLiveLensBackdrop(hasBackdrop = true))
    }

    @Test
    @Config(sdk = [33], application = Application::class)
    fun api33UsesAgslRefractionTier() {
        assertEquals(33, Build.VERSION.SDK_INT)
        assertTier(LiquidGlassTier.AgslRefraction, agslLabel)
        assertTrue(supportsRenderEffectBlur())
        assertTrue(supportsAgslRefraction())
        assertTrue(canSampleLiveBackdrop(glassEnabled = true, useLiveBackdrop = true, hasBackdrop = true))
        assertTrue(canSampleLiveLensBackdrop(hasBackdrop = true))
    }

    @Test
    @Config(sdk = [35], application = Application::class)
    fun api35UsesAgslRefractionTier() {
        assertEquals(35, Build.VERSION.SDK_INT)
        assertTier(LiquidGlassTier.AgslRefraction, agslLabel)
        assertTrue(supportsRenderEffectBlur())
        assertTrue(supportsAgslRefraction())
        assertTrue(canSampleLiveBackdrop(glassEnabled = true, useLiveBackdrop = true, hasBackdrop = true))
        assertTrue(canSampleLiveLensBackdrop(hasBackdrop = true))
    }
}
