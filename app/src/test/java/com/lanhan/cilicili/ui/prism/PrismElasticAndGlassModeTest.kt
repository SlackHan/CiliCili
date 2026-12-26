package com.lanhan.cilicili.ui.prism

import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.LiquidGlassMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests covering three-tier [LiquidGlassMode] optical resolution and
 * FlClash `ElasticPress` outward swell / rubber-band directional stretch math.
 */
class PrismElasticAndGlassModeTest {

    @Test
    fun liquidGlassModeLabelsAndDerivedFlagMatchSpec() {
        assertEquals(listOf("无", "标准", "极致"), LiquidGlassMode.entries.map { it.label })
        assertFalse(AppSettings(liquidGlassMode = LiquidGlassMode.NONE).liquidGlass)
        assertTrue(AppSettings(liquidGlassMode = LiquidGlassMode.STANDARD).liquidGlass)
        assertTrue(AppSettings(liquidGlassMode = LiquidGlassMode.ULTRA).liquidGlass)
        assertEquals(LiquidGlassMode.ULTRA, AppSettings().liquidGlassMode)
    }

    @Test
    fun standardTierDisablesDualHazeAndDispersionWhileUltraEnablesBoth() {
        listOf(
            LiquidGlassKind.Dock,
            LiquidGlassKind.BarButton,
            LiquidGlassKind.Pill,
            LiquidGlassKind.TintedPill,
            LiquidGlassKind.Menu,
            LiquidGlassKind.Dialog,
        ).forEach { kind ->
            listOf(false, true).forEach { isDark ->
                val standard = resolveGlassOptics(kind = kind, mode = LiquidGlassMode.STANDARD, isDark = isDark)
                val ultra = resolveGlassOptics(kind = kind, mode = LiquidGlassMode.ULTRA, isDark = isDark)

                assertEquals("$kind/$isDark standard hazeShare", 0f, standard.hazeShare, 0.0001f)
                assertEquals("$kind/$isDark standard hazeBlur", 0.dp, standard.hazeBlurDp)
                assertEquals("$kind/$isDark standard dispersion", 0.dp, standard.dispersionDp)
                assertTrue("$kind/$isDark ultra dispersion must be positive", ultra.dispersionDp > 0.dp)
            }
        }

        val dockUltraLight = resolveGlassOptics(LiquidGlassKind.Dock, LiquidGlassMode.ULTRA, isDark = false)
        assertTrue("Ultra dock enables dual-stage haze", dockUltraLight.hazeShare > 0.5f)
        assertTrue("Ultra dock uses crisp low base blur", dockUltraLight.blurDp < dockUltraLight.hazeBlurDp)

        val barUltraDark = resolveGlassOptics(LiquidGlassKind.BarButton, LiquidGlassMode.ULTRA, isDark = true)
        assertTrue("Ultra bar button enables dual-stage haze", barUltraDark.hazeShare > 0.4f)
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
