package com.lanhan.cilicili.ui.prism

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class PrismAlertAndSheetComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun alertDialogRendersCopyAndConfirmInvokesOnConfirm() {
        var visible by mutableStateOf(true)
        var confirmCount = 0
        var dismissCount = 0

        composeTestRule.setContent {
            PrismComposeTestHost {
                Box(modifier = Modifier.fillMaxSize()) {
                    Text("Page body", modifier = Modifier.testTag(PrismComposeTags.PAGE))
                }
                if (visible) {
                    PrismAlertDialog(
                        onDismissRequest = {
                            dismissCount += 1
                            visible = false
                        },
                        title = "Delete bookmark",
                        message = "This cannot be undone",
                        confirmText = "Delete",
                        onConfirm = {
                            confirmCount += 1
                            visible = false
                        },
                        dismissText = "取消",
                        onDismiss = {
                            dismissCount += 1
                            visible = false
                        },
                    )
                }
            }
        }

        composeTestRule.settleOverlayMotion()
        composeTestRule.onNodeWithText("Delete bookmark").assertIsDisplayed()
        composeTestRule.onNodeWithText("This cannot be undone").assertIsDisplayed()
        composeTestRule.onNodeWithText("Delete").assertIsDisplayed()
        composeTestRule.onNodeWithText("取消").assertIsDisplayed()

        composeTestRule.onNodeWithText("Delete").performClick()
        composeTestRule.advanceOverlayClock(OverlaySprings.AlertDismissMs + 240L)

        assertEquals(1, confirmCount)
        assertEquals(0, dismissCount)
        assertFalse(visible)
        composeTestRule.onNodeWithText("Delete bookmark").assertDoesNotExist()
        composeTestRule.onTaggedNode(PrismComposeTags.PAGE).assertIsDisplayed()
    }

    @Test
    fun alertDialogCancelInvokesOnDismiss() {
        var visible by mutableStateOf(true)
        var confirmCount = 0
        var dismissCount = 0

        composeTestRule.setContent {
            PrismComposeTestHost {
                if (visible) {
                    PrismAlertDialog(
                        onDismissRequest = {
                            dismissCount += 1
                            visible = false
                        },
                        title = "Reset sources",
                        message = "Restore bundled defaults",
                        confirmText = "Reset",
                        onConfirm = {
                            confirmCount += 1
                            visible = false
                        },
                        dismissText = "取消",
                        onDismiss = {
                            dismissCount += 1
                            visible = false
                        },
                    )
                }
            }
        }

        composeTestRule.settleOverlayMotion()
        composeTestRule.onNodeWithText("Reset sources").assertIsDisplayed()
        composeTestRule.onNodeWithText("取消").performClick()
        composeTestRule.advanceOverlayClock(OverlaySprings.AlertDismissMs + 240L)

        assertEquals(0, confirmCount)
        assertEquals(1, dismissCount)
        assertFalse(visible)
        composeTestRule.onNodeWithText("Reset sources").assertDoesNotExist()
    }

    @Test
    fun alertDialogScrimTapInvokesDismissRequest() {
        var visible by mutableStateOf(true)
        var dismissRequestCount = 0

        composeTestRule.setContent {
            PrismComposeTestHost {
                if (visible) {
                    PrismAlertDialog(
                        onDismissRequest = {
                            dismissRequestCount += 1
                            visible = false
                        },
                        title = "Clear history",
                        message = "Remove recent queries",
                        confirmText = "Clear",
                        onConfirm = { visible = false },
                    )
                }
            }
        }

        composeTestRule.settleOverlayMotion()
        composeTestRule.onNodeWithText("Clear history").assertIsDisplayed()
        composeTestRule.onRoot().performTouchInput { click(Offset(8f, 8f)) }
        composeTestRule.advanceOverlayClock(OverlaySprings.AlertDismissMs + 240L)

        assertEquals(1, dismissRequestCount)
        assertFalse(visible)
        composeTestRule.onNodeWithText("Clear history").assertDoesNotExist()
    }

    @Test
    fun bottomSheetRendersContentWhenVisibleAndDismissesFromScrim() {
        var visible by mutableStateOf(true)
        var dismissCount = 0

        composeTestRule.setContent {
            PrismComposeTestHost {
                Box(modifier = Modifier.fillMaxSize()) {
                    Text("Page body", modifier = Modifier.testTag(PrismComposeTags.PAGE))
                }
                if (visible) {
                    PrismBottomSheet(
                        onDismissRequest = {
                            dismissCount += 1
                            visible = false
                        },
                    ) {
                        Text(
                            text = "Magnet details",
                            modifier = Modifier.testTag(PrismComposeTags.SHEET_BODY),
                        )
                    }
                }
            }
        }

        composeTestRule.settleOverlayMotion(1_000L)
        composeTestRule.onNodeWithText("Magnet details").assertIsDisplayed()
        composeTestRule.onTaggedNode(PrismComposeTags.SHEET_BODY).assertIsDisplayed()

        composeTestRule.onRoot().performTouchInput { click(Offset(8f, 8f)) }
        composeTestRule.advanceOverlayClock(OverlaySprings.SheetDismissMs + 400L)

        assertEquals(1, dismissCount)
        assertFalse(visible)
        composeTestRule.onTaggedNode(PrismComposeTags.SHEET_BODY).assertDoesNotExist()
        composeTestRule.onNodeWithText("Magnet details").assertDoesNotExist()
        composeTestRule.onTaggedNode(PrismComposeTags.PAGE).assertIsDisplayed()
    }

    @Test
    fun bottomSheetStaysHiddenUntilMounted() {
        composeTestRule.setContent {
            PrismComposeTestHost {
                Text("Page body", modifier = Modifier.testTag(PrismComposeTags.PAGE))
            }
        }

        composeTestRule.settleOverlayMotion()
        composeTestRule.onTaggedNode(PrismComposeTags.PAGE).assertIsDisplayed()
        composeTestRule.onTaggedNode(PrismComposeTags.SHEET_BODY).assertDoesNotExist()
    }
}
