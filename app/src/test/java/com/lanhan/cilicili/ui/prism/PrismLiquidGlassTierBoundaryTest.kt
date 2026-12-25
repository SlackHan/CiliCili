package com.lanhan.cilicili.ui.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM checks of the tier resolver and live-backdrop sampling gates using explicit SDK ints,
 * covering every tier boundary without spinning up Robolectric SDK sandboxes.
 */
class PrismLiquidGlassTierBoundaryTest {

    private val boundarySdks = listOf(26, 29, 30, 31, 32, 33, 34, 35, 36)

    private fun expectedTier(sdk: Int): LiquidGlassTier = when {
        sdk >= 33 -> LiquidGlassTier.AgslRefraction
        sdk >= 31 -> LiquidGlassTier.RenderEffectBlur
        else -> LiquidGlassTier.FrostedFallback
    }

    @Test
    fun tierBoundariesResolveFromExplicitSdkInt() {
        boundarySdks.forEach { sdk ->
            assertEquals("SDK $sdk", expectedTier(sdk), resolveLiquidGlassTier(sdk))
        }
        assertEquals(LiquidGlassTier.FrostedFallback, resolveLiquidGlassTier(30))
        assertEquals(LiquidGlassTier.RenderEffectBlur, resolveLiquidGlassTier(31))
        assertEquals(LiquidGlassTier.RenderEffectBlur, resolveLiquidGlassTier(32))
        assertEquals(LiquidGlassTier.AgslRefraction, resolveLiquidGlassTier(33))
    }

    @Test
    fun capabilityHelpersFollowTierBoundaries() {
        boundarySdks.forEach { sdk ->
            assertEquals("RenderEffect blur on SDK $sdk", sdk >= 31, supportsRenderEffectBlur(sdk))
            assertEquals("AGSL refraction on SDK $sdk", sdk >= 33, supportsAgslRefraction(sdk))
        }
    }

    @Test
    fun liveBackdropSamplingRequiresEveryGateAndApi31() {
        boundarySdks.forEach { sdk ->
            val expected = sdk >= 31
            assertEquals(
                "All gates open on SDK $sdk",
                expected,
                canSampleLiveBackdrop(glassEnabled = true, useLiveBackdrop = true, hasBackdrop = true, sdkInt = sdk),
            )
            assertFalse(
                "Disabled glass must not sample on SDK $sdk",
                canSampleLiveBackdrop(glassEnabled = false, useLiveBackdrop = true, hasBackdrop = true, sdkInt = sdk),
            )
            assertFalse(
                "Opt-out must not sample on SDK $sdk",
                canSampleLiveBackdrop(glassEnabled = true, useLiveBackdrop = false, hasBackdrop = true, sdkInt = sdk),
            )
            assertFalse(
                "Missing backdrop must not sample on SDK $sdk",
                canSampleLiveBackdrop(glassEnabled = true, useLiveBackdrop = true, hasBackdrop = false, sdkInt = sdk),
            )
            assertFalse(
                "All gates closed must not sample on SDK $sdk",
                canSampleLiveBackdrop(glassEnabled = false, useLiveBackdrop = false, hasBackdrop = false, sdkInt = sdk),
            )
        }
    }

    @Test
    fun dockLensSamplesLiveBackdropOnlyOnAgslTier() {
        boundarySdks.forEach { sdk ->
            assertEquals(
                "Lens live sampling on SDK $sdk",
                sdk >= 33,
                canSampleLiveLensBackdrop(hasBackdrop = true, sdkInt = sdk),
            )
            assertFalse(
                "Lens without backdrop must not sample on SDK $sdk",
                canSampleLiveLensBackdrop(hasBackdrop = false, sdkInt = sdk),
            )
        }
    }
}
