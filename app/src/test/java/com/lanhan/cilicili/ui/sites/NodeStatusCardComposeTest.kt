package com.lanhan.cilicili.ui.sites

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import com.lanhan.cilicili.ui.prism.PrismComposeTestHost
import com.lanhan.cilicili.ui.prism.PrismShape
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
class NodeStatusCardComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun simpleModeFailedCardShowsUnavailableLabelWithoutRawErrorOrLatency() {
        var clickCount = 0
        val site = failedHttpSite()

        composeTestRule.setContent {
            PrismComposeTestHost {
                NodeStatusCard(
                    rule = site,
                    proMode = false,
                    positionShape = PrismShape.listGroup,
                    showTopDivider = false,
                    onToggle = {},
                    onClick = { clickCount += 1 },
                    onVerifyCf = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onUnmergedText(FAILED_NODE_NAME).assertIsDisplayed()
        composeTestRule.onUnmergedText("不可用").assertIsDisplayed()
        composeTestRule.onUnmergedText(FAILED_NODE_ERROR, substring = true).assertDoesNotExist()
        composeTestRule.onUnmergedText("850ms", substring = true).assertDoesNotExist()
        composeTestRule.onUnmergedText("850", substring = true).assertDoesNotExist()

        composeTestRule.onUnmergedText(FAILED_NODE_NAME).performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, clickCount)
    }

    @Test
    fun proModeFailedCardShowsRawErrorLatencyAndInvokesToggleAndClick() {
        var clickCount = 0
        var toggledTo: Boolean? = null
        val site = failedHttpSite(enabled = true)

        composeTestRule.setContent {
            PrismComposeTestHost {
                NodeStatusCard(
                    rule = site,
                    proMode = true,
                    positionShape = PrismShape.listGroup,
                    showTopDivider = false,
                    onToggle = { enabled -> toggledTo = enabled },
                    onClick = { clickCount += 1 },
                    onVerifyCf = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onUnmergedText(FAILED_NODE_NAME).assertIsDisplayed()
        composeTestRule.onUnmergedText(FAILED_NODE_PRO_STATUS).assertIsDisplayed()
        composeTestRule.onUnmergedText("example.org").assertIsDisplayed()

        composeTestRule.onNode(isPrismSwitch(), useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        assertEquals(false, toggledTo)

        val clicksAfterToggle = clickCount
        composeTestRule.onUnmergedText(FAILED_NODE_NAME).performClick()
        composeTestRule.waitForIdle()
        assertEquals(clicksAfterToggle + 1, clickCount)
        assertEquals(false, toggledTo)
    }

    @Test
    fun switchingProModeUpdatesFailedCardCopyInPlaceWithoutLosingSiteState() {
        var proMode by mutableStateOf(false)
        var clickCount = 0
        val site = failedHttpSite()

        composeTestRule.setContent {
            PrismComposeTestHost {
                NodeStatusCard(
                    rule = site,
                    proMode = proMode,
                    positionShape = PrismShape.listGroup,
                    showTopDivider = false,
                    onToggle = {},
                    onClick = { clickCount += 1 },
                    onVerifyCf = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onUnmergedText(FAILED_NODE_NAME).assertIsDisplayed()
        composeTestRule.onUnmergedText("不可用").assertIsDisplayed()
        composeTestRule.onUnmergedText(FAILED_NODE_PRO_STATUS).assertDoesNotExist()

        composeTestRule.runOnIdle { proMode = true }
        composeTestRule.waitForIdle()
        composeTestRule.onUnmergedText(FAILED_NODE_NAME).assertIsDisplayed()
        composeTestRule.onUnmergedText(FAILED_NODE_PRO_STATUS).assertIsDisplayed()
        composeTestRule.onUnmergedText("不可用").assertDoesNotExist()

        composeTestRule.runOnIdle { proMode = false }
        composeTestRule.waitForIdle()
        composeTestRule.onUnmergedText(FAILED_NODE_NAME).assertIsDisplayed()
        composeTestRule.onUnmergedText("不可用").assertIsDisplayed()
        composeTestRule.onUnmergedText(FAILED_NODE_ERROR, substring = true).assertDoesNotExist()
        composeTestRule.onUnmergedText("850ms", substring = true).assertDoesNotExist()

        composeTestRule.onUnmergedText(FAILED_NODE_NAME).performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, clickCount)
        assertTrue(site.enabled)
        assertFalse(proMode)
        assertEquals(FAILED_NODE_ERROR, site.lastErrorMessage)
        assertEquals(FAILED_NODE_LATENCY_MS, site.lastLatencyMs)
    }
}
