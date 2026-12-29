package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.ExpressionModelDto
import com.lanhan.cilicili.domain.model.SiteRequestDto
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteRuleDto
import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlDetailFilesTest {
    @Test
    fun `optional files selector extracts detail page file names`() {
        val rule = SiteRule.fromDto(
            SiteRuleDto(
                id = 1,
                name = "Demo",
                request = SiteRequestDto(mainUrl = "https://example.org", searchUrl = "https://example.org/s"),
                expressionModel = ExpressionModelDto(files = "css:ul.files li"),
            ),
            sortOrder = 0,
        )
        val html = """
            <html><body>
              <ul class="files"><li>movie.mkv</li><li>readme.txt</li></ul>
            </body></html>
        """.trimIndent()
        val files = HtmlSiteParser.parseDetailFiles(rule, html, "https://example.org/detail/1")
        assertEquals(listOf("movie.mkv", "readme.txt"), files.map { it.name })
    }
}
