package com.lanhan.cilicili.ui.sites

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.ui.prism.OverlaySprings
import com.lanhan.cilicili.ui.prism.PrismComposeTestHost
import com.lanhan.cilicili.ui.prism.advanceOverlayClock
import com.lanhan.cilicili.ui.prism.settleOverlayMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class NodeInspectSheetComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun simpleInspectSheetRendersFailureReasonAndInvokesTestToggleAndDismiss() {
        var visible by mutableStateOf(true)
        var testCount = 0
        var dismissCount = 0
        var toggledTo: Boolean? = null
        val site = failedHttpSite()

        composeTestRule.setContent {
            PrismComposeTestHost {
                if (visible) {
                    SimpleNodeInspectSheet(
                        inspectState = SiteInspectState(site = site),
                        onDismiss = {
                            dismissCount += 1
                            visible = false
                        },
                        onToggle = { enabled -> toggledTo = enabled },
                        onRunTest = { testCount += 1 },
                        onDeleteRule = {},
                        onVerifyCf = {},
                    )
                }
            }
        }

        composeTestRule.settleOverlayMotion(1_000L)
        composeTestRule.onUnmergedText(FAILED_NODE_NAME).assertIsDisplayed()
        composeTestRule.onUnmergedText("不可用").assertIsDisplayed()
        composeTestRule.onUnmergedText("失败原因").assertIsDisplayed()
        composeTestRule.onUnmergedText(FAILED_NODE_ERROR).assertIsDisplayed()
        composeTestRule.onUnmergedText("重新检测").assertIsDisplayed()

        composeTestRule.onUnmergedText("重新检测").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, testCount)

        composeTestRule.onNode(isPrismSwitch(), useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        assertEquals(false, toggledTo)

        composeTestRule.onRoot().performTouchInput { click(Offset(8f, 8f)) }
        composeTestRule.advanceOverlayClock(OverlaySprings.SheetDismissMs + 400L)

        assertEquals(1, dismissCount)
        assertFalse(visible)
        composeTestRule.onUnmergedText(FAILED_NODE_NAME).assertDoesNotExist()
        composeTestRule.onUnmergedText("失败原因").assertDoesNotExist()
    }

    @Test
    fun proInspectSheetRendersFailureReasonSummaryAndInvokesTestEditAndDismiss() {
        var visible by mutableStateOf(true)
        var testCount = 0
        var dismissCount = 0
        var savedRule: SiteRule? = null
        val site = failedHttpSite()
        val summary = "失败: HTTP 502 (850ms)"

        composeTestRule.setContent {
            PrismComposeTestHost {
                if (visible) {
                    SiteInspectSheet(
                        inspectState = SiteInspectState(
                            site = site,
                            testSummary = summary,
                        ),
                        onDismiss = {
                            dismissCount += 1
                            visible = false
                        },
                        onKeywordChange = {},
                        onRunTest = { testCount += 1 },
                        onSaveRule = { updated -> savedRule = updated },
                        onDeleteRule = {},
                        onVerifyCf = {},
                    )
                }
            }
        }

        composeTestRule.settleOverlayMotion(1_000L)
        composeTestRule.onUnmergedText(FAILED_NODE_NAME).assertIsDisplayed()
        composeTestRule.onUnmergedText("失败原因").assertIsDisplayed()
        composeTestRule.onUnmergedText(FAILED_NODE_ERROR).assertIsDisplayed()
        composeTestRule.onUnmergedText(summary).assertIsDisplayed()
        composeTestRule.onUnmergedText("调试").assertIsDisplayed()
        composeTestRule.onUnmergedText("保存修改").assertExists()

        composeTestRule.onUnmergedText("调试").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, testCount)

        composeTestRule.onUnmergedText("保存修改").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertNotNull(savedRule)
        assertEquals(site.id, savedRule?.id)
        assertEquals(site.searchUrl, savedRule?.searchUrl)

        composeTestRule.onRoot().performTouchInput { click(Offset(8f, 8f)) }
        composeTestRule.advanceOverlayClock(OverlaySprings.SheetDismissMs + 400L)

        assertEquals(1, dismissCount)
        assertFalse(visible)
        composeTestRule.onUnmergedText(FAILED_NODE_NAME).assertDoesNotExist()
        composeTestRule.onUnmergedText("失败原因").assertDoesNotExist()
    }
}
