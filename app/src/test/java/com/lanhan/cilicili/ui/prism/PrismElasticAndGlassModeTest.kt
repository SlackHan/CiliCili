package com.lanhan.cilicili.ui.prism

import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests covering boolean ultra-tier Liquid Glass optical resolution,
 * downscaled capture math, quantized scratch layer sizing, and FlClash `ElasticPress`.
 */
class PrismElasticAndGlassModeTest {

    @Test
    fun appSettingsDefaultsToLiquidGlassEnabled() {
        assertTrue(AppSettings().liquidGlass)
    }

    @Test
    fun ultraOpticsEnableDispersionAcrossAllKindsAndDualHazeOnBars() {
        listOf(
            LiquidGlassKind.Dock,
            LiquidGlassKind.BarButton,
            LiquidGlassKind.Pill,
            LiquidGlassKind.TintedPill,
            LiquidGlassKind.Menu,
            LiquidGlassKind.Dialog,
        ).forEach { kind ->
            listOf(false, true).forEach { isDark ->
                val optics = resolveGlassOptics(kind = kind, isDark = isDark)
                assertTrue("$kind/$isDark dispersion must be positive", optics.dispersionDp > 0.dp)
            }
        }

        val dockLight = resolveGlassOptics(LiquidGlassKind.Dock, isDark = false)
        assertTrue("Dock enables dual-stage haze", dockLight.hazeShare > 0.5f)
        assertTrue("Dock uses crisp low base blur", dockLight.blurDp < dockLight.hazeBlurDp)

        val barDark = resolveGlassOptics(LiquidGlassKind.BarButton, isDark = true)
        assertTrue("Bar button enables dual-stage haze", barDark.hazeShare > 0.4f)
    }

    @Test
    fun downscaleDivisorAndQuantizeLayerSizeBoundGpuScratchTargets() {
        assertEquals(1, computeCaptureDivisor(4f))
        assertEquals(2, computeCaptureDivisor(12f))
        assertEquals(3, computeCaptureDivisor(22f))
        assertEquals(4, computeCaptureDivisor(31.2f))
        assertEquals(4, computeCaptureDivisor(46.8f))

        assertEquals(10f, adjustedDownscaledBlurPx(10f, divisor = 1), 0.0001f)
        val scaledBlur = adjustedDownscaledBlurPx(31.2f, divisor = 4)
        assertTrue("Downscaled blur compensates linear softness", scaledBlur < 7.8f && scaledBlur > 7.7f)

        val s1 = quantizeLayerSize(101f, 33f, stepPx = 32)
        val s2 = quantizeLayerSize(127f, 64f, stepPx = 32)
        assertEquals(s1, s2)
        assertEquals(128, s1.width)
        assertEquals(64, s1.height)
    }

    @Test
    fun elasticPressSwellsOutwardAndStretchesAlongPullAxis() {
        val (restX, restY) = elasticPressScale(
            longestSidePx = 120f,
            widthPx = 120f,
            heightPx = 120f,
            liftValue = 0f,
            pullXPx = 0f,
            pullYPx = 0f,
            maxGrowthPx = 36f,
        )
        assertEquals(1f, restX, 0.0001f)
        assertEquals(1f, restY, 0.0001f)

        val (swellX, swellY) = elasticPressScale(
            longestSidePx = 120f,
            widthPx = 120f,
            heightPx = 120f,
            liftValue = 1f,
            pullXPx = 0f,
            pullYPx = 0f,
            maxGrowthPx = 36f,
        )
        assertTrue("Press must swell outward (> 1.0), not shrink", swellX > 1.2f && swellY > 1.2f)
        assertEquals(swellX, swellY, 0.0001f)

        val (dragX, dragY) = elasticPressScale(
            longestSidePx = 120f,
            widthPx = 120f,
            heightPx = 120f,
            liftValue = 1f,
            pullXPx = 24f,
            pullYPx = 0f,
            maxGrowthPx = 36f,
        )
        assertTrue("Horizontal pull must stretch scaleX beyond swell", dragX > swellX)
        assertEquals("Horizontal pull leaves scaleY at swell", swellY, dragY, 0.0001f)

        val (cappedX, _) = elasticPressScale(
            longestSidePx = 900f,
            widthPx = 900f,
            heightPx = 180f,
            liftValue = 1f,
            pullXPx = 0f,
            pullYPx = 0f,
            maxGrowthPx = 36f,
        )
        assertEquals("Large panel swell is capped by maxGrowthPx / longestSide", 1f + 36f / 900f, cappedX, 0.0001f)
    }
}
