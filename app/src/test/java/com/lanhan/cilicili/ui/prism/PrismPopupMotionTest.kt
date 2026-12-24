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

    @Test
    fun gooBranchPrefersDominantDropletWhenUnblendedAndClosing() {
        val anchor = Rect(left = 800f, top = 120f, right = 914f, bottom = 234f)
        val shrunkenPlatter = Rect(left = 834f, top = 154f, right = 880f, bottom = 200f)

        // Closing tail regression: blend <= 0.5f with droplet larger than shrunken platter
        // must keep the droplet contour instead of snapping to the tiny dot.
        assertEquals(
            PrismGoo.GooBranch.DOMINANT_DROPLET,
            PrismGoo.resolveOutlineBranch(a = shrunkenPlatter, radius = 23f, b = anchor, blend = 0.2f),
        )
        // Larger platter with a smaller droplet partially protruding outside hits DOMINANT_PLATTER.
        val protrudingSmallDroplet = Rect(left = 890f, top = 154f, right = 940f, bottom = 200f)
        assertEquals(
            PrismGoo.GooBranch.DOMINANT_PLATTER,
            PrismGoo.resolveOutlineBranch(a = anchor, radius = 57f, b = protrudingSmallDroplet, blend = 0.2f),
        )
        assertEquals(
            PrismGoo.GooBranch.DROPLET_ABSORBS_PLATTER,
            PrismGoo.resolveOutlineBranch(a = shrunkenPlatter, radius = 23f, b = anchor, blend = 20f),
        )
        assertEquals(
            PrismGoo.GooBranch.PLATTER_ONLY,
            PrismGoo.resolveOutlineBranch(a = anchor, radius = 20f, b = null, blend = 28f),
        )

        val largeCard = Rect(left = 314f, top = 96f, right = 914f, bottom = 816f)
        val absorbedDot = Rect(left = 600f, top = 400f, right = 630f, bottom = 430f)
        assertEquals(
            PrismGoo.GooBranch.PLATTER_ONLY,
            PrismGoo.resolveOutlineBranch(a = largeCard, radius = 60f, b = absorbedDot, blend = 28f),
        )

        val emergingCard = Rect(left = 740f, top = 180f, right = 940f, bottom = 420f)
        assertEquals(
            PrismGoo.GooBranch.FUSED,
            PrismGoo.resolveOutlineBranch(a = emergingCard, radius = 60f, b = anchor, blend = 84f),
        )
    }

    @Test
    fun openingDropletTracksOpenProgressWithoutLagOrRebound() {
        val anchor = Rect(left = 800f, top = 120f, right = 914f, bottom = 234f)
        val card = Rect(left = 314f, top = 96f, right = 914f, bottom = 816f)
        val samples = listOf(0f to 0f, 0.03f to 0.15f, 0.08f to 0.50f, 0.18f to 0.85f, 0.45f to 1f)

        var prevDropWidth = Float.MAX_VALUE
        var prevGlyphAlpha = Float.MAX_VALUE
        var prevContentAlpha = -1f
        samples.forEach { (elapsed, progress) ->
            val frame = PrismPopupMotion.computeOpeningFrame(
                elapsedSec = elapsed,
                openProgress = progress,
                cornerProgress = (1f - progress).coerceIn(0f, 1f),
                anchorRect = anchor,
                cardRect = card,
                density = density,
                placement = PopupPlacement.OverAnchor,
            )
            val dropWidth = frame.dropletRect!!.width
            assertTrue(
                "Opening droplet must shrink monotonically with openProgress (p=$progress): $dropWidth vs $prevDropWidth",
                dropWidth < prevDropWidth,
            )
            assertTrue(
                "Anchor glyph alpha must not rebound during open (p=$progress): ${frame.glyphAlpha} vs $prevGlyphAlpha",
                frame.glyphAlpha <= prevGlyphAlpha + 1e-4f,
            )
            assertTrue(
                "Content alpha must rise monotonically in [0, 1] (p=$progress): ${frame.contentAlpha}",
                frame.contentAlpha in 0f..1f && frame.contentAlpha >= prevContentAlpha - 1e-4f,
            )
            assertEquals(progress.coerceIn(0f, 1f), frame.glassMix, 1e-4f)
            assertEquals(progress.coerceIn(0f, 1f), frame.shadowStrength, 1e-4f)
            prevDropWidth = dropWidth
            prevGlyphAlpha = frame.glyphAlpha
            prevContentAlpha = frame.contentAlpha
        }
    }

    @Test
    fun returnLifecycleDisablesRimAndFadesToAnchor() {
        val anchor = Rect(left = 800f, top = 120f, right = 914f, bottom = 234f)
        val card = Rect(left = 314f, top = 96f, right = 914f, bottom = 816f)
        val snapshot = PopupClosingSnapshot(
            platter = card,
            radiusPx = 60f,
            droplet = null,
            progress = 1f,
            openTimeSec = 0.45f,
        )

        var prevGlassAlpha = 1.01f
        for (step in 0..10) {
            val t = step * 0.05f
            val p = (t / 0.50f).coerceIn(0f, 1f)
            val frame = PrismPopupMotion.computeReturnFrame(
                elapsedSec = t,
                returnProgress = p,
                start = snapshot,
                anchorRect = anchor,
                cardRect = card,
                density = density,
            )
            assertFalse("Rim must never render during return at t=$t", frame.allowRim)
            assertTrue("glassAlpha must not increase during return at t=$t", frame.glassAlpha <= prevGlassAlpha + 1e-4f)
            prevGlassAlpha = frame.glassAlpha
            if (step == 10) {
                assertEquals(0f, frame.gooBlendPx, 1e-4f)
                assertEquals(0f, frame.glassAlpha, 1e-4f)
                assertEquals(1f, frame.glyphAlpha, 1e-4f)
                assertEquals(anchor.width, frame.dropletRect!!.width, 1f)
            }
        }
    }
}
