package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.data.local.SiteRuleRepository
import com.lanhan.cilicili.domain.model.ExpressionModelDto
import com.lanhan.cilicili.domain.model.SiteRequestDto
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteRuleDto
import com.lanhan.cilicili.domain.model.SiteSourceType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RuleExtractorTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses one-step hash path rule and ignores malformed date xpath`() {
        val rule = SiteRule.fromDto(
            SiteRuleDto(
                id = 10009,
                name = "Test1024",
                request = SiteRequestDto(
                    mainUrl = "https://example.org",
                    searchUrl = "https://example.org/search-[keyword]-[page].html",
                ),
                expressionModel = ExpressionModelDto(
                    group = "//article[@class='card']",
                    title = "./h2/a",
                    date = ".//dd[@class'broken']", // intentional syntax error like dmhy rule
                    size = "./div/span[2]",
                    url = "",
                    magnet = "./h2/a[starts-with(@href, '/hash/')]/@href",
                ),
            ),
            sortOrder = 0,
        )

        val html = """
            <html><body>
              <article class="card">
                <h2><a href="/hash/0123456789abcdef0123456789abcdef01234567.html">Ubuntu Desktop ISO</a></h2>
                <div><span>2026-10-01</span><span>4.2 GB</span></div>
              </article>
            </body></html>
        """.trimIndent()

        val items = RuleExtractor.parseSearchPage(rule, html, "https://example.org/search-ubuntu-1.html")
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals("Ubuntu Desktop ISO", item.title)
        assertEquals("", item.dateText)
        assertEquals("4.2 GB", item.sizeText)
        assertEquals("0123456789abcdef0123456789abcdef01234567", item.infoHash)
        assertTrue(item.magnetUri!!.startsWith("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567"))
    }

    @Test
    fun `parses two-step rule and extracts magnet from element without explicit href attr`() {
        val rule = SiteRule.fromDto(
            SiteRuleDto(
                id = 10024,
                name = "TwoStepSite",
                request = SiteRequestDto(
                    mainUrl = "https://two.example.org",
                    searchUrl = "https://two.example.org/s?q=[keyword]&p=[page]",
                ),
                expressionModel = ExpressionModelDto(
                    group = "//div[@class='item']",
                    title = ".//h3/a",
                    date = ".//span[@class='date']",
                    size = ".//span[@class='size']",
                    url = ".//h3/a/@href",
                    magnet = "//a[@id='magnet2']",
                ),
            ),
            sortOrder = 0,
        )

        val searchHtml = """
            <html><body>
              <div class="item">
                <h3><a href="/topic/888.html">Debian 13 Netinst</a></h3>
                <span class="date">2026-11-01</span>
                <span class="size">650 MB</span>
              </div>
            </body></html>
        """.trimIndent()

        val searchItems = RuleExtractor.parseSearchPage(rule, searchHtml, "https://two.example.org/s?q=debian&p=1")
        assertEquals(1, searchItems.size)
        assertNull(searchItems.first().magnetUri)
        assertEquals("https://two.example.org/topic/888.html", searchItems.first().detailUrl)

        val detailHtml = """
            <html><body>
              <a id="magnet2" href="magnet:?xt=urn:btih:fedcba9876543210fedcba9876543210fedcba98&dn=Debian">Magnet</a>
            </body></html>
        """.trimIndent()

        val magnet = RuleExtractor.parseDetailMagnet(rule, detailHtml, searchItems.first().detailUrl, "Debian 13 Netinst")
        assertNotNull(magnet)
        assertTrue(magnet!!.contains("fedcba9876543210fedcba9876543210fedcba98"))
    }

    @Test
    fun `parses css selector search results and detail magnet`() {
        val rule = SiteRule.fromDto(
            SiteRuleDto(
                id = 10201,
                name = "CssTracker",
                request = SiteRequestDto(
                    mainUrl = "https://css.example.org",
                    searchUrl = "https://css.example.org/search?q=[keyword]&p=[page]",
                ),
                expressionModel = ExpressionModelDto(
                    group = "css:table.list tbody tr",
                    title = "css:td.name a",
                    date = "css:td.date",
                    size = "css:td.size",
                    url = "",
                    magnet = "css:td.name a@href",
                ),
            ),
            sortOrder = 0,
        )

        val searchHtml = """
            <html><body>
              <table class="list">
                <tbody>
                  <tr>
                    <td class="name"><a href="/hash/9999999999999999999999999999999999999999.html">Fedora 41 Server</a></td>
                    <td class="date">2026-11-15</td>
                    <td class="size">2.5 GB</td>
                  </tr>
                </tbody>
              </table>
            </body></html>
        """.trimIndent()

        val items = RuleExtractor.parseSearchPage(rule, searchHtml, "https://css.example.org/search?q=fedora&p=1")
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals("Fedora 41 Server", item.title)
        assertEquals("2026-11-15", item.dateText)
        assertEquals("2.5 GB", item.sizeText)
        assertEquals("9999999999999999999999999999999999999999", item.infoHash)
        assertTrue(item.magnetUri!!.startsWith("magnet:?xt=urn:btih:9999999999999999999999999999999999999999"))

        val detailRule = rule.copy(
            urlExpr = "css:td.name a@href",
            magnetExpr = "css:input#magnet@value",
        )
        val detailHtml = """
            <html><body>
              <input id="magnet" value="magnet:?xt=urn:btih:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa&amp;dn=Fedora" />
            </body></html>
        """.trimIndent()
        val detailMagnet = RuleExtractor.parseDetailMagnet(
            detailRule,
            detailHtml,
            "https://css.example.org/view/1",
            "Fedora 41 Server",
        )
        assertNotNull(detailMagnet)
        assertTrue(detailMagnet!!.contains("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"))
    }

    @Test
    fun `filterDtosForSafeImport protects self-hosted prowlarr and torznab ids`() {
        val incoming = listOf(
            SiteRuleDto(
                id = 10001,
                name = "Public HTML",
                sourceType = "HTML",
                request = SiteRequestDto(searchUrl = "https://html.example.org/[keyword]"),
            ),
            SiteRuleDto(
                id = 20001,
                name = "Conflicting HTML",
                sourceType = "HTML",
                request = SiteRequestDto(searchUrl = "https://conflict.example.org/[keyword]"),
            ),
            SiteRuleDto(
                id = 20002,
                name = "Imported Torznab",
                sourceType = "TORZNAB",
                request = SiteRequestDto(searchUrl = "https://tz.example.org/api?q=[keyword]"),
            ),
        )

        val protectedIds = setOf(20001L, 20002L)
        val filtered = SiteRuleRepository.filterDtosForSafeImport(
            incoming = incoming,
            protectedApiIds = protectedIds,
            preserveApiSources = true,
        )
        assertEquals(2, filtered.size)
        assertEquals(listOf(10001L, 20002L), filtered.map { it.id })
    }

    @Test
    fun `bundled sites_default json parses cleanly with curated multi-protocol sources`() {
        val candidates = listOf(
            File("src/main/assets/sites_default.json"),
            File("app/src/main/assets/sites_default.json"),
        )
        val jsonFile = candidates.firstOrNull { it.exists() }
        assertNotNull("sites_default.json should exist", jsonFile)
        val dtos = json.decodeFromString<List<SiteRuleDto>>(jsonFile!!.readText())
        assertTrue("Expected at least 10 curated default sources, got ${dtos.size}", dtos.size >= 10)
        assertEquals("Default rule IDs must be unique", dtos.size, dtos.map { it.id }.toSet().size)
        assertTrue(dtos.all { it.request.searchUrl.contains("[keyword]") })
        assertTrue(dtos.any { SiteSourceType.fromRaw(it.sourceType) == SiteSourceType.HTML })
        assertTrue(dtos.any { SiteSourceType.fromRaw(it.sourceType) == SiteSourceType.JSON_API })
        assertTrue(dtos.any { SiteSourceType.fromRaw(it.sourceType) == SiteSourceType.RSS })
    }

    @Test
    fun `parses knaben css meta-aggregator table with direct magnet`() {
        val rule = SiteRule.fromDto(
            SiteRuleDto(
                id = 10111,
                name = "Knaben 多站聚合",
                sourceType = "HTML",
                request = SiteRequestDto(
                    mainUrl = "https://knaben.org",
                    searchUrl = "https://knaben.org/search/[keyword]/0/[page]/seeders",
                ),
                expressionModel = ExpressionModelDto(
                    group = "css:table tbody tr[data-id]",
                    title = "css:td:nth-child(2) a[href^=\"magnet:\"]",
                    date = "css:td:nth-child(4)",
                    size = "css:td:nth-child(3)",
                    url = "",
                    magnet = "css:td:nth-child(2) a[href^=\"magnet:\"]@href",
                ),
            ),
            sortOrder = 0,
        )

        val html = """
            <html><body>
              <table><tbody>
                <tr data-id="dafc8c076ca2f3ed376eeae7c76a0d6be2415c45">
                  <td>PC / Unix</td>
                  <td><a href="magnet:?xt=urn:btih:DAFC8C076CA2F3ED376EEAE7C76A0D6BE2415C45&amp;dn=ubuntu">ubuntu-26.04-desktop-amd64.iso</a></td>
                  <td>6.07 GB</td>
                  <td>2026-04-25</td>
                </tr>
              </tbody></table>
            </body></html>
        """.trimIndent()

        val items = RuleExtractor.parseSearchPage(rule, html, "https://knaben.org/search/ubuntu/0/1/seeders")
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals("ubuntu-26.04-desktop-amd64.iso", item.title)
        assertEquals("6.07 GB", item.sizeText)
        assertEquals("2026-04-25", item.dateText)
        assertEquals("dafc8c076ca2f3ed376eeae7c76a0d6be2415c45", item.infoHash)
        assertTrue(item.magnetUri!!.startsWith("magnet:?xt=urn:btih:DAFC8C076CA2F3ED376EEAE7C76A0D6BE2415C45"))
    }

    @Test
    fun `parses bundled tiantian and cilipian rules cleanly via css selectors`() {
        val candidates = listOf(
            File("src/main/assets/sites_default.json"),
            File("app/src/main/assets/sites_default.json"),
        )
        val dtos = json.decodeFromString<List<SiteRuleDto>>(candidates.first { it.exists() }.readText())
        val byId = dtos.associateBy { it.id }

        // Every bundled HTML rule's group expression must compile cleanly on Android's parser engine
        // and avoid descendant combinators inside `:has(...)` (rejected by strict BeautifulSoup/soupsieve in CI).
        val hasDescendantRegex = Regex(":has\\([^)]*\\s+[^)]*\\)")
        dtos.filter { SiteSourceType.fromRaw(it.sourceType) == SiteSourceType.HTML }.forEach { dto ->
            val rule = SiteRule.fromDto(dto, sortOrder = 0)
            assertTrue(
                "Rule ${dto.id} (${dto.name}) must not use descendant combinators inside :has(...): ${rule.groupExpr}",
                !hasDescendantRegex.containsMatchIn(rule.groupExpr),
            )
            RuleExtractor.parseSearchPage(rule, "<html><body></body></html>", rule.mainUrl)
        }

        val ttRule = SiteRule.fromDto(byId.getValue(10032L), sortOrder = 0)
        val ttHtml = """
            <html><body>
              <div class="card border-dashed border-2 mb-2">
                <div class="card-body">
                  <h5 class="card-title"><a href="/detail/388fe35c9992ecf77282efa5809627f2732814d6">ubuntu-unity-21.10.iso</a></h5>
                  <p class="card-text mb-1">文件：<span class="text-success"> 2.95 GB </span> | 类型：<span class="text-success">视频</span></p>
                  <p class="card-text">更新时间：2021-10-14 ｜ 收录时间：2024-04-15</p>
                </div>
              </div>
            </body></html>
        """.trimIndent()
        val ttItems = RuleExtractor.parseSearchPage(ttRule, ttHtml, "https://so.ttbt.top/list.php?key=ubuntu&page=1")
        assertEquals(1, ttItems.size)
        assertEquals("388fe35c9992ecf77282efa5809627f2732814d6", ttItems.first().infoHash)
        assertEquals("2.95 GB", ttItems.first().sizeText)
        assertTrue(ttItems.first().dateText.contains("2021-10-14"))

        val btappRule = SiteRule.fromDto(byId.getValue(10041L), sortOrder = 0)
        val btappHtml = """
            <html><body>
              <table class="table table-bordered torrent-list">
                <tbody>
                  <tr class="default">
                    <td class="text-center"><i></i></td>
                    <td colspan="2"><a href="/view.php?id=6f1dbbbda4aa9a32258b4ae13f73fcf628d9f98c">Beginning <em>Ubuntu</em>.pdf</a></td>
                    <td class="text-center"><a href="/view.php?id=6f1dbbbda4aa9a32258b4ae13f73fcf628d9f98c"></a></td>
                    <td class="text-center">11.79 MB</td>
                    <td class="text-center">2021-03-30</td>
                  </tr>
                </tbody>
              </table>
            </body></html>
        """.trimIndent()
        val btappItems = RuleExtractor.parseSearchPage(btappRule, btappHtml, "https://so.btapp.top/so.php?page=1&word=ubuntu")
        assertEquals(1, btappItems.size)
        assertEquals("6f1dbbbda4aa9a32258b4ae13f73fcf628d9f98c", btappItems.first().infoHash)
        assertEquals("11.79 MB", btappItems.first().sizeText)
        assertEquals("2021-03-30", btappItems.first().dateText)
        assertTrue(btappItems.first().magnetUri!!.startsWith("magnet:?xt=urn:btih:6f1dbbbda4aa9a32258b4ae13f73fcf628d9f98c"))

        // Malformed group expressions must throw instead of silently returning empty results.
        val badXpathRule = ttRule.copy(groupExpr = "//div[contains(concat(' ', ")
        val xpathFailed = runCatching {
            RuleExtractor.parseSearchPage(badXpathRule, ttHtml, ttRule.mainUrl)
        }.isFailure
        assertTrue("Invalid group XPath should surface an error", xpathFailed)

        val badCssRule = ttRule.copy(groupExpr = "css:div.card:has([unclosed")
        val cssFailed = runCatching {
            RuleExtractor.parseSearchPage(badCssRule, ttHtml, ttRule.mainUrl)
        }.isFailure
        assertTrue("Invalid group CSS selector should surface an error", cssFailed)
    }
}
