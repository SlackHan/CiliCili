package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.ExpressionModelDto
import com.lanhan.cilicili.domain.model.SiteRequestDto
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteRuleDto
import com.lanhan.cilicili.domain.model.SiteSourceType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SelectorCompatTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `shared fixture valid selectors extract expected values on Android parser`() {
        val fixture = loadFixture()
        assertTrue("Shared fixture must contain valid cases", fixture.validCases.isNotEmpty())
        fixture.validCases.forEach { case ->
            val expected = case.androidExpected ?: case.expected
            val rule = ruleFrom(case)
            compileCssExpressions(rule, case.id)
            val items = HtmlSiteParser.parseSearch(rule, case.html, case.requestUrl)
            assertEquals("Case ${case.id} match count", expected.size, items.size)
            expected.forEachIndexed { index, want ->
                val got = items[index]
                assertEquals("Case ${case.id} title", want.title, got.title)
                assertEquals("Case ${case.id} date", want.date, got.dateText)
                assertEquals("Case ${case.id} size", want.size, got.sizeText)
                if (want.url.isNotBlank()) {
                    assertEquals("Case ${case.id} url", want.url, got.detailUrl)
                }
                if (want.magnet.startsWith("magnet:")) {
                    assertEquals("Case ${case.id} magnet", want.magnet, got.magnetUri)
                }
            }
        }
    }

    @Test
    fun `shared fixture detail files selectors extract expected names on Android parser`() {
        val fixture = loadFixture()
        assertTrue("Shared fixture must contain detail files cases", fixture.filesCases.isNotEmpty())
        fixture.filesCases.forEach { case ->
            val rule = SiteRule.fromDto(
                SiteRuleDto(
                    id = 10998,
                    name = case.id,
                    sourceType = "HTML",
                    request = SiteRequestDto(mainUrl = case.detailUrl, searchUrl = case.detailUrl),
                    expressionModel = ExpressionModelDto(files = case.files),
                ),
                sortOrder = 0,
            )
            compileCssExpressions(rule, case.id)
            val files = HtmlSiteParser.parseDetailFiles(rule, case.html, case.detailUrl).map { it.name }
            assertEquals("Case ${case.id} files", case.expected, files)
        }
    }

    @Test
    fun `shared fixture reject cases fail the compatibility guard or Jsoup compile`() {
        val fixture = loadFixture()
        assertTrue("Shared fixture must contain reject cases", fixture.rejectCases.isNotEmpty())
        fixture.rejectCases.forEach { case ->
            val (selector, _) = CssSelectorCompat.parseCssSpec(case.selector)
            val combinatorRejected = CssSelectorCompat.hasIllegalHasCombinator(selector)
            val xpathAttrRejected = CssSelectorCompat.hasUnquotedXpathAttr(selector)
            val jsoupFailed = runCatching { Jsoup.parse("<html></html>").select(selector) }.isFailure
            if (case.androidReject == "xpath-guard") {
                assertTrue(
                    "XPath-style attribute case ${case.id} must be caught by the unquoted [@ guard: ${case.selector}",
                    xpathAttrRejected,
                )
                return@forEach
            }
            assertTrue(
                "Reject case ${case.id} (${case.reason}) must fail the :has() guard, [@ guard, or Jsoup compile: ${case.selector}",
                combinatorRejected || xpathAttrRejected || jsoupFailed,
            )
            if (case.reason.contains("combinator") || case.reason.contains("pitfall")) {
                assertTrue(
                    "Combinator reject case ${case.id} must be caught by the :has() guard: ${case.selector}",
                    combinatorRejected,
                )
            }
        }
    }

    @Test
    fun `compatibility guard accepts quoted spaces and simple or relative has selectors`() {
        val fixture = loadFixture()
        fixture.guardAcceptCases.forEach { case ->
            val (selector, _) = CssSelectorCompat.parseCssSpec(case.selector)
            assertFalse(
                "Guard must accept ${case.id}: ${case.selector}",
                CssSelectorCompat.hasIllegalHasCombinator(selector),
            )
            assertFalse(
                "Guard must not flag quoted [@ in ${case.id}: ${case.selector}",
                CssSelectorCompat.hasUnquotedXpathAttr(selector),
            )
            if (case.jsoupCompile) {
                Jsoup.parse("<html></html>").select(selector)
            }
        }
        assertFalse(
            CssSelectorCompat.hasIllegalHasCombinator("""tr:has(a[href="/search?q=foo bar"])"""),
        )
        assertFalse(CssSelectorCompat.hasIllegalHasCombinator("tr:has(td, th)"))
        assertFalse(CssSelectorCompat.hasIllegalHasCombinator("tr:has(a[href], span.x)"))
        assertFalse(CssSelectorCompat.hasIllegalHasCombinator("tr:has(a:nth-child(2n + 1))"))
        assertFalse(CssSelectorCompat.hasIllegalHasCombinator("tr:has(a:nth-of-type(2n+1))"))
        assertTrue(CssSelectorCompat.hasIllegalHasCombinator("tr:has(td a[href])"))
        assertTrue(CssSelectorCompat.hasIllegalHasCombinator("tr:has(td>a)"))
        assertTrue(CssSelectorCompat.hasIllegalHasCombinator("div:has(h5 + a)"))
        assertTrue(CssSelectorCompat.hasIllegalHasCombinator("div:has(h5 ~ a)"))
        assertTrue(CssSelectorCompat.hasUnquotedXpathAttr("a[@href]"))
        assertFalse(CssSelectorCompat.hasUnquotedXpathAttr("""a[title="[@href]"]"""))
    }

    @Test
    fun `bundled and live css expressions compile and pass the has combinator guard`() {
        val files = listOf(
            resolveRepoFile("app/src/main/assets/sites_default.json"),
            resolveRepoFile("rules/sites_live.json"),
        )
        files.forEach { file ->
            val dtos = json.decodeFromString<List<SiteRuleDto>>(file.readText())
            dtos.filter { SiteSourceType.fromRaw(it.sourceType) == SiteSourceType.HTML }.forEach { dto ->
                cssFields(dto).forEach { (field, expr) ->
                    if (!CssSelectorCompat.isCssExpr(expr)) return@forEach
                    val (selector, _) = CssSelectorCompat.parseCssSpec(expr)
                    assertTrue(
                        "${file.name} rule ${dto.id} $field has empty CSS selector: $expr",
                        selector.isNotEmpty() || expr.contains("@"),
                    )
                    if (selector.isNotEmpty()) {
                        assertFalse(
                            "${file.name} rule ${dto.id} $field uses combinators inside :has(): $expr",
                            CssSelectorCompat.hasIllegalHasCombinator(selector),
                        )
                        assertFalse(
                            "${file.name} rule ${dto.id} $field uses unquoted XPath-style [@attr]: $expr",
                            CssSelectorCompat.hasUnquotedXpathAttr(selector),
                        )
                        val compiled = runCatching { Jsoup.parse("<html></html>").select(selector) }
                        assertTrue(
                            "${file.name} rule ${dto.id} $field failed Jsoup compile: $expr (${compiled.exceptionOrNull()?.message})",
                            compiled.isSuccess,
                        )
                    }
                }
            }
        }
    }

    private fun compileCssExpressions(rule: SiteRule, caseId: String) {
        listOf(
            "group" to rule.groupExpr,
            "title" to rule.titleExpr,
            "date" to rule.dateExpr,
            "size" to rule.sizeExpr,
            "url" to rule.urlExpr,
            "magnet" to rule.magnetExpr,
            "files" to rule.filesExpr,
        ).forEach { (field, expr) ->
            if (expr.isBlank() || !CssSelectorCompat.isCssExpr(expr)) return@forEach
            val (selector, _) = CssSelectorCompat.parseCssSpec(expr)
            assertFalse(
                "Valid case $caseId $field must not use :has() combinators: $expr",
                selector.isNotEmpty() && CssSelectorCompat.hasIllegalHasCombinator(selector),
            )
            assertFalse(
                "Valid case $caseId $field must not use unquoted XPath-style [@attr]: $expr",
                selector.isNotEmpty() && CssSelectorCompat.hasUnquotedXpathAttr(selector),
            )
            if (selector.isNotEmpty()) {
                Jsoup.parse("<html></html>").select(selector)
            }
        }
    }

    private fun ruleFrom(case: ValidCase): SiteRule = SiteRule.fromDto(
        SiteRuleDto(
            id = 10999,
            name = case.id,
            sourceType = "HTML",
            request = SiteRequestDto(
                mainUrl = case.baseUrl,
                searchUrl = case.requestUrl,
            ),
            expressionModel = ExpressionModelDto(
                group = case.expressionModel.group,
                title = case.expressionModel.title,
                date = case.expressionModel.date,
                size = case.expressionModel.size,
                url = case.expressionModel.url,
                magnet = case.expressionModel.magnet,
                files = case.expressionModel.files,
            ),
        ),
        sortOrder = 0,
    )

    private fun cssFields(dto: SiteRuleDto): List<Pair<String, String>> = listOf(
        "group" to dto.expressionModel.group,
        "title" to dto.expressionModel.title,
        "date" to dto.expressionModel.date,
        "size" to dto.expressionModel.size,
        "url" to dto.expressionModel.url,
        "magnet" to dto.expressionModel.magnet,
        "files" to dto.expressionModel.files,
    )

    private fun loadFixture(): SelectorCompatFixture {
        val file = resolveRepoFile("scripts/fixtures/selector_compat_cases.json")
        return json.decodeFromString(file.readText())
    }

    private fun resolveRepoFile(relative: String): File {
        val candidates = listOf(
            File(relative),
            File("../$relative"),
            File("../../$relative"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assertNotNull("Could not locate $relative from ${File(".").canonicalPath}", found)
        return found!!
    }
}

@Serializable
private data class SelectorCompatFixture(
    val validCases: List<ValidCase> = emptyList(),
    val filesCases: List<FilesCase> = emptyList(),
    val rejectCases: List<RejectCase> = emptyList(),
    val guardAcceptCases: List<GuardAcceptCase> = emptyList(),
)

@Serializable
private data class FilesCase(
    val id: String,
    val html: String,
    val detailUrl: String,
    val files: String,
    val expected: List<String> = emptyList(),
)

@Serializable
private data class ValidCase(
    val id: String,
    val html: String,
    val baseUrl: String,
    val requestUrl: String,
    val expressionModel: FixtureExpression,
    val expected: List<ExpectedMatch>,
    val androidExpected: List<ExpectedMatch>? = null,
)

@Serializable
private data class FixtureExpression(
    val group: String = "",
    val title: String = "",
    val date: String = "",
    val size: String = "",
    val url: String = "",
    val magnet: String = "",
    val files: String = "",
)

@Serializable
private data class ExpectedMatch(
    val title: String = "",
    val date: String = "",
    val size: String = "",
    val url: String = "",
    val magnet: String = "",
)

@Serializable
private data class RejectCase(
    val id: String,
    val selector: String,
    val reason: String,
    val androidReject: String? = null,
)

@Serializable
private data class GuardAcceptCase(
    val id: String,
    val selector: String,
    val jsoupCompile: Boolean = true,
)
