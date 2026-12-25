package com.lanhan.cilicili.ui.prism

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source-level overlay and dropdown guards that complement [DesignSystemLintTest]
 * without repeating its unmount / `host?.remove` / pre-loop measure assertions.
 */
class PrismDropdownAntiFlickerLintTest {

    private fun mainSourceRoot(): File {
        val candidates = listOf(
            File("src/main/java/com/lanhan/cilicili"),
            File("app/src/main/java/com/lanhan/cilicili"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate main source directory")
    }

    private fun read(rel: String): String =
        File(mainSourceRoot(), rel).readText(Charsets.UTF_8)

    @Test
    fun overlayHostDispatchesBackOnlyToTopmostEntry() {
        val host = read("ui/prism/PrismOverlayHost.kt")
        assertTrue(host.contains("internal val topmostEntry"))
        assertTrue(host.contains("entries.lastOrNull()"))
        assertTrue(host.contains("internal fun dispatchBackToTopmost()"))
        assertTrue(host.contains("BackHandler(enabled = topEntry != null)"))
        assertTrue(host.contains("hostState.dispatchBackToTopmost()"))
        assertTrue(host.contains("Sheet(10)"))
        assertTrue(host.contains("Alert(20)"))
        assertTrue(host.contains("Menu(30)"))
        assertTrue(host.contains("it.id === id"))
    }

    @Test
    fun overlaySurfacesRegisterOnTheExpectedLayers() {
        val sheet = read("ui/prism/PrismBottomSheet.kt")
        val alert = read("ui/prism/PrismAlertDialog.kt")
        val menu = read("ui/prism/PrismDropdownMenu.kt")
        assertTrue(sheet.contains("layer = PrismOverlayLayer.Sheet"))
        assertTrue(alert.contains("layer = PrismOverlayLayer.Alert"))
        assertTrue(menu.contains("layer = PrismOverlayLayer.Menu"))
        assertTrue(sheet.contains("onBack = { dismissSmoothly() }"))
        assertTrue(alert.contains("onBack = { dismissSmoothly { currentOnDismissRequest() } }"))
        assertTrue(menu.contains("onBack = { currentOnDismiss() }"))
    }

    @Test
    fun sheetAndAlertDismissHelpersStayWiredToRuntimeGestures() {
        val sheet = read("ui/prism/PrismBottomSheet.kt")
        val alert = read("ui/prism/PrismAlertDialog.kt")
        assertTrue(sheet.contains("shouldDismissBottomSheetRelease("))
        assertTrue(sheet.contains("shouldDismissSheetOnScrimTap(isClosing)"))
        assertTrue(sheet.contains("sheetRubberBandOffsetPx(rawPx, rubberLimitPx)"))
        assertTrue(alert.contains("shouldDismissAlertOnScrimTap(isDismissing)"))
        assertTrue(alert.contains("alertDialogScale(entryProgress = e, isDismissing = isDismissing)"))
        assertTrue(alert.contains("OverlaySprings.AlertDismissMs"))
    }

    @Test
    fun dropdownOpenLoopPausesUntilCardIsMeasured() {
        val menu = read("ui/prism/PrismDropdownMenu.kt")
        val loopGuard = menu.indexOf("if (measuredCardSize == IntSize.Zero)")
        assertTrue("Open loop must pause while the card is unmeasured", loopGuard >= 0)
        val loopBody = menu.substring(loopGuard, menu.indexOf("hideAnchorIfReady()", loopGuard))
        assertTrue(loopBody.contains("lastNs = 0L"))
        assertTrue(loopBody.contains("return@withFrameNanos"))
        assertTrue(
            "Unmeasured menu content must stay fully transparent",
            menu.contains("alpha = if (measuredCardSize == IntSize.Zero) 0f else geom.contentAlpha"),
        )
    }

    @Test
    fun dropdownCloseCompletionRestoresAnchorThenUnmounts() {
        val menu = read("ui/prism/PrismDropdownMenu.kt")
        val closeStart = menu.indexOf("} else if (isMounted && !isClosing)")
        assertTrue("Expected dropdown close branch", closeStart >= 0)
        val closeEnd = menu.indexOf("if (isMounted && host != null)", closeStart)
        assertTrue("Expected overlay registration after the close branch", closeEnd > closeStart)
        val closeBody = menu.substring(closeStart, closeEnd)
        val hideIdx = closeBody.indexOf("hideAnchorIfReady()")
        val releaseIdx = closeBody.indexOf("releaseAnchor()")
        val unmountIdx = closeBody.indexOf("isMounted = false")
        val resetSizeIdx = closeBody.indexOf("measuredCardSize = IntSize.Zero")
        val removeIdx = closeBody.indexOf("host?.remove(overlayId)")
        assertTrue("Close branch must hide the anchor through the measured helper", hideIdx >= 0)
        assertTrue(releaseIdx >= 0)
        assertTrue("Anchor must be restored before unmount", unmountIdx > releaseIdx)
        assertTrue(resetSizeIdx > unmountIdx)
        assertTrue("Overlay must be removed after local unmount state", removeIdx > resetSizeIdx)
        assertTrue(menu.contains("if (isMounted && host != null)"))
        assertTrue(menu.contains("hideAnchorIfReady()"))
        assertTrue(
            "hideAnchorIfReady must call the shared measured-card helper",
            menu.contains("PrismPopupMotion.shouldHideDropdownAnchor("),
        )
        assertTrue(menu.contains("measuredCardSize = measuredCardSize"))
        assertTrue(menu.contains("hasSnapshot = target.hasSnapshot"))
        assertTrue(menu.contains("hasAnchorIcon = anchorIcon != null"))
        assertTrue(menu.contains("target.freezeSnapshot = true"))
        assertTrue(menu.contains("target.sourceAlpha = 0f"))
        assertTrue(menu.contains("anchor?.sourceAlpha = 1f"))
    }

    @Test
    fun dropdownOutsideTapAndClosingPointerGatesStayInPlace() {
        val menu = read("ui/prism/PrismDropdownMenu.kt")
        assertTrue(menu.contains("PrismPopupMotion.shouldDismissDropdownOnOutsideTap("))
        assertTrue(menu.contains("if (isClosing)"))
        assertTrue(menu.contains("down.consume()"))
        assertTrue(
            "Closing menus must swallow pointer events so taps cannot leak through",
            menu.contains("event.changes.forEach { it.consume() }"),
        )
    }
}
