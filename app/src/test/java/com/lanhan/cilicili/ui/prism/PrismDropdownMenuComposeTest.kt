package com.lanhan.cilicili.ui.prism

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
class PrismDropdownMenuComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun openingMenuFromAnchorRendersItemsAndItemClickDismissesCleanly() {
        var expanded by mutableStateOf(false)
        var copyCount = 0
        var shareCount = 0
        var anchorClicks by mutableIntStateOf(0)

        composeTestRule.setContent {
            PrismComposeTestHost {
                val anchor = rememberPrismPopupAnchor()
                Box(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "More actions",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .prismPopupAnchor(anchor)
                            .testTag(PrismComposeTags.ANCHOR)
                            .clickable {
                                anchorClicks += 1
                                expanded = true
                            },
                    )
                    PrismDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        anchor = anchor,
                    ) {
                        PrismDropdownItem(
                            text = "Copy magnet",
                            onClick = {
                                copyCount += 1
                                expanded = false
                            },
                        )
                        PrismDropdownItem(
                            text = "Share result",
                            onClick = {
                                shareCount += 1
                                expanded = false
                            },
                        )
                    }
                }
            }
        }

        composeTestRule.settleOverlayMotion()
        composeTestRule.onTaggedNode(PrismComposeTags.ANCHOR).assertIsDisplayed()
        composeTestRule.onNodeWithText("Copy magnet").assertDoesNotExist()

        composeTestRule.onTaggedNode(PrismComposeTags.ANCHOR).performClick()
        composeTestRule.settleOverlayMotion(OverlaySprings.PopupOpenDurationMs + 200L)

        composeTestRule.onNodeWithText("Copy magnet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Share result").assertIsDisplayed()

        composeTestRule.onNodeWithText("Copy magnet").performClick()
        composeTestRule.advanceOverlayClock(OverlaySprings.PopupDropletDismissMs + 240L)

        assertEquals(1, copyCount)
        assertEquals(0, shareCount)
        assertEquals(1, anchorClicks)
        assertFalse(expanded)
        composeTestRule.onNodeWithText("Copy magnet").assertDoesNotExist()
        composeTestRule.onNodeWithText("Share result").assertDoesNotExist()
        composeTestRule.onTaggedNode(PrismComposeTags.ANCHOR).assertIsDisplayed()
    }

    @Test
    fun anchorRemainsMountedAndInteractiveAfterMenuCloseCompletes() {
        var expanded by mutableStateOf(false)
        var itemClicks = 0
        var anchorClicks by mutableIntStateOf(0)

        composeTestRule.setContent {
            PrismComposeTestHost {
                val anchor = rememberPrismPopupAnchor()
                Box(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "Filter",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .prismPopupAnchor(anchor)
                            .testTag(PrismComposeTags.ANCHOR)
                            .clickable {
                                anchorClicks += 1
                                expanded = true
                            },
                    )
                    PrismDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        anchor = anchor,
                    ) {
                        PrismDropdownItem(
                            text = "Newest first",
                            onClick = {
                                itemClicks += 1
                                expanded = false
                            },
                        )
                    }
                }
            }
        }

        composeTestRule.settleOverlayMotion()
        composeTestRule.onTaggedNode(PrismComposeTags.ANCHOR).performClick()
        composeTestRule.settleOverlayMotion(OverlaySprings.PopupOpenDurationMs + 200L)
        composeTestRule.onNodeWithText("Newest first").assertIsDisplayed()

        composeTestRule.onNodeWithText("Newest first").performClick()
        composeTestRule.advanceOverlayClock(OverlaySprings.PopupDropletDismissMs + 240L)

        assertEquals(1, itemClicks)
        assertFalse(expanded)
        composeTestRule.onNodeWithText("Newest first").assertDoesNotExist()
        composeTestRule.onTaggedNode(PrismComposeTags.ANCHOR).assertIsDisplayed()
        composeTestRule.onNodeWithText("Filter").assertIsDisplayed()

        composeTestRule.onTaggedNode(PrismComposeTags.ANCHOR).performClick()
        composeTestRule.settleOverlayMotion(OverlaySprings.PopupOpenDurationMs + 200L)

        assertEquals(2, anchorClicks)
        assertTrue(expanded)
        composeTestRule.onNodeWithText("Newest first").assertIsDisplayed()
        composeTestRule.onTaggedNode(PrismComposeTags.ANCHOR).assertExists()
    }
}
