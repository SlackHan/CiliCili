package com.lanhan.cilicili.ui.prism

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrismPopupMotionTest {

    private val density = Density(density = 3f, fontScale = 1f)

    @Test
    fun overAnchorPlacementOverlapsAnchorTopAndClampsToScreen() {
        val anchor = Rect(left = 800f, top = 120f, right = 914f, bottom = 234f)
        val cardSize = Size(width = 600f, height = 720f)
        val rootSize = Size(width = 1080f, height = 2400f)

        val placed = PrismPopupMotion.resolvePopupTopLeft(
            anchorRect = anchor,
            cardSize = cardSize,
            rootSize = rootSize,
            statusTopPx = 90f,
            navBottomPx = 60f,
            alignEnd = true,
            placement = PopupPlacement.OverAnchor,
            density = density,
        )

        // alignEnd: right edge matches anchor.right (914 - 600 = 314)
        assertEquals(314f, placed.x, 0.5f)
        // OverAnchor: anchor.top (120) - 8dp (24px) = 96px (>= statusTopPx 90px)
        assertEquals(96f, placed.y, 0.5f)
    }

    @Test
    fun overAnchorClampsWithinBottomSafeArea() {
        val anchor = Rect(left = 40f, top = 2100f, right = 300f, bottom = 2200f)
        val cardSize = Size(width = 500f, height = 600f)
        val rootSize = Size(width = 1080f, height = 2400f)

        val placed = PrismPopupMotion.resolvePopupTopLeft(
            anchorRect = anchor,
            cardSize = cardSize,
            rootSize = rootSize,
            statusTopPx = 90f,
            navBottomPx = 60f,
            alignEnd = false,
            placement = PopupPlacement.OverAnchor,
            density = density,
        )

        // minX = 16dp = 48px
        assertEquals(48f, placed.x, 0.5f)
        // maxY = 2400 - 60 - 48 - 600 = 1692px
        assertEquals(1692f, placed.y, 0.5f)
    }

    @Test
    fun openingFrameStartsAtAnchorAndSettlesCleanly() {
        val anchor = Rect(left = 800f, top = 120f, right = 914f, bottom = 234f)
        val card = Rect(left = 314f, top = 96f, right = 914f, bottom = 816f)

        val start = PrismPopupMotion.computeOpeningFrame(
            elapsedSec = 0f,
            openProgress = 0f,
            cornerProgress = 1f,
            anchorRect = anchor,
            cardRect = card,
            density = density,
            placement = PopupPlacement.OverAnchor,
        )
        assertEquals(anchor.center.x, start.platterRect.center.x, 1f)
        assertEquals(anchor.center.y, start.platterRect.center.y, 1f)
        assertNotNull(start.dropletRect)
        assertEquals(anchor.width, start.dropletRect!!.width, 1f)
        assertEquals(0f, start.shadowStrength, 1e-4f)
        assertEquals(0f, start.glassMix, 1e-4f)
        assertEquals(0f, start.contentAlpha, 1e-4f)
        assertEquals(1f, start.glyphAlpha, 1e-4f)

        val settled = PrismPopupMotion.computeOpeningFrame(
            elapsedSec = 0.45f,
            openProgress = 1f,
            cornerProgress = 0f,
            anchorRect = anchor,
            cardRect = card,
            density = density,
            placement = PopupPlacement.OverAnchor,
        )
        assertEquals(card.center.x, settled.platterRect.center.x, 1.5f)
        assertEquals(card.center.y, settled.platterRect.center.y, 1.5f)
        assertEquals(1f, settled.contentScale, 0.01f)
        assertEquals(1f, settled.shadowStrength, 1e-4f)
        assertEquals(1f, settled.glassMix, 1e-4f)
        assertEquals(1f, settled.contentAlpha, 1e-4f)
        assertEquals(0f, settled.glyphAlpha, 1e-4f)
        assertTrue(settled.allowRim)
    }

    @Test
    fun returnFrameHonorsMidOpenSnapshotWithoutSnapping() {
        val anchor = Rect(left = 800f, top = 120f, right = 914f, bottom = 234f)
        val card = Rect(left = 314f, top = 96f, right = 914f, bottom = 816f)

        val midOpen = PrismPopupMotion.computeOpeningFrame(
            elapsedSec = 0.08f,
            openProgress = 0.55f,
            cornerProgress = 0.90f,
            anchorRect = anchor,
            cardRect = card,
            density = density,
            placement = PopupPlacement.OverAnchor,
        )
        val snapshot = PopupClosingSnapshot(
            platter = midOpen.platterRect,
            radiusPx = midOpen.platterRadiusPx,
            droplet = midOpen.dropletRect,
            progress = 0.55f,
            openTimeSec = 0.08f,
        )

        val retStart = PrismPopupMotion.computeReturnFrame(
            elapsedSec = 0f,
            returnProgress = 0f,
            start = snapshot,
            anchorRect = anchor,
            cardRect = card,
            density = density,
        )
        assertEquals(midOpen.platterRect.center.x, retStart.platterRect.center.x, 0.5f)
        assertEquals(midOpen.platterRect.center.y, retStart.platterRect.center.y, 0.5f)
        assertEquals(midOpen.platterRect.width, retStart.platterRect.width, 0.5f)
        assertEquals(midOpen.platterRadiusPx, retStart.platterRadiusPx, 0.5f)
        assertFalse(retStart.allowRim)

        val retEnd = PrismPopupMotion.computeReturnFrame(
            elapsedSec = 0.50f,
            returnProgress = 1f,
            start = snapshot,
            anchorRect = anchor,
            cardRect = card,
            density = density,
        )
        assertEquals(anchor.center.x, retEnd.platterRect.center.x, 0.5f)
        assertEquals(anchor.center.y, retEnd.platterRect.center.y, 0.5f)
        assertEquals(0f, retEnd.contentAlpha, 1e-4f)
        assertEquals(0f, retEnd.glassAlpha, 1e-4f)
        assertEquals(1f, retEnd.glyphAlpha, 1e-4f)
    }
}
