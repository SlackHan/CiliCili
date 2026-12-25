package com.lanhan.cilicili.ui.prism

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PrismOverlayDismissDecisionTest {

    private val sheetHeightPx = 1000f
    private val flingThresholdPxPerSec = 1100f * 3f // 1100.dp/s at density 3

    private fun dismiss(
        curPx: Float,
        velocityYPxPerSec: Float,
        sheetHeightPx: Float = this.sheetHeightPx,
        flingThresholdPxPerSec: Float = this.flingThresholdPxPerSec,
    ): Boolean = shouldDismissBottomSheetRelease(
        curPx = curPx,
        velocityYPxPerSec = velocityYPxPerSec,
        sheetHeightPx = sheetHeightPx,
        flingThresholdPxPerSec = flingThresholdPxPerSec,
    )

    @Test
    fun sheetReleaseConstantsMatchSnapSheetContract() {
        assertEquals(0.30f, SheetDismissThresholdFrac, 0f)
        assertEquals(1100f, SheetFlingDismissVelocityDpPerSec, 0f)
        assertEquals(0.099f, SheetReleaseProjectionSec, 0f)
        assertEquals(100f, SheetRubberBandExtentDp, 0f)
        assertEquals(0.55f, SheetRubberBandCoefficient, 0f)
    }

    @Test
    fun sheetReleaseBelowThirtyPercentWithoutFlingSettles() {
        assertFalse(dismiss(curPx = 0f, velocityYPxPerSec = 0f))
        assertFalse(dismiss(curPx = 299f, velocityYPxPerSec = 0f))
        // Exactly 30% is not past the threshold (`>`).
        assertFalse(dismiss(curPx = 300f, velocityYPxPerSec = 0f))
        assertTrue(dismiss(curPx = 300.1f, velocityYPxPerSec = 0f))
    }

    @Test
    fun sheetReleaseUsesNinetyNineMillisecondVelocityProjection() {
        // 200 + 1010.2 * 0.099 = 300.0098, just past 30% of 1000.
        assertTrue(dismiss(curPx = 200f, velocityYPxPerSec = 1010.2f))
        // 200 + 1000 * 0.099 = 299, still under 30% and under 1100.dp/s fling.
        assertFalse(dismiss(curPx = 200f, velocityYPxPerSec = 1000f))
        // Upward velocity can pull a past-threshold drag back under 30%.
        assertFalse(dismiss(curPx = 320f, velocityYPxPerSec = -300f))
    }

    @Test
    fun sheetFlingFasterThanElevenHundredDpPerSecondDismissesEvenNearRest() {
        // Tall sheet keeps the 0.099s projection under 30%, isolating the fling gate (`>`).
        val tallSheetPx = 100_000f
        assertFalse(
            dismiss(
                curPx = 10f,
                velocityYPxPerSec = flingThresholdPxPerSec,
                sheetHeightPx = tallSheetPx,
            ),
        )
        assertTrue(
            dismiss(
                curPx = 10f,
                velocityYPxPerSec = flingThresholdPxPerSec + 0.1f,
                sheetHeightPx = tallSheetPx,
            ),
        )
        assertTrue(dismiss(curPx = 0f, velocityYPxPerSec = 4000f, sheetHeightPx = tallSheetPx))
        assertFalse(dismiss(curPx = 0f, velocityYPxPerSec = -4000f, sheetHeightPx = tallSheetPx))
    }

    @Test
    fun sheetRubberBandOnlySoftensUpwardOverdrag() {
        val limit = 300f
        assertEquals(0f, sheetRubberBandOffsetPx(0f, limit), 0f)
        assertEquals(120f, sheetRubberBandOffsetPx(120f, limit), 0f)

        val small = sheetRubberBandOffsetPx(-30f, limit)
        val large = sheetRubberBandOffsetPx(-3000f, limit)
        assertTrue(small < 0f)
        assertTrue(large < small)
        assertTrue(abs(large) < limit)
        assertTrue(abs(small) < 30f)

        val expected = -limit * (1f - 1f / (30f * 0.55f / limit + 1f))
        assertEquals(expected, small, 1e-4f)
    }

    @Test
    fun sheetDragFractionClampsOverdragAndDismissTravel() {
        assertEquals(0f, sheetDragOffsetFraction(0f, 1000f), 0f)
        assertEquals(0.5f, sheetDragOffsetFraction(500f, 1000f), 1e-5f)
        assertEquals(-0.4f, sheetDragOffsetFraction(-900f, 1000f), 0f)
        assertEquals(1.15f, sheetDragOffsetFraction(2000f, 1000f), 0f)
        assertEquals(0f, sheetDragOffsetFraction(0f, 0f), 0f)
    }

    @Test
    fun sheetAndAlertScrimTapsDismissOnlyWhileOpen() {
        assertTrue(shouldDismissSheetOnScrimTap(isClosing = false))
        assertFalse(shouldDismissSheetOnScrimTap(isClosing = true))
        assertTrue(shouldDismissAlertOnScrimTap(isDismissing = false))
        assertFalse(shouldDismissAlertOnScrimTap(isDismissing = true))
    }

    @Test
    fun alertEntryScalesFromOneEighteenAndDismissHoldsScaleAtOne() {
        assertEquals(1.18f, OverlaySprings.AlertEntryScale, 0f)
        assertEquals(185, OverlaySprings.AlertDismissMs)
        assertEquals(1.18f, alertDialogScale(entryProgress = 0f, isDismissing = false), 1e-5f)
        assertEquals(1.09f, alertDialogScale(entryProgress = 0.5f, isDismissing = false), 1e-5f)
        assertEquals(1.0f, alertDialogScale(entryProgress = 1f, isDismissing = false), 1e-5f)
        assertEquals(1.0f, alertDialogScale(entryProgress = 0f, isDismissing = true), 0f)
        assertEquals(1.0f, alertDialogScale(entryProgress = 0.4f, isDismissing = true), 0f)
        assertEquals(1.0f, alertDialogScale(entryProgress = 1f, isDismissing = true), 0f)
    }

    @Test
    fun dropdownOutsideTapDismissesOnlyWhenOpenMeasuredAndOutsideCard() {
        val card = Rect(left = 100f, top = 80f, right = 340f, bottom = 420f)
        val measured = IntSize(240, 340)

        assertTrue(
            PrismPopupMotion.shouldDismissDropdownOnOutsideTap(
                isClosing = false,
                measuredCardSize = measured,
                cardRect = card,
                tapPosition = Offset(20f, 20f),
            ),
        )
        assertFalse(
            PrismPopupMotion.shouldDismissDropdownOnOutsideTap(
                isClosing = false,
                measuredCardSize = measured,
                cardRect = card,
                tapPosition = Offset(120f, 100f),
            ),
        )
        assertFalse(
            PrismPopupMotion.shouldDismissDropdownOnOutsideTap(
                isClosing = true,
                measuredCardSize = measured,
                cardRect = card,
                tapPosition = Offset(20f, 20f),
            ),
        )
        assertFalse(
            PrismPopupMotion.shouldDismissDropdownOnOutsideTap(
                isClosing = false,
                measuredCardSize = IntSize.Zero,
                cardRect = card,
                tapPosition = Offset(20f, 20f),
            ),
        )
        // Rect.contains is exclusive on the right/bottom edges.
        assertTrue(
            PrismPopupMotion.shouldDismissDropdownOnOutsideTap(
                isClosing = false,
                measuredCardSize = measured,
                cardRect = card,
                tapPosition = Offset(340f, 200f),
            ),
        )
        assertFalse(
            PrismPopupMotion.shouldDismissDropdownOnOutsideTap(
                isClosing = false,
                measuredCardSize = measured,
                cardRect = card,
                tapPosition = Offset(100f, 80f),
            ),
        )
    }

    @Test
    fun dropdownAnchorHidesOnlyAfterMeasureAndWhenAReplacementExists() {
        assertFalse(PrismPopupMotion.isCardMeasured(IntSize.Zero))
        assertTrue(PrismPopupMotion.isCardMeasured(IntSize(1, 0)))
        assertTrue(PrismPopupMotion.isCardMeasured(IntSize(0, 1)))

        assertFalse(
            PrismPopupMotion.shouldHideDropdownAnchor(
                measuredCardSize = IntSize.Zero,
                hasSnapshot = true,
                hasAnchorIcon = true,
            ),
        )
        assertFalse(
            PrismPopupMotion.shouldHideDropdownAnchor(
                measuredCardSize = IntSize(180, 220),
                hasSnapshot = false,
                hasAnchorIcon = false,
            ),
        )
        assertTrue(
            PrismPopupMotion.shouldHideDropdownAnchor(
                measuredCardSize = IntSize(180, 220),
                hasSnapshot = true,
                hasAnchorIcon = false,
            ),
        )
        assertTrue(
            PrismPopupMotion.shouldHideDropdownAnchor(
                measuredCardSize = IntSize(180, 220),
                hasSnapshot = false,
                hasAnchorIcon = true,
            ),
        )
    }
}
