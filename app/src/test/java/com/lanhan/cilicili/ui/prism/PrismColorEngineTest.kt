package com.lanhan.cilicili.ui.prism

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.ColorStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrismColorEngineTest {

    @Test
    fun lightModeAlternatesGrayAndPaperLevels() {
        val scheme = seededPrismColorScheme(
            seedColor = Color(0xFF007AFF),
            isDark = false,
            style = ColorStyle.VIVID,
        )
        val pageTone = toneOf(SurfaceLevel.Page.colorOf(scheme))
        val cardTone = toneOf(SurfaceLevel.Card.colorOf(scheme))
        val blockTone = toneOf(SurfaceLevel.Block.colorOf(scheme))
        val insetTone = toneOf(SurfaceLevel.Inset.colorOf(scheme))

        assertTrue("Expected card ($cardTone) > page ($pageTone)", cardTone > pageTone)
        assertTrue("Expected page ($pageTone) > inset ($insetTone)", pageTone > insetTone)
        assertTrue("Expected block ($blockTone) >= inset ($insetTone)", blockTone >= insetTone)
    }

    @Test
    fun darkModeMonotonicallyLightensAcrossLevels() {
        ColorStyle.entries.forEach { style ->
            val scheme = seededPrismColorScheme(
                seedColor = Color(0xFFFF4F1F),
                isDark = true,
                style = style,
            )
            val pageTone = toneOf(SurfaceLevel.Page.colorOf(scheme))
            val cardTone = toneOf(SurfaceLevel.Card.colorOf(scheme))
            val blockTone = toneOf(SurfaceLevel.Block.colorOf(scheme))
            val insetTone = toneOf(SurfaceLevel.Inset.colorOf(scheme))

            assertTrue("[$style] card ($cardTone) > page ($pageTone)", cardTone > pageTone)
            assertTrue("[$style] block ($blockTone) > card ($cardTone)", blockTone > cardTone)
            assertTrue("[$style] inset ($insetTone) > block ($blockTone)", insetTone > blockTone)
        }
    }

    @Test
    fun pureBlackSetsDarkPageToTrueBlackAndKeepsCardVisible() {
        val scheme = seededPrismColorScheme(
            seedColor = Color(0xFF007AFF),
            isDark = true,
            style = ColorStyle.VIVID,
            pureBlack = true,
        )
        assertEquals(Color.Black, SurfaceLevel.Page.colorOf(scheme))
        val cardTone = toneOf(SurfaceLevel.Card.colorOf(scheme))
        assertTrue("Card should stay clearly visible above black ($cardTone)", cardTone >= 9.0)
    }

    @Test
    fun elevatedLiftsDarkModeOnly() {
        val light = seededPrismColorScheme(Color(0xFF007AFF), isDark = false, style = ColorStyle.VIVID)
        assertEquals(light, light.elevated())

        val dark = seededPrismColorScheme(Color(0xFF007AFF), isDark = true, style = ColorStyle.VIVID)
        val elevated = dark.elevated()
        assertTrue(
            "Elevated dark page should be lighter than base page",
            toneOf(elevated.pageBackground) > toneOf(dark.pageBackground),
        )
    }

    @Test
    fun parseHexColorSupportsSixAndEightDigitHex() {
        assertEquals(0xFF007AFFL, parseHexColor("#007AFF"))
        assertEquals(0xFFFF4F1FL, parseHexColor("ff4f1f"))
        assertEquals(0xFF34C759L, parseHexColor("#8034C759"))
        assertEquals(null, parseHexColor("#12345"))
        assertEquals(null, parseHexColor("not-a-color"))
    }

    @Test
    fun prismCornerFitFollowsOneThirdRule() {
        assertEquals(PrismCorner.None, PrismCorner.fit(9.dp))
        assertEquals(PrismCorner.Xs, PrismCorner.fit(12.dp))
        assertEquals(PrismCorner.Sm, PrismCorner.fit(24.dp))
        assertEquals(PrismCorner.Md, PrismCorner.fit(48.dp))
        assertEquals(PrismCorner.Lg, PrismCorner.fit(64.dp))
        assertEquals(PrismCorner.Xl, PrismCorner.fit(72.dp))
        assertEquals(PrismCorner.Xxl, PrismCorner.fit(120.dp))
    }
}
