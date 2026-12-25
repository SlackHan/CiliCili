package com.lanhan.cilicili.ui.sites

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.ui.prism.PrismComposeTestHost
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
class NodeDiagnosticCardComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun failedHttpErrorRendersFailureReasonTitleAndRawPersistedMessage() {
        renderDiagnostic(diagnosticSite(SiteHealthStatus.HTTP_ERROR, "HTTP 502", latencyMs = 850L))
        assertFailedDiagnostic("HTTP 502", "850ms")
    }

    @Test
    fun failedNetworkErrorRendersFailureReasonTitleAndRawPersistedMessage() {
        renderDiagnostic(diagnosticSite(SiteHealthStatus.NETWORK_ERROR, "Unable to resolve host"))
        assertFailedDiagnostic("Unable to resolve host", "120ms")
    }

    @Test
    fun failedParseErrorRendersFailureReasonTitleAndRawPersistedMessage() {
        renderDiagnostic(diagnosticSite(SiteHealthStatus.PARSE_ERROR, "XPath group matched 0 nodes"))
        assertFailedDiagnostic("XPath group matched 0 nodes", "120ms")
    }

    @Test
    fun healthySiteRendersLastCheckTitleInsteadOfFailureReason() {
        renderDiagnostic(diagnosticSite(SiteHealthStatus.OK, "命中 4 条"))
        assertNonFailedDiagnostic("命中 4 条", "120ms")
    }

    @Test
    fun cfChallengeSiteRendersLastCheckTitleAndDiagnosticText() {
        renderDiagnostic(diagnosticSite(SiteHealthStatus.CF_CHALLENGE, "HTTP 403 需过盾验证", latencyMs = 640L))
        assertNonFailedDiagnostic("HTTP 403 需过盾验证", "640ms")
    }

    @Test
    fun noResultsSiteRendersLastCheckTitleAndDiagnosticText() {
        renderDiagnostic(diagnosticSite(SiteHealthStatus.NO_RESULTS, "探测词未命中", latencyMs = 210L))
        assertNonFailedDiagnostic("探测词未命中", "210ms")
    }

    @Test
    fun blankReasonWithoutTimestampOrLatencyRendersNothing() {
        renderDiagnostic(
            diagnosticSite(
                healthStatus = SiteHealthStatus.HTTP_ERROR,
                reason = "   ",
                latencyMs = null,
                checkedAt = null,
            ),
        )
        composeTestRule.onUnmergedText("失败原因").assertDoesNotExist()
        composeTestRule.onUnmergedText("上次检测").assertDoesNotExist()
        composeTestRule.onUnmergedText("HTTP 502", substring = true).assertDoesNotExist()
        composeTestRule.onUnmergedText("ms", substring = true).assertDoesNotExist()
    }

    private fun renderDiagnostic(site: SiteRule) {
        composeTestRule.setContent {
            PrismComposeTestHost {
                NodeDiagnosticCard(
                    site = site,
                    accentColor = Color.Red,
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun assertFailedDiagnostic(reason: String, latency: String) {
        composeTestRule.onUnmergedText("失败原因").assertIsDisplayed()
        composeTestRule.onUnmergedText("上次检测").assertDoesNotExist()
        composeTestRule.onUnmergedText(reason).assertIsDisplayed()
        composeTestRule.onUnmergedText(latency, substring = true).assertIsDisplayed()
    }

    private fun assertNonFailedDiagnostic(reason: String, latency: String) {
        composeTestRule.onUnmergedText("上次检测").assertIsDisplayed()
        composeTestRule.onUnmergedText("失败原因").assertDoesNotExist()
        composeTestRule.onUnmergedText(reason).assertIsDisplayed()
        composeTestRule.onUnmergedText(latency, substring = true).assertIsDisplayed()
    }
}
