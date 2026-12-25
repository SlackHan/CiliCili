package com.lanhan.cilicili.ui.sites

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source-wiring guard: extracted presentation helpers must stay called by the
 * production composables / ViewModel, never exist as orphan test-only functions.
 */
class NodeModeFailureReasonWiringTest {

    private fun mainSourceRoot(): File {
        val candidates = listOf(
            File("src/main/java/com/lanhan/cilicili"),
            File("app/src/main/java/com/lanhan/cilicili"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate main source directory")
    }

    private fun readMain(relative: String): String =
        File(mainSourceRoot(), relative).readText(Charsets.UTF_8)

    @Test
    fun nodeStatusCardCallsFormatNodeCardStatusLine() {
        val cards = readMain("ui/sites/SitesCards.kt")
        assertTrue(
            "NodeStatusCard must render via formatNodeCardStatusLine",
            cards.contains("val statusLine = formatNodeCardStatusLine(rule, proMode)"),
        )
        assertTrue(cards.contains("internal fun formatNodeCardStatusLine(rule: SiteRule, proMode: Boolean)"))
        val helperStart = cards.indexOf("internal fun formatNodeCardStatusLine(")
        val helperBody = cards.substring(helperStart)
        assertTrue(helperBody.contains("rule.healthStatus.displayLabel(proMode = false)"))
        assertTrue(helperBody.contains("rule.healthStatus.isFailed && err.isNotEmpty()"))
    }

    @Test
    fun nodeDiagnosticCardCallsTitleAndReasonHelpers() {
        val sheet = readMain("ui/sites/SitesSimpleSheet.kt")
        assertTrue(sheet.contains("internal fun nodeDiagnosticTitle(healthStatus: SiteHealthStatus)"))
        assertTrue(sheet.contains("internal fun nodeDiagnosticReason(site: SiteRule)"))
        assertTrue(
            "NodeDiagnosticCard must select its title through nodeDiagnosticTitle",
            sheet.contains("text = nodeDiagnosticTitle(site.healthStatus)"),
        )
        assertTrue(
            "NodeDiagnosticCard must read the persisted reason through nodeDiagnosticReason",
            sheet.contains("val reason = nodeDiagnosticReason(site)"),
        )
        assertTrue(sheet.contains("if (healthStatus.isFailed) \"失败原因\" else \"上次检测\""))
    }

    @Test
    fun diagnosticCardIsSharedBySimpleAndProInspectSheets() {
        val simple = readMain("ui/sites/SitesSimpleSheet.kt")
        val dialogs = readMain("ui/sites/SitesDialogs.kt")
        val screen = readMain("ui/sites/SitesScreen.kt")
        assertTrue(simple.contains("NodeDiagnosticCard(site = site, accentColor = statusColor)"))
        assertTrue(dialogs.contains("NodeDiagnosticCard(site = site, accentColor = statusColor)"))
        assertTrue(screen.contains("SimpleNodeInspectSheet("))
        assertTrue(screen.contains("SiteInspectSheet("))
    }

    @Test
    fun sitesViewModelProTestUsesFormatSingleSiteTestSummary() {
        val vm = readMain("ui/sites/SitesViewModel.kt")
        assertTrue(vm.contains("internal fun formatSingleSiteTestSummary("))
        assertTrue(vm.contains("val diagnosticSummary = formatSingleSiteTestSummary("))
        assertTrue(vm.contains("testSummary = diagnosticSummary"))
        assertTrue(vm.contains("siteRuleStore.updateHealth(liveSite.id, newHealth, latency, persistedMessage)"))
        assertTrue(vm.contains("siteRuleStore.updateHealth(liveSite.id, newHealth, latency, diagnosticMsg)"))
        assertTrue(vm.contains("\"暂时不可用\""))

        val helper = readMain("ui/sites/SitesCards.kt")
            .substringAfter("internal fun formatNodeCardStatusLine(")
        val simpleBranch = helper.substringBefore("return buildString")
        assertTrue(simpleBranch.contains("if (!proMode) return rule.healthStatus.displayLabel(proMode = false)"))
        assertFalse(
            "Simple-mode card copy must not interpolate lastErrorMessage",
            simpleBranch.contains("lastErrorMessage"),
        )
        assertTrue(helper.contains("rule.lastErrorMessage"))
    }
}
