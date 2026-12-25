package com.lanhan.cilicili.ui.prism

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h891dp")
class PrismOverlayHostComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun mountingOverlayRendersContentAndScrimDismissRemovesEntryAfterClockAdvance() {
        var lowerVisible by mutableStateOf(true)
        var dismissCount = 0

        composeTestRule.setContent {
            PrismComposeTestHost {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Page body",
                        modifier = Modifier.testTag(PrismComposeTags.PAGE),
                    )
                }
                if (lowerVisible) {
                    PrismTestOverlay(
                        id = rememberOverlayId(),
                        layer = PrismOverlayLayer.Alert,
                        label = "Lower overlay",
                        contentTag = PrismComposeTags.OVERLAY_LOWER,
                        scrimTag = PrismComposeTags.OVERLAY_LOWER_SCRIM,
                        onDismiss = {
                            dismissCount += 1
                            lowerVisible = false
                        },
                    )
                }
            }
        }

        composeTestRule.settleOverlayMotion()
        composeTestRule.onNodeWithText("Lower overlay").assertIsDisplayed()
        composeTestRule.onTaggedNode(PrismComposeTags.OVERLAY_LOWER).assertIsDisplayed()
        composeTestRule.onTaggedNode(PrismComposeTags.PAGE).assertIsDisplayed()

        composeTestRule.onTaggedNode(PrismComposeTags.OVERLAY_LOWER_SCRIM).performClick()
        composeTestRule.advanceOverlayClock(320L)

        assertEquals(1, dismissCount)
        assertFalse(lowerVisible)
        composeTestRule.onTaggedNode(PrismComposeTags.OVERLAY_LOWER).assertDoesNotExist()
        composeTestRule.onNodeWithText("Lower overlay").assertDoesNotExist()
        composeTestRule.onTaggedNode(PrismComposeTags.PAGE).assertIsDisplayed()
    }

    @Test
    fun invokingDismissCallbackRemovesMountedOverlayAfterClockAdvance() {
        var overlayVisible by mutableStateOf(true)
        var dismissInvoked = false

        composeTestRule.setContent {
            PrismComposeTestHost {
                Text(
                    text = "Page body",
                    modifier = Modifier.testTag(PrismComposeTags.PAGE),
                )
                if (overlayVisible) {
                    PrismTestOverlay(
                        id = rememberOverlayId(),
                        layer = PrismOverlayLayer.Sheet,
                        label = "Sheet overlay",
                        contentTag = PrismComposeTags.OVERLAY_LOWER,
                        scrimTag = PrismComposeTags.OVERLAY_LOWER_SCRIM,
                        onDismiss = {
                            dismissInvoked = true
                            overlayVisible = false
                        },
                    )
                }
            }
        }

        composeTestRule.settleOverlayMotion()
        composeTestRule.onNodeWithText("Sheet overlay").assertIsDisplayed()

        composeTestRule.runOnIdle {
            dismissInvoked = true
            overlayVisible = false
        }
        composeTestRule.advanceOverlayClock(320L)

        assertTrue(dismissInvoked)
        composeTestRule.onTaggedNode(PrismComposeTags.OVERLAY_LOWER).assertDoesNotExist()
        composeTestRule.onNodeWithText("Sheet overlay").assertDoesNotExist()
        composeTestRule.onTaggedNode(PrismComposeTags.PAGE).assertIsDisplayed()
    }

    @Test
    fun stackedOverlaysKeepLowerEntryMountedAfterTopDismiss() {
        var lowerVisible by mutableStateOf(true)
        var topVisible by mutableStateOf(true)
        var topDismissCount = 0
        var lowerDismissCount = 0

        composeTestRule.setContent {
            PrismComposeTestHost {
                Text(
                    text = "Page body",
                    modifier = Modifier.testTag(PrismComposeTags.PAGE),
                )
                if (lowerVisible) {
                    PrismTestOverlay(
                        id = rememberOverlayId(),
                        layer = PrismOverlayLayer.Sheet,
                        label = "Lower overlay",
                        contentTag = PrismComposeTags.OVERLAY_LOWER,
                        scrimTag = PrismComposeTags.OVERLAY_LOWER_SCRIM,
                        onDismiss = {
                            lowerDismissCount += 1
                            lowerVisible = false
                        },
                    )
                }
                if (topVisible) {
                    PrismTestOverlay(
                        id = rememberOverlayId(),
                        layer = PrismOverlayLayer.Alert,
                        label = "Top overlay",
                        contentTag = PrismComposeTags.OVERLAY_TOP,
                        scrimTag = PrismComposeTags.OVERLAY_TOP_SCRIM,
                        onDismiss = {
                            topDismissCount += 1
                            topVisible = false
                        },
                    )
                }
            }
        }

        composeTestRule.settleOverlayMotion()
        composeTestRule.onNodeWithText("Lower overlay").assertIsDisplayed()
        composeTestRule.onNodeWithText("Top overlay").assertIsDisplayed()
        composeTestRule.onTaggedNode(PrismComposeTags.OVERLAY_TOP).assertIsDisplayed()
        composeTestRule.onTaggedNode(PrismComposeTags.OVERLAY_LOWER).assertIsDisplayed()

        composeTestRule.onTaggedNode(PrismComposeTags.OVERLAY_TOP_SCRIM).performClick()
        composeTestRule.advanceOverlayClock(320L)

        assertEquals(1, topDismissCount)
        assertEquals(0, lowerDismissCount)
        assertTrue(lowerVisible)
        assertFalse(topVisible)
        composeTestRule.onTaggedNode(PrismComposeTags.OVERLAY_TOP).assertDoesNotExist()
        composeTestRule.onNodeWithText("Top overlay").assertDoesNotExist()
        composeTestRule.onTaggedNode(PrismComposeTags.OVERLAY_LOWER).assertIsDisplayed()
        composeTestRule.onNodeWithText("Lower overlay").assertIsDisplayed()
        composeTestRule.onTaggedNode(PrismComposeTags.PAGE).assertIsDisplayed()
    }
}
