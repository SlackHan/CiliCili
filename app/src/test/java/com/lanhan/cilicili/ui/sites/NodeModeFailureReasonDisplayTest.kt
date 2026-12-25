package com.lanhan.cilicili.ui.sites

import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.testutil.testSiteRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NodeModeFailureReasonDisplayTest {

    @Test
    fun proModeCardStatusLineShowsRawFailureReasonAndLatency() {
        val failed = testSiteRule(healthStatus = SiteHealthStatus.HTTP_ERROR)
            .copy(lastErrorMessage = "HTTP 502", lastLatencyMs = 850L)
        assertEquals("HTTP 502 · 850ms", formatNodeCardStatusLine(failed, proMode = true))

        val network = testSiteRule(healthStatus = SiteHealthStatus.NETWORK_ERROR)
            .copy(lastErrorMessage = "  timeout  ", lastLatencyMs = 1200L)
        assertEquals("timeout · 1200ms", formatNodeCardStatusLine(network, proMode = true))
    }

    @Test
    fun proModeCardStatusLineFallsBackToHealthLabelWhenReasonMissing() {
        val failedNoReason = testSiteRule(healthStatus = SiteHealthStatus.PARSE_ERROR)
            .copy(lastErrorMessage = "   ", lastLatencyMs = 90L)
        assertEquals("解析异常 · 90ms", formatNodeCardStatusLine(failedNoReason, proMode = true))

        val ok = testSiteRule(healthStatus = SiteHealthStatus.OK)
            .copy(lastErrorMessage = "命中 4 条", lastLatencyMs = 120L)
        assertEquals("可用 · 120ms", formatNodeCardStatusLine(ok, proMode = true))

        val unknown = testSiteRule(healthStatus = SiteHealthStatus.UNKNOWN)
            .copy(lastErrorMessage = "未检测", lastLatencyMs = 10L)
        assertEquals("未检测", formatNodeCardStatusLine(unknown, proMode = true))
    }

    @Test
    fun simpleModeCardStatusLineNeverLeaksRawErrorText() {
        val failed = testSiteRule(healthStatus = SiteHealthStatus.HTTP_ERROR)
            .copy(lastErrorMessage = "HTTP 502 timeout from origin", lastLatencyMs = 850L)
        val simpleLine = formatNodeCardStatusLine(failed, proMode = false)
        assertEquals("不可用", simpleLine)
        assertFalse(simpleLine.contains("HTTP 502"))
        assertFalse(simpleLine.contains("timeout"))
        assertFalse(simpleLine.contains("850"))

        assertEquals(
            "不可用",
            formatNodeCardStatusLine(
                testSiteRule(healthStatus = SiteHealthStatus.NETWORK_ERROR)
                    .copy(lastErrorMessage = "Unable to resolve host"),
                proMode = false,
            ),
        )
        assertEquals(
            "需验证",
            formatNodeCardStatusLine(
                testSiteRule(healthStatus = SiteHealthStatus.CF_CHALLENGE)
                    .copy(lastErrorMessage = "HTTP 403 需过盾验证"),
                proMode = false,
            ),
        )
        assertEquals(
            "可用",
            formatNodeCardStatusLine(
                testSiteRule(healthStatus = SiteHealthStatus.OK).copy(lastLatencyMs = 120L),
                proMode = false,
            ),
        )
    }

    @Test
    fun diagnosticCardTitleUsesFailureReasonOnlyWhenFailed() {
        assertEquals("失败原因", nodeDiagnosticTitle(SiteHealthStatus.HTTP_ERROR))
        assertEquals("失败原因", nodeDiagnosticTitle(SiteHealthStatus.NETWORK_ERROR))
        assertEquals("失败原因", nodeDiagnosticTitle(SiteHealthStatus.PARSE_ERROR))
        assertEquals("上次检测", nodeDiagnosticTitle(SiteHealthStatus.OK))
        assertEquals("上次检测", nodeDiagnosticTitle(SiteHealthStatus.CF_CHALLENGE))
        assertEquals("上次检测", nodeDiagnosticTitle(SiteHealthStatus.NO_RESULTS))
        assertEquals("上次检测", nodeDiagnosticTitle(SiteHealthStatus.UNKNOWN))
    }

    @Test
    fun diagnosticCardKeepsRawPersistedReason() {
        val failed = testSiteRule(healthStatus = SiteHealthStatus.NETWORK_ERROR)
            .copy(lastErrorMessage = "  HTTP 502  ")
        assertEquals("HTTP 502", nodeDiagnosticReason(failed))
        assertEquals("失败原因", nodeDiagnosticTitle(failed.healthStatus))

        val ok = testSiteRule(healthStatus = SiteHealthStatus.OK)
            .copy(lastErrorMessage = "命中 2 条")
        assertEquals("命中 2 条", nodeDiagnosticReason(ok))
        assertEquals("上次检测", nodeDiagnosticTitle(ok.healthStatus))

        val blank = testSiteRule(healthStatus = SiteHealthStatus.HTTP_ERROR)
            .copy(lastErrorMessage = "   ")
        assertEquals("", nodeDiagnosticReason(blank))
    }
}
