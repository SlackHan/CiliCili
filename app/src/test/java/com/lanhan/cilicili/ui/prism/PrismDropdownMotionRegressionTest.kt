package com.lanhan.cilicili.ui.prism

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Opening/return invariants that complement [PrismPopupMotionTest] without repeating
 * its placement, goo-branch, or monotonic droplet coverage.
 */
class PrismDropdownMotionRegressionTest {

    private val density = Density(density = 3f, fontScale = 1f)
    private val anchor = Rect(left = 800f, top = 120f, right = 914f, bottom = 234f)
    private val card = Rect(left = 314f, top = 96f, right = 914f, bottom = 816f)

    @Test
    fun openingFrameKeepsGlassVisibleAndRimEligibleFromTheFirstTick() {
        val start = PrismPopupMotion.computeOpeningFrame(
            elapsedSec = 0f,
            openProgress = 0f,
            cornerProgress = 1f,
            anchorRect = anchor,
            cardRect = card,
            density = density,
        )
        assertEquals(1f, start.glassAlpha, 0f)
        assertTrue(start.allowRim)
        assertTrue(start.contentScale >= 0.05f)
        assertEquals(4.0f, start.contentBlurDp, 0.05f)
        assertNotNull(start.dropletRect)
    }

    @Test
    fun openingContentStaysHiddenUntilProgressPassesTwelvePercent() {
        val hidden = PrismPopupMotion.computeOpeningFrame(
            elapsedSec = 0.02f,
            openProgress = 0.12f,
            cornerProgress = 0.88f,
            anchorRect = anchor,
            cardRect = card,
            density = density,
        )
        assertEquals(0f, hidden.contentAlpha, 1e-4f)

        val emerging = PrismPopupMotion.computeOpeningFrame(
            elapsedSec = 0.04f,
            openProgress = 0.30f,
            cornerProgress = 0.70f,
            anchorRect = anchor,
            cardRect = card,
            density = density,
        )
        assertTrue(emerging.contentAlpha > 0f)
        assertTrue(emerging.contentAlpha < 1f)
    }

    @Test
    fun openingWithoutAnchorOmitsDropletAndDip() {
        val start = PrismPopupMotion.computeOpeningFrame(
            elapsedSec = 0.05f,
            openProgress = 0.4f,
            cornerProgress = 0.6f,
            anchorRect = null,
            cardRect = card,
            density = density,
        )
        assertEquals(null, start.dropletRect)
        assertEquals(card.center.x, start.platterRect.center.x, 80f)
    }

    @Test
    fun returnFrameStartsFromClosingSnapshotAndNeverEnablesRim() {
        val midOpen = PrismPopupMotion.computeOpeningFrame(
            elapsedSec = 0.11f,
            openProgress = 0.62f,
            cornerProgress = 0.40f,
            anchorRect = anchor,
            cardRect = card,
            density = density,
        )
        val snapshot = PopupClosingSnapshot(
            platter = midOpen.platterRect,
            radiusPx = midOpen.platterRadiusPx,
            droplet = midOpen.dropletRect,
            progress = 0.62f,
            openTimeSec = 0.11f,
        )
        val retStart = PrismPopupMotion.computeReturnFrame(
            elapsedSec = 0f,
            returnProgress = 0f,
            start = snapshot,
            anchorRect = anchor,
            cardRect = card,
            density = density,
        )
        assertEquals(midOpen.platterRect.left, retStart.platterRect.left, 0.5f)
        assertEquals(midOpen.platterRect.top, retStart.platterRect.top, 0.5f)
        assertEquals(midOpen.platterRect.right, retStart.platterRect.right, 0.5f)
        assertEquals(midOpen.platterRect.bottom, retStart.platterRect.bottom, 0.5f)
        assertEquals(0f, retStart.rimStrengthBase, 0f)
        assertFalse(retStart.allowRim)
        assertEquals(0.62f, retStart.contentAlpha, 1e-4f)
    }

    @Test
    fun returnContentFadesOutWithinOneTenthSecond() {
        val snapshot = PopupClosingSnapshot(
            platter = card,
            radiusPx = 60f,
            droplet = anchor,
            progress = 1f,
            openTimeSec = 0.45f,
        )
        val midFade = PrismPopupMotion.computeReturnFrame(
            elapsedSec = 0.05f,
            returnProgress = 0.10f,
            start = snapshot,
            anchorRect = anchor,
            cardRect = card,
            density = density,
        )
        assertTrue(midFade.contentAlpha > 0f)
        assertTrue(midFade.contentAlpha < 1f)

        val faded = PrismPopupMotion.computeReturnFrame(
            elapsedSec = 0.10f,
            returnProgress = 0.20f,
            start = snapshot,
            anchorRect = anchor,
            cardRect = card,
            density = density,
        )
        assertEquals(0f, faded.contentAlpha, 1e-4f)
        assertFalse(faded.allowRim)
    }

    @Test
    fun returnWithoutAnchorFadesGlassWithRemainingProgress() {
        val snapshot = PopupClosingSnapshot(
            platter = card,
            radiusPx = 60f,
            droplet = null,
            progress = 1f,
            openTimeSec = 0.45f,
        )
        val start = PrismPopupMotion.computeReturnFrame(
            elapsedSec = 0f,
            returnProgress = 0f,
            start = snapshot,
            anchorRect = null,
            cardRect = card,
            density = density,
        )
        assertEquals(null, start.dropletRect)
        assertEquals(1f, start.glassAlpha, 1e-4f)

        val end = PrismPopupMotion.computeReturnFrame(
            elapsedSec = 0.50f,
            returnProgress = 1f,
            start = snapshot,
            anchorRect = null,
            cardRect = card,
            density = density,
        )
        assertEquals(0f, end.glassAlpha, 1e-4f)
        assertFalse(end.allowRim)
    }

    @Test
    fun cornersDelayMatchesFlClashThirtyFiveMilliseconds() {
        assertEquals(0.035f, PrismPopupMotion.CornersDelay, 0f)
        assertEquals(500, OverlaySprings.PopupDropletDismissMs)
        assertEquals(450, OverlaySprings.PopupOpenDurationMs)
    }
}
