package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.model.TitleMetadata
import com.lanhan.cilicili.domain.model.TitleTag
import com.lanhan.cilicili.domain.search.NsfwContentFilter
import com.lanhan.cilicili.domain.search.SearchResultProcessor
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TitleMetadataFixtureTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `every TitleTag has exhaustive facet membership and parser labels resolve`() {
        TitleTag.entries.forEach { tag ->
            tag.facetMembership()
            assertEquals(tag, TitleTag.fromLabel(tag.label))
        }
        val fixture = loadFixture()
        fixture.parserCases.forEach { case ->
            val parsed = TitleMetadataParser.parse(case.title)
            case.expect.resolution?.let { assertEquals(case.id, it, parsed.resolution) }
            if (case.expect.resolution == null && case.expect.presentKeys().contains("resolution")) {
                assertEquals(case.id, null, parsed.resolution)
            }
            case.expect.source?.let { assertEquals(case.id, it, parsed.source) }
            case.expect.hdr?.let { assertEquals(case.id, it, parsed.hdr) }
            case.expect.codec?.let { assertEquals(case.id, it, parsed.codec) }
            if ("subtitle" in case.expect.presentKeys() || case.expect.subtitle != null) {
                assertEquals(case.id, case.expect.subtitle, parsed.subtitle)
            }
            case.expect.mediaType?.let { assertEquals(case.id, it, parsed.mediaType) }
            listOfNotNull(parsed.resolution, parsed.source, parsed.hdr, parsed.codec, parsed.subtitle, parsed.mediaType)
                .forEach { label ->
                    assertNotNull("${case.id} produced unknown label $label", TitleTag.fromLabel(label))
                }
        }
    }

    @Test
    fun `nsfw fixture locks positive hits and false-positive traps`() {
        loadFixture().nsfwCases.forEach { case ->
            val tags = TitleMetadata(mediaType = case.mediaType)
            assertEquals(
                case.id,
                case.expectNsfw,
                NsfwContentFilter.isNsfw(case.title, case.categories, titleTags = tags),
            )
        }
    }

    @Test
    fun `facet fixture locks HDR umbrella matching and chip membership`() {
        loadFixture().facetCases.forEach { case ->
            val processed = SearchResultProcessor.process(
                rawResults = listOf(raw(case.title)),
                activeKeyword = "",
                strictRelevanceFilter = false,
                facets = SearchFacetFilter(
                    selectedResolutions = case.selectedResolutions.toSet(),
                    selectedSources = case.selectedSources.toSet(),
                    chineseSubtitleOnly = case.chineseSubtitleOnly,
                ),
            )
            assertEquals(case.id, case.expectMatch, processed.displayed.isNotEmpty())
        }
    }

    private fun raw(title: String) = RawSiteResult(
        siteId = 1L,
        siteName = "S",
        title = title,
        sizeText = "1 GB",
        sizeBytes = 1024L,
        dateText = "2026-01-01",
        detailUrl = "https://example.org/x",
        magnetUri = "magnet:?xt=urn:btih:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
        infoHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
    )

    private fun loadFixture(): TitleMetadataFixture {
        val file = resolveRepoFile("scripts/fixtures/title_metadata_cases.json")
        return json.decodeFromString(file.readText())
    }

    private fun resolveRepoFile(relative: String): File {
        val candidates = listOf(File(relative), File("../$relative"), File("../../$relative"))
        val found = candidates.firstOrNull { it.exists() }
        assertTrue("Could not locate $relative from ${File(".").canonicalPath}", found != null)
        return found!!
    }
}

@Serializable
private data class TitleMetadataFixture(
    val parserCases: List<ParserCase> = emptyList(),
    val nsfwCases: List<NsfwCase> = emptyList(),
    val facetCases: List<FacetCase> = emptyList(),
)

@Serializable
private data class ParserCase(
    val id: String,
    val title: String,
    val expect: ParserExpect = ParserExpect(),
)

@Serializable
private data class ParserExpect(
    val resolution: String? = null,
    val source: String? = null,
    val hdr: String? = null,
    val codec: String? = null,
    val subtitle: String? = null,
    val mediaType: String? = null,
) {
    fun presentKeys(): Set<String> = buildSet {
        if (resolution != null) add("resolution")
        if (source != null) add("source")
        if (hdr != null) add("hdr")
        if (codec != null) add("codec")
        if (mediaType != null) add("mediaType")
        add("subtitle")
    }
}

@Serializable
private data class NsfwCase(
    val id: String,
    val title: String,
    val categories: List<String> = emptyList(),
    val mediaType: String? = null,
    val expectNsfw: Boolean,
)

@Serializable
private data class FacetCase(
    val id: String,
    val title: String,
    val selectedSources: List<String> = emptyList(),
    val selectedResolutions: List<String> = emptyList(),
    val chineseSubtitleOnly: Boolean = false,
    val expectMatch: Boolean,
)
